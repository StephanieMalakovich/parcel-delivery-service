package by.delivery.notification_client;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class KeycloakTokenProvider {

    private final ClientProperties properties;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Value("${token:}")
    private String token;

    @Value("${login:}")
    private String login;

    @Value("${password:}")
    private String password;

    public boolean usesFixedToken() {
        return !token.isBlank();
    }

    public void validateArguments() {
        if (usesFixedToken()) {
            return;
        }
        if (login.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException(
                    "Укажите --login=<логин> --password=<пароль> или --token=<JWT>");
        }
    }

    public AccessToken obtain() throws IOException, InterruptedException {
        if (usesFixedToken()) {
            return AccessToken.parse(token.trim(), jsonMapper);
        }
        Map<String, String> form = new LinkedHashMap<>();
        form.put("grant_type", "password");
        form.put("client_id", properties.clientId());
        form.put("username", login);
        form.put("password", password);
        form.put("scope", "openid");

        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.tokenUrl()))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(encode(form)))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        Map<?, ?> body = jsonMapper.readValue(response.body(), Map.class);
        if (response.statusCode() != 200 || body.get("access_token") == null) {
            throw new IOException("Keycloak отказал во входе (HTTP " + response.statusCode() + "): "
                    + body.get("error") + " — " + body.get("error_description"));
        }
        return AccessToken.parse(String.valueOf(body.get("access_token")), jsonMapper);
    }

    private static String encode(Map<String, String> form) {
        return form.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}
