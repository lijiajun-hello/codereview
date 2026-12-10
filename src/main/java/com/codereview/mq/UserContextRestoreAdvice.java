package com.codereview.mq;

import com.codereview.framework.context.LoginUserContext;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

/**
 * 消费消息时自动把消息头里的用户信息恢复到线程上下文，并在消费结束后清理。
 *
 * 由 {@link com.codereview.config.RabbitMqConfig} 注册到监听容器，
 * 消费者无需手动恢复和清理用户上下文。
 */
public class UserContextRestoreAdvice implements MethodInterceptor {

    /** 管理员登录名，用来恢复 isAdmin 标记 */
    private final String adminUsername;

    /**
     * 用配置的管理员登录名构造。
     *
     * @param adminUsername 管理员登录名
     */
    public UserContextRestoreAdvice(String adminUsername) {
        this.adminUsername = adminUsername;
    }

    /**
     * 拦截监听器调用：先恢复用户上下文，再执行消费，最后清理。
     *
     * @param invocation 方法调用
     * @return 消费结果
     * @throws Throwable 消费抛出的异常
     */
    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        restoreLoginUserContext(invocation);
        try {
            return invocation.proceed();
        } finally {
            LoginUserContext.clear();
        }
    }

    /**
     * 从调用参数里找到 Message，取出用户信息写入线程上下文。
     *
     * @param invocation 方法调用
     */
    private void restoreLoginUserContext(MethodInvocation invocation) {
        Object[] args = invocation.getArguments();
        if (args == null) {
            return;
        }
        for (Object arg : args) {
            if (arg instanceof Message message) {
                MessageProperties props = message.getMessageProperties();
                String username = asString(props.getHeader(MqHeaders.USERNAME));
                boolean admin = username != null && username.equals(adminUsername);
                LoginUserContext.set(
                        asLong(props.getHeader(MqHeaders.USER_ID)),
                        username,
                        asString(props.getHeader(MqHeaders.NICKNAME)),
                        admin);
                return;
            }
        }
    }

    /**
     * 把头部值安全转成长整型。
     *
     * @param value 头部原始值
     * @return 转换后的长整型，无法转换时为 null
     */
    private Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return null;
    }

    /**
     * 把头部值安全转成字符串。
     *
     * @param value 头部原始值
     * @return 字符串，null 时为 null
     */
    private String asString(Object value) {
        return value == null ? null : value.toString();
    }
}
