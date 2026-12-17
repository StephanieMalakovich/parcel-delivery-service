package by.delivery.notification_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(String issuerUri, String jwkSetUri, String rolesClaim) {
}
