package by.delivery.notification_client;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;

public record AccessToken(String value, String username, List<String> roles) {

    public static AccessToken parse(String jwt, JsonMapper jsonMapper) {
        String[] parts = jwt.split("\\.");
        if (parts.length < 2) {
            throw new IllegalArgumentException("Это не JWT: ожидалось три части через точку");
        }
        byte[] payload = Base64.getUrlDecoder().decode(parts[1]);
        Map<?, ?> claims = jsonMapper.readValue(new String(payload, StandardCharsets.UTF_8), Map.class);
        Object roles = claims.get("parcel_roles");
        List<String> roleList = roles instanceof List<?> list
                ? list.stream().map(String::valueOf).filter(role -> role.startsWith("ROLE_")).toList()
                : List.of();
        return new AccessToken(jwt, String.valueOf(claims.get("preferred_username")), roleList);
    }

    public boolean isAdmin() {
        return roles.contains("ROLE_ADMIN");
    }
}
