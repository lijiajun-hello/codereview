package com.codereview.mq;

import lombok.Getter;

/**
 * MQ 消息状态枚举。
 */
@Getter
public enum MqMessageStatus {

    /** 待发送 */
    PENDING(0, "待发送"),

    /** 已发送 */
    SENT(1, "已发送"),

    /** 消费成功 */
    CONSUMED(2, "消费成功"),

    /** 消费失败 */
    FAILED(3, "消费失败");

    /** 状态码 */
    private final int code;

    /** 描述 */
    private final String desc;

    /**
     * 构造状态。
     *
     * @param code 状态码
     * @param desc 描述
     */
    MqMessageStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }
}
