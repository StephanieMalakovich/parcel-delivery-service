package by.delivery.notification_service.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import by.delivery.notification_service.messaging.DeliveryEvent;

class NotificationComposerTest {

    private static final String CLIENT = "client-sub";
    private static final String COURIER = "courier-sub";
    private static final String OTHER_COURIER = "other-courier-sub";

    private final NotificationComposer composer = new NotificationComposer(
            Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC));

    @Test
    void newOrderGoesToZoneCouriersAndDashboard() {
        DeliveryEvent event = event(DeliveryEvent.NEW_ORDER, "SEARCHING_COURIER", null, null, null,
                List.of(COURIER, OTHER_COURIER), null);

        List<OutgoingNotification> result = composer.compose(event);

        assertThat(result).hasSize(3);
        assertThat(userIds(result)).containsExactlyInAnyOrder(COURIER, OTHER_COURIER);
        assertThat(result.getFirst().payload().type()).isEqualTo("NEW_ORDER_AVAILABLE");
        assertThat(result.getFirst().payload().text())
                .contains("#42", "Центр", "ул. Ленина 5", "ул. Мира 20", "маленькая посылка", "1.5 кг");
        assertThat(result).filteredOn(OutgoingNotification::adminDashboard).hasSize(1);
    }

    @Test
    void acceptedOrderNotifiesClientOtherCouriersAndDashboard() {
        DeliveryEvent event = event(DeliveryEvent.ORDER_ACCEPTED, "COURIER_ASSIGNED", null, COURIER, null,
                null, List.of(OTHER_COURIER));

        List<OutgoingNotification> result = composer.compose(event);

        assertThat(userIds(result)).containsExactlyInAnyOrder(CLIENT, OTHER_COURIER);
        assertThat(forUser(result, CLIENT).payload().text()).contains("Иван Петров");
        assertThat(forUser(result, CLIENT).payload().statusLabel()).isEqualTo("Курьер назначен");
        assertThat(forUser(result, OTHER_COURIER).payload().type()).isEqualTo("ORDER_TAKEN");
        assertThat(result).filteredOn(OutgoingNotification::adminDashboard).hasSize(1);
    }

    @Test
    void pickedUpAndDeliveredGoToClientWithCustomerStatusLabels() {
        OutgoingNotification pickedUp = forUser(composer.compose(
                event(DeliveryEvent.ORDER_STATUS_CHANGED, "PICKED_UP", null, COURIER, null, null, null)), CLIENT);
        OutgoingNotification delivered = forUser(composer.compose(
                event(DeliveryEvent.ORDER_STATUS_CHANGED, "DELIVERED", null, COURIER, null, null, null)), CLIENT);

        assertThat(pickedUp.payload().statusLabel()).isEqualTo("В пути");
        assertThat(delivered.payload().statusLabel()).isEqualTo("Доставлена");
        assertThat(delivered.payload().text()).contains("Оцените курьера");
    }

    @Test
    void reassignmentNotifiesBothCouriersClientAndDashboard() {
        DeliveryEvent event = event(DeliveryEvent.ORDER_STATUS_CHANGED, "COURIER_ASSIGNED", null,
                OTHER_COURIER, COURIER, null, null);

        List<OutgoingNotification> result = composer.compose(event);

        assertThat(userIds(result)).containsExactlyInAnyOrder(COURIER, OTHER_COURIER, CLIENT);
        assertThat(forUser(result, COURIER).payload().text()).contains("снял");
        assertThat(forUser(result, OTHER_COURIER).payload().text()).contains("назначил");
        assertThat(result).filteredOn(OutgoingNotification::adminDashboard).hasSize(1);
    }

    @Test
    void cancellationByClientDoesNotNotifyTheClientHimself() {
        DeliveryEvent event = event(DeliveryEvent.ORDER_CANCELLED, "CANCELLED", "CLIENT", COURIER, null, null, null);

        List<OutgoingNotification> result = composer.compose(event);

        assertThat(userIds(result)).containsExactly(COURIER);
        assertThat(forUser(result, COURIER).payload().text()).contains("заказчиком");
        assertThat(result).filteredOn(OutgoingNotification::adminDashboard).hasSize(1);
    }

    @Test
    void cancellationByAdminNotifiesCourierAndClient() {
        DeliveryEvent event = event(DeliveryEvent.ORDER_CANCELLED, "CANCELLED", "ADMIN", COURIER, null, null, null);

        assertThat(userIds(composer.compose(event))).containsExactlyInAnyOrder(COURIER, CLIENT);
    }

    @Test
    void cancellationWithoutCourierNotifiesOnlyDashboard() {
        DeliveryEvent event = event(DeliveryEvent.ORDER_CANCELLED, "CANCELLED", "CLIENT", null, null, null, null);

        List<OutgoingNotification> result = composer.compose(event);

        assertThat(result).singleElement().satisfies(n -> assertThat(n.adminDashboard()).isTrue());
    }

    @Test
    void statusChangedToCancelledIsIgnoredToAvoidDuplicates() {
        DeliveryEvent event = event(DeliveryEvent.ORDER_STATUS_CHANGED, "CANCELLED", "ADMIN", null, COURIER, null,
                null);

        assertThat(composer.compose(event)).isEmpty();
    }

    @Test
    void reviewGoesOnlyToDashboard() {
        DeliveryEvent event = new DeliveryEvent(UUID.randomUUID(), DeliveryEvent.NEW_REVIEW, LocalDateTime.now(),
                42, null, null, null, null, null, COURIER, null, "Иван Петров", null, null,
                null, null, null, null, 7, 5, "Быстро");

        List<OutgoingNotification> result = composer.compose(event);

        assertThat(result).singleElement().satisfies(n -> {
            assertThat(n.adminDashboard()).isTrue();
            assertThat(n.payload().text()).contains("Иван Петров", "5/5", "#42", "Быстро");
        });
    }

    @Test
    void unknownEventTypeProducesNothing() {
        DeliveryEvent event = event("SOMETHING_NEW", null, null, null, null, null, null);

        assertThat(composer.compose(event)).isEmpty();
    }

    private static DeliveryEvent event(String type, String status, String cancelledBy, String courierUserId,
                                       String previousCourierUserId, List<String> courierUserIds,
                                       List<String> otherCourierUserIds) {
        return new DeliveryEvent(UUID.randomUUID(), type, LocalDateTime.now(), 42, 3, "Центр", status, cancelledBy,
                CLIENT, courierUserId, previousCourierUserId, "Иван Петров", courierUserIds, otherCourierUserIds,
                "ул. Ленина 5", "ул. Мира 20", new BigDecimal("1.50"), "SMALL", null, null, null);
    }

    private static List<String> userIds(List<OutgoingNotification> result) {
        return result.stream().filter(n -> !n.adminDashboard()).map(OutgoingNotification::userId).toList();
    }

    private static OutgoingNotification forUser(List<OutgoingNotification> result, String userId) {
        return result.stream().filter(n -> userId.equals(n.userId())).findFirst().orElseThrow();
    }
}
