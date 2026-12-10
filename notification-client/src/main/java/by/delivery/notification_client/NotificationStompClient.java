package by.delivery.notification_client;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.messaging.converter.CompositeMessageConverter;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class NotificationStompClient {

    static final String PERSONAL_QUEUE = "/user/queue/notifications";
    static final String ADMIN_DASHBOARD = "/topic/admin-dashboard";

    private final ClientProperties properties;
    private final KeycloakTokenProvider tokenProvider;
    private final ConsolePrinter printer;
    private final ThreadPoolTaskScheduler scheduler;
    private final WebSocketStompClient stompClient;
    private final AtomicBoolean reconnectScheduled = new AtomicBoolean(false);

    private volatile StompSession session;

    public NotificationStompClient(ClientProperties properties, KeycloakTokenProvider tokenProvider,
                                   ConsolePrinter printer) {
        this.properties = properties;
        this.tokenProvider = tokenProvider;
        this.printer = printer;

        this.scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("stomp-client-");
        scheduler.initialize();

        this.stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new CompositeMessageConverter(
                List.of(new StringMessageConverter(), new JsonTextMessageConverter())));
        stompClient.setTaskScheduler(scheduler);
        stompClient.setDefaultHeartbeat(new long[] {10_000, 10_000});
    }

    public void connect() {
        AccessToken token;
        try {
            token = tokenProvider.obtain();
        } catch (Exception e) {
            printer.error("не удалось получить токен: " + e.getMessage());
            scheduleReconnect();
            return;
        }
        printer.info("Вошли как " + token.username() + " " + token.roles() + ", подключаемся к " + properties.wsUrl());

        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token.value());

        stompClient.connectAsync(properties.wsUrl(), new WebSocketHttpHeaders(), connectHeaders,
                        new SessionHandler(token))
                .whenComplete((connected, error) -> {
                    if (error != null) {
                        printer.error("подключение не удалось: " + rootMessage(error));
                        scheduleReconnect();
                    }
                });
    }

    private void scheduleReconnect() {
        if (tokenProvider.usesFixedToken() && session == null && !reconnectScheduled.get()) {
            printer.info("Токен передан вручную: если он истёк, получите новый и перезапустите клиент");
        }
        if (reconnectScheduled.compareAndSet(false, true)) {
            printer.info("Повторное подключение через " + properties.reconnectDelay().toSeconds() + " с…");
            scheduler.schedule(() -> {
                reconnectScheduled.set(false);
                connect();
            }, Instant.now().plus(properties.reconnectDelay()));
        }
    }

    @PreDestroy
    public void close() {
        StompSession current = session;
        if (current != null && current.isConnected()) {
            current.disconnect();
        }
        stompClient.stop();
        scheduler.shutdown();
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    private final class SessionHandler extends StompSessionHandlerAdapter {

        private final AccessToken token;

        private SessionHandler(AccessToken token) {
            this.token = token;
        }

        @Override
        public void afterConnected(StompSession newSession, StompHeaders connectedHeaders) {
            session = newSession;
            printer.info("Подключено. Сессия " + newSession.getSessionId());

            newSession.subscribe(PERSONAL_QUEUE, new PrintingHandler("ЛИЧНОЕ"));
            printer.info("Подписка: " + PERSONAL_QUEUE + " — личные уведомления");
            if (token.isAdmin()) {
                newSession.subscribe(ADMIN_DASHBOARD, new PrintingHandler("ДАШБОРД"));
                printer.info("Подписка: " + ADMIN_DASHBOARD + " — live-дашборд администратора");
            }
            printer.info("Ждём уведомления… (Ctrl+C — выход)");
        }

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return String.class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            printer.error("сервер: " + headers.getFirst("message") + (payload == null ? "" : " — " + payload));
        }

        @Override
        public void handleException(StompSession failed, StompCommand command, StompHeaders headers,
                                    byte[] payload, Throwable exception) {
            printer.error("ошибка обработки кадра " + command + ": " + rootMessage(exception));
        }

        @Override
        public void handleTransportError(StompSession failed, Throwable exception) {
            session = null;
            printer.error("соединение потеряно: " + rootMessage(exception));
            scheduleReconnect();
        }
    }

    private final class PrintingHandler implements StompFrameHandler {

        private final String channel;

        private PrintingHandler(String channel) {
            this.channel = channel;
        }

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return String.class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            printer.notification(channel, String.valueOf(payload));
        }
    }
}
