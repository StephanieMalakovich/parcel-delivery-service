package by.delivery.notification_service.notification;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import by.delivery.notification_service.config.WebSocketConfig;
import by.delivery.notification_service.security.StompPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationSender {

    private final SimpMessagingTemplate messagingTemplate;
    private final SimpUserRegistry userRegistry;
    private final JsonMapper jsonMapper;

    public void send(OutgoingNotification notification) {
        Message<byte[]> message = toJsonMessage(notification.payload());
        NotificationPayload payload = notification.payload();

        if (notification.adminDashboard()) {
            int subscribers = userRegistry.findSubscriptions(
                    subscription -> WebSocketConfig.ADMIN_TOPIC.equals(subscription.getDestination())).size();
            messagingTemplate.send(WebSocketConfig.ADMIN_TOPIC, message);
            log.info("[WebSocket] → дашборд администраторов (подписок: {}): {}", subscribers, payload.text());
            return;
        }

        SimpUser user = userRegistry.getUser(notification.userId());
        messagingTemplate.send("/user/" + notification.userId() + WebSocketConfig.USER_QUEUE, message);
        if (user == null) {
            log.info("[WebSocket] → {} не подключён, push пропущен (уведомление есть в истории): {}",
                    shortId(notification.userId()), payload.text());
        } else {
            log.info("[WebSocket] → {} (сессий: {}): [{}] {}",
                    displayName(user), user.getSessions().size(), payload.type(), payload.text());
        }
    }

    private Message<byte[]> toJsonMessage(NotificationPayload payload) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        accessor.setContentType(MimeTypeUtils.APPLICATION_JSON);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(jsonMapper.writeValueAsBytes(payload), accessor.getMessageHeaders());
    }

    private static String displayName(SimpUser user) {
        if (user.getPrincipal() instanceof StompPrincipal principal && principal.username() != null) {
            return principal.username();
        }
        return shortId(user.getName());
    }

    private static String shortId(String sub) {
        return sub == null || sub.length() <= 8 ? String.valueOf(sub) : "пользователь " + sub.substring(0, 8) + "…";
    }
}
