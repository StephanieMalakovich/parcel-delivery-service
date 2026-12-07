package by.delivery.notification_service.notification;

public record OutgoingNotification(String userId, boolean adminDashboard, NotificationPayload payload) {

    public static OutgoingNotification toUser(String userId, NotificationPayload payload) {
        return new OutgoingNotification(userId, false, payload);
    }

    public static OutgoingNotification toAdmins(NotificationPayload payload) {
        return new OutgoingNotification(null, true, payload);
    }
}
