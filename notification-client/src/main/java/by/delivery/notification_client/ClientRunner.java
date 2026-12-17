package by.delivery.notification_client;

import java.util.concurrent.CountDownLatch;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ClientRunner implements CommandLineRunner {

    private final KeycloakTokenProvider tokenProvider;
    private final NotificationStompClient client;
    private final ConsolePrinter printer;

    @Override
    public void run(String... args) throws InterruptedException {
        try {
            tokenProvider.validateArguments();
        } catch (IllegalArgumentException e) {
            printer.error(e.getMessage());
            System.exit(2);
        }
        printer.info("Клиент уведомлений сервиса доставки посылок");
        client.connect();
        new CountDownLatch(1).await();
    }
}
