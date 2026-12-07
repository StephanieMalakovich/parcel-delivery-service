package by.delivery.main_service.messaging;

public final class RoutingKeys {

    public static final String ORDER_CREATED = "order.created";
    public static final String ORDER_ACCEPTED = "order.accepted";
    public static final String ORDER_STATUS_CHANGED = "order.status-changed";
    public static final String ORDER_CANCELLED = "order.cancelled";
    public static final String REVIEW_CREATED = "review.created";

    private RoutingKeys() {
    }
}
