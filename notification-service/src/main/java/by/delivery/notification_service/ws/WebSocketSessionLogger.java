package by.delivery.notification_service.ws;

import java.security.Principal;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

import by.delivery.notification_service.security.StompPrincipal;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class WebSocketSessionLogger {

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        log.info("[WebSocket] Подключился {}", describe(event.getUser()));
    }

    @EventListener
    public void onSubscribe(SessionSubscribeEvent event) {
        String destination = StompHeaderAccessor.wrap(event.getMessage()).getDestination();
        log.info("[WebSocket] {} подписался на {}", describe(event.getUser()), destination);
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        log.info("[WebSocket] Отключился {} (статус {})", describe(event.getUser()), event.getCloseStatus());
    }

    private static String describe(Principal user) {
        if (user instanceof StompPrincipal principal) {
            return principal.username() + " " + principal.roles();
        }
        return user == null ? "анонимный клиент" : user.getName();
    }
}
