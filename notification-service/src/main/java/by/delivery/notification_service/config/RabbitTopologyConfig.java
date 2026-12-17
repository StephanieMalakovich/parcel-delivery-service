package by.delivery.notification_service.config;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RabbitTopologyConfig {

    @Bean
    Declarables notificationTopology(NotificationProperties properties) {
        TopicExchange events = ExchangeBuilder.topicExchange(properties.exchange()).durable(true).build();
        DirectExchange deadLetters = ExchangeBuilder.directExchange(properties.deadLetterExchange())
                .durable(true)
                .build();

        Queue queue = QueueBuilder.durable(properties.queue())
                .deadLetterExchange(properties.deadLetterExchange())
                .deadLetterRoutingKey(properties.deadLetterQueue())
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(properties.deadLetterQueue()).build();

        return new Declarables(
                events,
                deadLetters,
                queue,
                deadLetterQueue,
                BindingBuilder.bind(queue).to(events).with("order.*"),
                BindingBuilder.bind(queue).to(events).with("review.*"),
                BindingBuilder.bind(deadLetterQueue).to(deadLetters).with(properties.deadLetterQueue()));
    }
}
