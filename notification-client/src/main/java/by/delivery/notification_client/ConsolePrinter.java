package by.delivery.notification_client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class ConsolePrinter {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String INDENT = "           ";

    private final JsonMapper jsonMapper;

    public void info(String text) {
        System.out.println("[" + now() + "] " + text);
    }

    public void error(String text) {
        System.out.println("[" + now() + "] ОШИБКА: " + text);
    }

    public void notification(String channel, String json) {
        Map<?, ?> n;
        try {
            n = jsonMapper.readValue(json, Map.class);
        } catch (JacksonException e) {
            info(channel + " (не JSON): " + json);
            return;
        }
        StringBuilder out = new StringBuilder()
                .append("\n[").append(now()).append("] 🔔 ").append(channel).append(" · ").append(n.get("title"))
                .append('\n').append(INDENT).append(n.get("text"))
                .append('\n').append(INDENT).append("тип ").append(n.get("type"));
        if (n.get("orderId") != null) {
            out.append(" · заказ #").append(n.get("orderId"));
        }
        if (n.get("statusLabel") != null) {
            out.append(" · статус «").append(n.get("statusLabel")).append('»');
        }
        System.out.println(out);
    }

    private static String now() {
        return LocalTime.now().format(TIME);
    }
}
