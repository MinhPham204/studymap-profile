package com.techmap.profileservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class PaymentEventRabbitConfig {
    public static final String EXCHANGE = "payment.events";
    public static final String ROUTING_KEY = "subscription.expired";

    @Bean
    public TopicExchange paymentEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue profileSubscriptionExpiredQueue() {
        return new Queue("profile-payment-events", true);
    }

    @Bean
    public Binding profileSubscriptionExpiredBinding(Queue profileSubscriptionExpiredQueue,
                                                     TopicExchange paymentEventsExchange) {
        return BindingBuilder.bind(profileSubscriptionExpiredQueue).to(paymentEventsExchange).with(ROUTING_KEY);
    }

    @Bean
    public Queue profileAdminAuditQueue() { return new Queue("profile-admin-audit-events", true); }

    @Bean
    public Binding profileAdminAuditBinding(Queue profileAdminAuditQueue, TopicExchange paymentEventsExchange) {
        return BindingBuilder.bind(profileAdminAuditQueue).to(paymentEventsExchange).with("admin.audit.#");
    }

    @Bean
    public Jackson2JsonMessageConverter paymentEventMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
