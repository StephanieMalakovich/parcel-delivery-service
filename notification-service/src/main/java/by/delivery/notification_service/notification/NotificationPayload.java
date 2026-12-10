package by.delivery.notification_service.notification;

import java.time.Instant;
import java.util.UUID;

public record NotificationPayload(
        UUID id,
        UUID eventId,
        String type,
        String title,
        String text,
        Integer orderId,
        String orderStatus,
        String statusLabel,
        Instant createdAt) {
}
