package com.codereview.mq;

import com.codereview.config.RabbitMqConfig;
import com.codereview.dal.dataobject.MqMessageDO;
import com.codereview.dal.mysql.MqMessageMapper;
import com.codereview.mq.message.ReviewTaskMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;

/**
 * 审查任务消息生产者。用户头由发布前处理器自动注入，这里负责落库与发送。
 */
@Slf4j
@Service
public class ReviewTaskProducer {

    /*===================================mapper start=====================================*/

    @Resource
    private MqMessageMapper mqMessageMapper;

    /*===================================mapper end=====================================*/

    /*===================================other start=====================================*/

    @Resource
    private RabbitTemplate rabbitTemplate;

    @Resource
    private ObjectMapper objectMapper;

    /*===================================other end=====================================*/

    /**
     * 发送审查任务消息。用户信息由发布前处理器自动写入消息头，这里只设置消息唯一标识。
     *
     * @param message 审查任务消息体
     */
    public void send(ReviewTaskMessage message) {
        // 用任务 id 作为消息唯一标识，便于幂等
        String messageId = String.valueOf(message.getTaskId());
        String body = serializeBody(message);

        // 落库：待发送
        MqMessageDO record = buildRecord(messageId, body);
        mqMessageMapper.insert(record);

        // 发送；用户头由 UserContextMessagePostProcessor 自动注入
        rabbitTemplate.convertAndSend(
                RabbitMqConfig.REVIEW_EXCHANGE,
                RabbitMqConfig.REVIEW_ROUTING_KEY,
                message,
                msg -> {
                    msg.getMessageProperties().setMessageId(messageId);
                    return msg;
                });

        // 落库：已发送
        record.setStatus(MqMessageStatus.SENT.getCode());
        mqMessageMapper.updateById(record);
        log.info("send review message, messageId={}, taskId={}", messageId, message.getTaskId());
    }

    /**
     * 把消息体序列化为 JSON 字符串。
     *
     * @param message 消息体
     * @return JSON 字符串
     */
    private String serializeBody(ReviewTaskMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (Exception e) {
            log.error("serialize review message failed, taskId={}", message.getTaskId(), e);
            return "{}";
        }
    }

    /**
     * 组装消息记录，状态为待发送。
     *
     * @param messageId 消息唯一标识
     * @param body      消息体 JSON
     * @return 消息记录
     */
    private MqMessageDO buildRecord(String messageId, String body) {
        MqMessageDO record = new MqMessageDO();
        record.setMessageId(messageId);
        record.setExchange(RabbitMqConfig.REVIEW_EXCHANGE);
        record.setRoutingKey(RabbitMqConfig.REVIEW_ROUTING_KEY);
        record.setQueue(RabbitMqConfig.REVIEW_QUEUE);
        record.setBody(body);
        record.setStatus(MqMessageStatus.PENDING.getCode());
        record.setRetryCount(0);
        return record;
    }
}
