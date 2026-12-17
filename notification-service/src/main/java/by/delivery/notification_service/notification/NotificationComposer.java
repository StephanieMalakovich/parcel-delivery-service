package by.delivery.notification_service.notification;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import by.delivery.notification_service.messaging.DeliveryEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationComposer {

    static final Map<String, String> STATUS_LABELS = Map.of(
            "SEARCHING_COURIER", "Ищем курьера",
            "COURIER_ASSIGNED", "Курьер назначен",
            "PICKED_UP", "В пути",
            "DELIVERED", "Доставлена",
            "CANCELLED", "Отменена");

    private static final Map<String, String> SIZE_LABELS = Map.of(
            "SMALL", "маленькая",
            "MEDIUM", "средняя",
            "LARGE", "большая");

    private final Clock clock;

    public List<OutgoingNotification> compose(DeliveryEvent event) {
        return switch (event.type()) {
            case DeliveryEvent.NEW_ORDER -> newOrder(event);
            case DeliveryEvent.ORDER_ACCEPTED -> orderAccepted(event);
            case DeliveryEvent.ORDER_STATUS_CHANGED -> statusChanged(event);
            case DeliveryEvent.ORDER_CANCELLED -> orderCancelled(event);
            case DeliveryEvent.NEW_REVIEW -> newReview(event);
            default -> {
                log.warn("[Notification] Неизвестный тип события {}, уведомления не формируются", event.type());
                yield List.of();
            }
        };
    }

    private List<OutgoingNotification> newOrder(DeliveryEvent e) {
        List<OutgoingNotification> out = new ArrayList<>();
        String parcel = describeParcel(e);
        for (String courier : nonNull(e.courierUserIds())) {
            out.add(OutgoingNotification.toUser(courier, payload(e, "NEW_ORDER_AVAILABLE",
                    "Новая заявка в вашей зоне",
                    "Заказ #" + e.orderId() + " (" + zone(e) + "): " + e.pickupAddress() + " → "
                            + e.deliveryAddress() + parcel + ". Примите заявку, пока её не взял другой курьер")));
        }
        out.add(OutgoingNotification.toAdmins(payload(e, e.type(), "Новый заказ",
                "Создан заказ #" + e.orderId() + " в зоне " + zone(e)
                        + ", заявка разослана курьерам: " + nonNull(e.courierUserIds()).size())));
        return out;
    }

    private List<OutgoingNotification> orderAccepted(DeliveryEvent e) {
        List<OutgoingNotification> out = new ArrayList<>();
        out.add(OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_ASSIGNED",
                "Курьер назначен",
                "По заказу #" + e.orderId() + " назначен курьер " + e.courierName())));
        for (String courier : nonNull(e.otherCourierUserIds())) {
            out.add(OutgoingNotification.toUser(courier, payload(e, "ORDER_TAKEN",
                    "Заявка уже занята",
                    "Заказ #" + e.orderId() + " принял другой курьер, заявка больше недоступна")));
        }
        out.add(OutgoingNotification.toAdmins(payload(e, e.type(), "Заявка принята",
                "Курьер " + e.courierName() + " принял заказ #" + e.orderId())));
        return out;
    }

    private List<OutgoingNotification> statusChanged(DeliveryEvent e) {
        if ("CANCELLED".equals(e.status())) {
            return List.of();
        }
        boolean reassigned = e.previousCourierUserId() != null && e.courierUserId() != null
                && !Objects.equals(e.previousCourierUserId(), e.courierUserId());
        if (reassigned) {
            return reassigned(e);
        }
        return switch (Objects.toString(e.status(), "")) {
            case "PICKED_UP" -> List.of(
                    OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_STATUS_CHANGED",
                            label(e), "Курьер забрал посылку по заказу #" + e.orderId() + ", она в пути")),
                    OutgoingNotification.toAdmins(payload(e, e.type(), "Статус изменён",
                            "Заказ #" + e.orderId() + ": " + label(e))));
            case "DELIVERED" -> List.of(
                    OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_STATUS_CHANGED",
                            label(e), "Заказ #" + e.orderId() + " доставлен. Оцените курьера от 1 до 5")),
                    OutgoingNotification.toAdmins(payload(e, e.type(), "Статус изменён",
                            "Заказ #" + e.orderId() + ": " + label(e))));
            case "COURIER_ASSIGNED" -> assignedByAdmin(e);
            default -> List.of(
                    OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_STATUS_CHANGED",
                            label(e), "Статус заказа #" + e.orderId() + ": " + label(e))),
                    OutgoingNotification.toAdmins(payload(e, e.type(), "Статус изменён",
                            "Заказ #" + e.orderId() + ": " + label(e))));
        };
    }

    private List<OutgoingNotification> assignedByAdmin(DeliveryEvent e) {
        List<OutgoingNotification> out = new ArrayList<>();
        if (e.courierUserId() != null) {
            out.add(OutgoingNotification.toUser(e.courierUserId(), payload(e, "ORDER_ASSIGNED",
                    "Вам назначен заказ", "Администратор назначил вам заказ #" + e.orderId())));
        }
        out.add(OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_STATUS_CHANGED",
                label(e), "По заказу #" + e.orderId() + " назначен курьер")));
        out.add(OutgoingNotification.toAdmins(payload(e, e.type(), "Курьер назначен",
                "На заказ #" + e.orderId() + " назначен курьер")));
        return out;
    }

    private List<OutgoingNotification> reassigned(DeliveryEvent e) {
        return List.of(
                OutgoingNotification.toUser(e.previousCourierUserId(), payload(e, "ORDER_CANCELLED",
                        "Заказ снят", "Администратор снял с вас заказ #" + e.orderId())),
                OutgoingNotification.toUser(e.courierUserId(), payload(e, "ORDER_ASSIGNED",
                        "Вам назначен заказ", "Администратор назначил вам заказ #" + e.orderId())),
                OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_STATUS_CHANGED",
                        label(e), "По заказу #" + e.orderId() + " назначен другой курьер")),
                OutgoingNotification.toAdmins(payload(e, e.type(), "Курьер заменён",
                        "Заказ #" + e.orderId() + " переназначен на другого курьера")));
    }

    private List<OutgoingNotification> orderCancelled(DeliveryEvent e) {
        boolean byAdmin = "ADMIN".equals(e.cancelledBy());
        String who = byAdmin ? "администратором" : "заказчиком";
        List<OutgoingNotification> out = new ArrayList<>();
        if (e.courierUserId() != null) {
            out.add(OutgoingNotification.toUser(e.courierUserId(), payload(e, "ORDER_CANCELLED",
                    "Заказ отменён", "Заказ #" + e.orderId() + " отменён " + who + ", ехать не нужно")));
        }
        if (byAdmin && e.clientUserId() != null) {
            out.add(OutgoingNotification.toUser(e.clientUserId(), payload(e, "ORDER_STATUS_CHANGED",
                    "Отменена", "Ваш заказ #" + e.orderId() + " отменён администратором")));
        }
        out.add(OutgoingNotification.toAdmins(payload(e, e.type(), "Заказ отменён",
                "Заказ #" + e.orderId() + " отменён " + who)));
        return out;
    }

    private List<OutgoingNotification> newReview(DeliveryEvent e) {
        String comment = e.comment() == null || e.comment().isBlank() ? "" : ": «" + e.comment() + "»";
        return List.of(OutgoingNotification.toAdmins(payload(e, e.type(), "Новая оценка",
                "Курьер " + e.courierName() + " получил " + e.rating() + "/5 за заказ #" + e.orderId() + comment)));
    }

    private NotificationPayload payload(DeliveryEvent e, String type, String title, String text) {
        return new NotificationPayload(
                UUID.randomUUID(),
                e.eventId(),
                type,
                title,
                text,
                e.orderId(),
                e.status(),
                e.status() == null ? null : STATUS_LABELS.get(e.status()),
                Instant.now(clock));
    }

    private static String label(DeliveryEvent e) {
        if (e.status() == null) {
            return "Статус изменён";
        }
        return STATUS_LABELS.getOrDefault(e.status(), e.status());
    }

    private static String zone(DeliveryEvent e) {
        return e.zoneName() != null ? e.zoneName() : "зона " + e.zoneId();
    }

    private static String describeParcel(DeliveryEvent e) {
        List<String> parts = new ArrayList<>();
        if (e.size() != null) {
            parts.add(SIZE_LABELS.getOrDefault(e.size(), e.size()) + " посылка");
        }
        if (e.weightKg() != null) {
            parts.add(e.weightKg().stripTrailingZeros().toPlainString() + " кг");
        }
        return parts.isEmpty() ? "" : ", " + String.join(", ", parts);
    }

    private static List<String> nonNull(List<String> userIds) {
        return userIds == null ? List.of() : userIds.stream().filter(Objects::nonNull).distinct().toList();
    }
}
