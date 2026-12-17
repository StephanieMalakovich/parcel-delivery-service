package by.delivery.main_service.event;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import by.delivery.main_service.repository.entity.Order;
import by.delivery.main_service.repository.entity.OrderStatus;

public record OrderAcceptedEvent(
        UUID eventId,
        String type,
        LocalDateTime occurredAt,
        Integer orderId,
        Integer zoneId,
        String clientUserId,
        Integer courierId,
        String courierUserId,
        String courierName,
        OrderStatus status,
        LocalDateTime assignedAt,
        List<String> otherCourierUserIds) {

    public static final String TYPE = "ORDER_ACCEPTED";

    public static OrderAcceptedEvent from(Order order, List<String> otherCourierUserIds) {
        return new OrderAcceptedEvent(
                UUID.randomUUID(),
                TYPE,
                LocalDateTime.now(),
                order.getId(),
                order.getZone().getId(),
                order.getClient().getUserId(),
                order.getCourier().getId(),
                order.getCourier().getUserId(),
                order.getCourier().getFullName(),
                order.getStatus(),
                order.findStatusTime(OrderStatus.COURIER_ASSIGNED),
                List.copyOf(otherCourierUserIds));
    }
}
