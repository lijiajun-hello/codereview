package com.codereview.mq;

/**
 * MQ 消息头键名。用户信息随消息头传递，消费端据此恢复线程上下文。
 */
public final class MqHeaders {

    /** 用户 id */
    public static final String USER_ID = "x-user-id";

    /** 登录名 */
    public static final String USERNAME = "x-username";

    /** 显示名 */
    public static final String NICKNAME = "x-nickname";

    /**
     * 私有构造，禁止实例化。
     */
    private MqHeaders() {
    }
}
