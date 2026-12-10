package by.delivery.notification_service.security;

import java.security.Principal;
import java.util.List;
import java.util.Set;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import by.delivery.notification_service.config.JwtProperties;
import by.delivery.notification_service.config.WebSocketConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final String BEARER = "Bearer ";

    private final JwtDecoder jwtDecoder;
    private final JwtProperties jwtProperties;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            accessor.setUser(authenticate(accessor));
        } else if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscription(accessor);
        } else if (command == StompCommand.SEND) {
            throw new MessagingException("Канал только для получения уведомлений: отправка сообщений запрещена");
        }
        return message;
    }

    private StompPrincipal authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null) {
            header = accessor.getFirstNativeHeader("authorization");
        }
        if (header == null || !header.startsWith(BEARER)) {
            log.warn("[WebSocket] Отказ в подключении: нет заголовка Authorization: Bearer <JWT>");
            throw new MessagingException("Нужен заголовок Authorization: Bearer <JWT> в кадре CONNECT");
        }
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(header.substring(BEARER.length()).trim());
        } catch (JwtException e) {
            log.warn("[WebSocket] Отказ в подключении: токен не прошёл проверку: {}", e.getMessage());
            throw new MessagingException("Токен не прошёл проверку: " + e.getMessage());
        }
        List<String> roles = jwt.getClaimAsStringList(jwtProperties.rolesClaim());
        return new StompPrincipal(
                jwt.getSubject(),
                jwt.getClaimAsString("preferred_username"),
                roles == null ? Set.of() : Set.copyOf(roles));
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        String destination = accessor.getDestination();
        if (!(user instanceof StompPrincipal principal)) {
            throw new MessagingException("Подписка без аутентификации запрещена");
        }
        if (WebSocketConfig.USER_QUEUE_SUBSCRIPTION.equals(destination)) {
            return;
        }
        if (WebSocketConfig.ADMIN_TOPIC.equals(destination)) {
            if (principal.isAdmin()) {
                return;
            }
            log.warn("[WebSocket] {} пытался подписаться на дашборд без роли ADMIN", principal.username());
            throw new MessagingException("Дашборд доступен только администратору");
        }
        log.warn("[WebSocket] {} пытался подписаться на неизвестный адрес {}", principal.username(), destination);
        throw new MessagingException("Подписка на " + destination + " запрещена");
    }
}
