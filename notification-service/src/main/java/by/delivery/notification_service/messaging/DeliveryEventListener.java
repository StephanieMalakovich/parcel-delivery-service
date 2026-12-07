package by.delivery.notification_service.messaging;

import java.util.List;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import by.delivery.notification_service.notification.NotificationComposer;
import by.delivery.notification_service.notification.NotificationSender;
import by.delivery.notification_service.notification.OutgoingNotification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class DeliveryEventListener {

    private final JsonMapper jsonMapper;
    private final NotificationComposer composer;
    private final NotificationSender sender;
    private final ProcessedEvents processedEvents;

    @RabbitListener(queues = "${app.notifications.queue}")
    public void onEvent(Message message) {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        DeliveryEvent event = parse(message, routingKey);

        if (processedEvents.alreadyProcessed(event.eventId())) {
            log.info("[RabbitMQ] ← {} eventId={} уже обработано, повтор пропущен", routingKey, event.eventId());
            return;
        }
        log.info("[RabbitMQ] ← {} ({}) заказ #{}, eventId={}",
                routingKey, event.type(), event.orderId(), event.eventId());

        List<OutgoingNotification> notifications = composer.compose(event);
        log.info("[Notification] Сформировано уведомлений: {}", notifications.size());
        notifications.forEach(sender::send);

        processedEvents.remember(event.eventId());
    }

    private DeliveryEvent parse(Message message, String routingKey) {
        DeliveryEvent event;
        try {
            event = jsonMapper.readValue(message.getBody(), DeliveryEvent.class);
        } catch (JacksonException e) {
            log.error("[RabbitMQ] ← {}: некорректный JSON, сообщение уйдёт в DLQ: {}",
                    routingKey, e.getOriginalMessage());
            throw new AmqpRejectAndDontRequeueException("Некорректный JSON события", e);
        }
        if (event.eventId() == null || event.type() == null) {
            log.error("[RabbitMQ] ← {}: нет eventId или type, сообщение уйдёт в DLQ", routingKey);
            throw new AmqpRejectAndDontRequeueException("В событии нет eventId или type");
        }
        return event;
    }
}
