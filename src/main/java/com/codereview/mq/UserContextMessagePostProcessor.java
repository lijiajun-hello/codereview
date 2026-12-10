package com.codereview.mq;

import com.codereview.framework.context.LoginUserContext;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;

/**
 * 发送消息时自动把当前登录用户信息写进消息头。
 *
 * 由 {@link com.codereview.config.RabbitMqConfig} 注册到 RabbitTemplate，
 * 生产者无需手动塞用户头；上下文里没有用户时（如系统消息）不写。
 */
public class UserContextMessagePostProcessor implements MessagePostProcessor {

    /**
     * 在发布前把用户信息写入消息头。
     *
     * @param message 待发布消息
     * @return 追加了用户头的消息
     * @throws AmqpException 发布异常
     */
    @Override
    public Message postProcessMessage(Message message) throws AmqpException {
        Long userId = LoginUserContext.getUserId();
        if (userId == null) {
            return message;
        }
        message.getMessageProperties().setHeader(MqHeaders.USER_ID, userId);
        message.getMessageProperties().setHeader(MqHeaders.USERNAME, LoginUserContext.getUsername());
        message.getMessageProperties().setHeader(MqHeaders.NICKNAME, LoginUserContext.getDisplayName());
        return message;
    }
}
