package com.ruoyi.backend.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * RabbitMQ 业务事件拓扑。
 *
 * <p>初始事件经 Topic Exchange 广播到各责任域；失败后的重试则先定向进入对应责任域的延迟队列，
 * TTL 到期后通过内部 Direct Exchange 回到该责任域主队列。这样财务消费者的失败绝不会重新触发通知、
 * 分佣等已经独立成功的消费者。</p>
 */
@Configuration
@EnableRabbit
@ConditionalOnProperty(prefix = "dist.mq", name = "enabled", havingValue = "true")
public class RabbitMqBusinessEventConfiguration {
    public static final String BUSINESS_EXCHANGE = "car.business.events.v1";
    public static final String RETRY_EXCHANGE = "car.business.events.retry.v1";
    public static final String DELIVERY_EXCHANGE = "car.business.events.delivery.v1";
    public static final String DEAD_LETTER_EXCHANGE = "car.business.events.dlx.v1";
    public static final String ORDER_WORKFLOW_QUEUE = "car.order.workflow.v1";
    public static final String FINANCE_LEDGER_QUEUE = "car.finance.ledger.v1";
    public static final String REFERRAL_REWARD_QUEUE = "car.referral.reward.v1";
    public static final String INCOME_PROJECTION_QUEUE = "car.income.projection.v1";
    public static final String NOTIFICATION_QUEUE = "car.notification.v1";
    public static final String AFTERSALE_MAINTENANCE_QUEUE = "car.aftersale.maintenance.v1";
    public static final String CONTRACT_INTEGRATION_QUEUE = "car.contract.integration.v1";
    public static final String TECHNICIAN_PERFORMANCE_QUEUE = "car.technician.performance.v1";
    public static final String OBJECT_STORAGE_MAINTENANCE_QUEUE = "car.object.storage.maintenance.v1";

    /**
     * 统一声明交换机、主队列、重试队列、死信队列及绑定。
     *
     * <p>Binding 必须复用带有 DLX 参数的同一个 Queue 实例。若在绑定时重新 new 同名 Queue，
     * RabbitAdmin 可能按无参数队列重新声明，从而触发 inequivalent arg 或导致拓扑声明不完整。</p>
     */
    @Bean
    public Declarables businessEventTopology() {
        TopicExchange businessExchange = new TopicExchange(BUSINESS_EXCHANGE, true, false);
        DirectExchange retryExchange = new DirectExchange(RETRY_EXCHANGE, true, false);
        DirectExchange deliveryExchange = new DirectExchange(DELIVERY_EXCHANGE, true, false);
        DirectExchange deadLetterExchange = new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
        List<Declarable> declarables = new ArrayList<>();
        declarables.add(businessExchange);
        declarables.add(retryExchange);
        declarables.add(deliveryExchange);
        declarables.add(deadLetterExchange);
        for (String consumerName : BusinessEventRouting.consumerNames()) {
            String queueName = queueName(consumerName);
            Queue mainQueue = QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "dead." + consumerName)
                .build();
            Queue retryQueue = QueueBuilder.durable(queueName + ".retry")
                .withArgument("x-dead-letter-exchange", DELIVERY_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", consumerName)
                .build();
            Queue deadLetterQueue = QueueBuilder.durable(queueName + ".dlq").build();
            declarables.add(mainQueue);
            declarables.add(retryQueue);
            declarables.add(deadLetterQueue);
            for (String eventType : BusinessEventRouting.eventTypes(consumerName)) {
                declarables.add(BindingBuilder.bind(mainQueue).to(businessExchange)
                    .with(BusinessEventRouting.eventRoutingPattern(eventType)));
            }
            declarables.add(BindingBuilder.bind(retryQueue).to(retryExchange).with(consumerName));
            declarables.add(BindingBuilder.bind(mainQueue).to(deliveryExchange).with(consumerName));
            declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with("dead." + consumerName));
        }
        return new Declarables(declarables.toArray(new Declarable[0]));
    }
    @Bean
    public Jackson2JsonMessageConverter businessEventMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                          Jackson2JsonMessageConverter businessEventMessageConverter,
                                          RabbitPublicationReturnTracker returnTracker) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(businessEventMessageConverter);
        template.setMandatory(true);
        template.setReturnsCallback(returned -> {
            returnTracker.mark(returned.getMessage(), returned.getReplyText());
        });
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory businessEventRabbitListenerContainerFactory(
        ConnectionFactory connectionFactory,
        Jackson2JsonMessageConverter businessEventMessageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(businessEventMessageConverter);
        factory.setAcknowledgeMode(org.springframework.amqp.core.AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(1);
        factory.setConcurrentConsumers(1);
        factory.setMaxConcurrentConsumers(1);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

    private String queueName(String consumerName) {
        return switch (consumerName) {
            case BusinessEventRouting.ORDER_WORKFLOW -> ORDER_WORKFLOW_QUEUE;
            case BusinessEventRouting.FINANCE_LEDGER -> FINANCE_LEDGER_QUEUE;
            case BusinessEventRouting.REFERRAL_REWARD -> REFERRAL_REWARD_QUEUE;
            case BusinessEventRouting.INCOME_PROJECTION -> INCOME_PROJECTION_QUEUE;
            case BusinessEventRouting.NOTIFICATION -> NOTIFICATION_QUEUE;
            case BusinessEventRouting.AFTERSALE_MAINTENANCE -> AFTERSALE_MAINTENANCE_QUEUE;
            case BusinessEventRouting.CONTRACT_INTEGRATION -> CONTRACT_INTEGRATION_QUEUE;
            case BusinessEventRouting.TECHNICIAN_PERFORMANCE -> TECHNICIAN_PERFORMANCE_QUEUE;
            case BusinessEventRouting.OBJECT_STORAGE_MAINTENANCE -> OBJECT_STORAGE_MAINTENANCE_QUEUE;
            default -> throw new IllegalArgumentException("未知业务事件消费者: " + consumerName);
        };
    }
}
