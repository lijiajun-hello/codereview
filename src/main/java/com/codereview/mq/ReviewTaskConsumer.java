package com.codereview.mq;

import com.codereview.config.RabbitMqConfig;
import com.codereview.dal.dataobject.MqMessageDO;
import com.codereview.dal.dataobject.ReviewTaskDO;
import com.codereview.dal.mysql.MqMessageMapper;
import com.codereview.dal.mysql.ReviewTaskMapper;
import com.codereview.enums.ReviewStatus;
import com.codereview.mq.message.ReviewTaskMessage;
import com.codereview.service.ReviewExecutor;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

/**
 * 审查任务消息消费者。用户上下文由容器 advice 自动恢复并清理，这里只做业务。
 */
@Slf4j
@Component
public class ReviewTaskConsumer {

    /*===================================mapper start=====================================*/

    @Resource
    private ReviewTaskMapper reviewTaskMapper;

    @Resource
    private MqMessageMapper mqMessageMapper;

    /*===================================mapper end=====================================*/

    /*===================================service start=====================================*/

    @Resource
    private ReviewExecutor reviewExecutor;

    /*===================================service end=====================================*/

    /**
     * 消费审查任务消息。用户上下文已由 advice 恢复，方法内可直接读取当前用户。
     *
     * @param payload 消息体
     */
    @RabbitListener(queues = RabbitMqConfig.REVIEW_QUEUE)
    public void onMessage(ReviewTaskMessage payload) {
        Long taskId = payload.getTaskId();
        log.info("receive review message, taskId={}", taskId);

        // 幂等：任务已成功或已取消则直接跳过
        if (isAlreadyDone(taskId)) {
            log.info("skip review message, taskId={}, already done", taskId);
            return;
        }

        try {
            reviewExecutor.execute(taskId);
            markMessage(taskId, MqMessageStatus.CONSUMED.getCode(), null);
            log.info("consume review message finished, taskId={}", taskId);
        } catch (Exception e) {
            log.error("consume review message failed, taskId={}", taskId, e);
            markMessage(taskId, MqMessageStatus.FAILED.getCode(), e.getMessage());
            throw e;
        }
    }

    /**
     * 判断任务是否已完成（成功或取消），用于消费幂等。
     *
     * @param taskId 任务 id
     * @return 已完成返回 true
     */
    private boolean isAlreadyDone(Long taskId) {
        ReviewTaskDO task = reviewTaskMapper.selectById(taskId);
        if (task == null) {
            return true;
        }
        Integer status = task.getStatus();
        return status != null && (status == ReviewStatus.SUCCESS || status == ReviewStatus.CANCELLED);
    }

    /**
     * 更新消息记录状态。
     *
     * @param taskId   任务 id
     * @param status   消息状态
     * @param errorMsg 失败原因
     */
    private void markMessage(Long taskId, int status, String errorMsg) {
        MqMessageDO record = new MqMessageDO();
        record.setStatus(status);
        if (errorMsg != null && errorMsg.length() > 500) {
            record.setErrorMsg(errorMsg.substring(0, 500));
        } else {
            record.setErrorMsg(errorMsg);
        }
        LambdaUpdateWrapper<MqMessageDO> wrapper = new LambdaUpdateWrapper<>();
        wrapper.eq(MqMessageDO::getMessageId, String.valueOf(taskId));
        mqMessageMapper.update(record, wrapper);
    }
}
