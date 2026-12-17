package by.delivery.notification_service.messaging;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DeliveryEvent(
        UUID eventId,
        String type,
        LocalDateTime occurredAt,
        Integer orderId,
        Integer zoneId,
        String zoneName,
        String status,
        String cancelledBy,
        String clientUserId,
        String courierUserId,
        String previousCourierUserId,
        String courierName,
        List<String> courierUserIds,
        List<String> otherCourierUserIds,
        String pickupAddress,
        String deliveryAddress,
        BigDecimal weightKg,
        String size,
        Integer reviewId,
        Integer rating,
        String comment) {

    public static final String NEW_ORDER = "NEW_ORDER";
    public static final String ORDER_ACCEPTED = "ORDER_ACCEPTED";
    public static final String ORDER_STATUS_CHANGED = "ORDER_STATUS_CHANGED";
    public static final String ORDER_CANCELLED = "ORDER_CANCELLED";
    public static final String NEW_REVIEW = "NEW_REVIEW";
}
