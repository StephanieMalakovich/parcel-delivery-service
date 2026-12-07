package by.delivery.notification_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notifications")
public record NotificationProperties(
        String exchange,
        String queue,
        String deadLetterExchange,
        String deadLetterQueue) {
}
