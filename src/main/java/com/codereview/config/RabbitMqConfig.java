package com.codereview.config;

import com.codereview.mq.UserContextMessagePostProcessor;
import com.codereview.mq.UserContextRestoreAdvice;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 队列、交换机以及生产消费两端的用户上下文传递配置。
 */
@Configuration
public class RabbitMqConfig {

    /** 审查执行交换机 */
    public static final String REVIEW_EXCHANGE = "codereview.review.exchange";

    /** 审查执行队列 */
    public static final String REVIEW_QUEUE = "codereview.review.execute";

    /** 审查执行路由键 */
    public static final String REVIEW_ROUTING_KEY = "codereview.review.execute";

    /** 死信交换机 */
    public static final String REVIEW_DLX_EXCHANGE = "codereview.review.dlx.exchange";

    /** 死信队列 */
    public static final String REVIEW_DLX_QUEUE = "codereview.review.dlx";

    /** 死信路由键 */
    public static final String REVIEW_DLX_ROUTING_KEY = "codereview.review.dlx";

    /**
     * 审查执行交换机。
     *
     * @return 直连交换机
     */
    @Bean
    public DirectExchange reviewExchange() {
        return new DirectExchange(REVIEW_EXCHANGE, true, false);
    }

    /**
     * 审查执行队列，绑定死信交换机。
     *
     * @return 持久化队列
     */
    @Bean
    public Queue reviewQueue() {
        return QueueBuilder.durable(REVIEW_QUEUE)
                .withArgument("x-dead-letter-exchange", REVIEW_DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", REVIEW_DLX_ROUTING_KEY)
                .build();
    }

    /**
     * 审查队列绑定交换机。
     *
     * @return 绑定关系
     */
    @Bean
    public Binding reviewBinding() {
        return BindingBuilder.bind(reviewQueue()).to(reviewExchange()).with(REVIEW_ROUTING_KEY);
    }

    /**
     * 死信交换机。
     *
     * @return 直连交换机
     */
    @Bean
    public DirectExchange reviewDlxExchange() {
        return new DirectExchange(REVIEW_DLX_EXCHANGE, true, false);
    }

    /**
     * 死信队列。
     *
     * @return 持久化队列
     */
    @Bean
    public Queue reviewDlxQueue() {
        return QueueBuilder.durable(REVIEW_DLX_QUEUE).build();
    }

    /**
     * 死信队列绑定交换机。
     *
     * @return 绑定关系
     */
    @Bean
    public Binding reviewDlxBinding() {
        return BindingBuilder.bind(reviewDlxQueue()).to(reviewDlxExchange()).with(REVIEW_DLX_ROUTING_KEY);
    }

    /**
     * 消息体用 JSON 序列化。生产与消费两端约定同一消息类型。
     *
     * @return JSON 消息转换器
     */
    @Bean
    public Jackson2JsonMessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 发布前自动把当前用户信息写进消息头。
     *
     * @return 用户头处理器
     */
    @Bean
    public UserContextMessagePostProcessor userContextMessagePostProcessor() {
        return new UserContextMessagePostProcessor();
    }

    /**
     * 消费时自动恢复并清理用户上下文。
     *
     * @param adminUsername 管理员登录名，恢复 isAdmin
     * @return 用户上下文恢复 advice
     */
    @Bean
    public UserContextRestoreAdvice userContextRestoreAdvice(
            @Value("${codereview.admin.username:admin}") String adminUsername) {
        return new UserContextRestoreAdvice(adminUsername);
    }

    /**
     * 自定义 RabbitTemplate：JSON 转换器 + 发布前自动注入用户头。
     *
     * @param connectionFactory 连接工厂
     * @param converter         JSON 转换器
     * @param postProcessor     用户头处理器
     * @return RabbitTemplate
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         Jackson2JsonMessageConverter converter,
                                         UserContextMessagePostProcessor postProcessor) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        template.addBeforePublishPostProcessors(postProcessor);
        return template;
    }

    /**
     * 自定义监听容器工厂：JSON 转换器 + 消费时自动恢复用户上下文。
     *
     * @param connectionFactory 连接工厂
     * @param converter         JSON 转换器
     * @param advice            用户上下文恢复 advice
     * @return 监听容器工厂
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(ConnectionFactory connectionFactory,
                                                                               Jackson2JsonMessageConverter converter,
                                                                               UserContextRestoreAdvice advice) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(converter);
        factory.setAdviceChain(advice);
        // 失败不重回队列，直接进死信，避免死循环
        factory.setDefaultRequeueRejected(false);
        return factory;
    }
}
