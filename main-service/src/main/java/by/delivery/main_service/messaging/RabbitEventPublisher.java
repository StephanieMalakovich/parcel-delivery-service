package by.delivery.main_service.messaging;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import by.delivery.main_service.event.NewOrderEvent;
import by.delivery.main_service.event.NewReviewEvent;
import by.delivery.main_service.event.OrderAcceptedEvent;
import by.delivery.main_service.event.OrderCancelledEvent;
import by.delivery.main_service.event.OrderStatusChangedEvent;
import by.delivery.main_service.repository.entity.OrderStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class RabbitEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;
    private final MessagingProperties properties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNewOrder(NewOrderEvent event) {
        publish(RoutingKeys.ORDER_CREATED, event.eventId(), event.type(), event,
                "заказ #" + event.orderId() + ", зона " + event.zoneId()
                        + ", курьеров в зоне: " + event.courierUserIds().size());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderAccepted(OrderAcceptedEvent event) {
        publish(RoutingKeys.ORDER_ACCEPTED, event.eventId(), event.type(), event,
                "заказ #" + event.orderId() + ", курьер " + event.courierName());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event.status() == OrderStatus.CANCELLED) {
            return;
        }
        publish(RoutingKeys.ORDER_STATUS_CHANGED, event.eventId(), event.type(), event,
                "заказ #" + event.orderId() + ", статус " + event.status());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderCancelled(OrderCancelledEvent event) {
        publish(RoutingKeys.ORDER_CANCELLED, event.eventId(), event.type(), event,
                "заказ #" + event.orderId() + ", отменил " + event.cancelledBy());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNewReview(NewReviewEvent event) {
        publish(RoutingKeys.REVIEW_CREATED, event.eventId(), event.type(), event,
                "отзыв #" + event.reviewId() + " по заказу #" + event.orderId() + ", оценка " + event.rating());
    }

    private void publish(String routingKey, UUID eventId, String type, Object event, String summary) {
        try {
            Message message = MessageBuilder
                    .withBody(jsonMapper.writeValueAsBytes(event))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setContentEncoding(StandardCharsets.UTF_8.name())
                    .setMessageId(eventId.toString())
                    .setType(type)
                    .setTimestamp(new Date())
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .build();
            rabbitTemplate.send(properties.exchange(), routingKey, message);
            log.info("[RabbitMQ] → {} / {} ({}): {}, eventId={}",
                    properties.exchange(), routingKey, type, summary, eventId);
        } catch (AmqpException | JacksonException e) {
            log.error("[RabbitMQ] Не удалось опубликовать {} ({}), eventId={}: {}",
                    routingKey, summary, eventId, e.getMessage());
        }
    }
}
