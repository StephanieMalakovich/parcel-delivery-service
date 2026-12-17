package by.delivery.main_service.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.messaging")
public record MessagingProperties(@DefaultValue("parcel.events") String exchange) {
}
