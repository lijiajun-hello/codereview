package com.codereview.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * MQ 消息记录表 DO。记录每次投递的消息体与状态，用于追踪、幂等和失败排查。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("mq_message")
public class MqMessageDO extends AuditBaseDO {

    /** 消息唯一标识，取任务 id，用于幂等 */
    private String messageId;

    /** 交换机 */
    private String exchange;

    /** 路由键 */
    private String routingKey;

    /** 消费队列 */
    private String queue;

    /** 消息体 JSON */
    private String body;

    /** 状态：0 待发送，1 已发送，2 消费成功，3 消费失败 */
    private Integer status;

    /** 重试次数 */
    private Integer retryCount;

    /** 失败原因 */
    private String errorMsg;
}
