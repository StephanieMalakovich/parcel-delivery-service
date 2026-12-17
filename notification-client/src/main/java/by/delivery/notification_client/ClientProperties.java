package by.delivery.notification_client;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "client")
public record ClientProperties(String wsUrl, String tokenUrl, String clientId, Duration reconnectDelay) {
}
