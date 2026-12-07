package by.delivery.notification_client;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class AccessTokenTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void readsUsernameAndRolesFromPayload() {
        String jwt = jwt("""
                {"sub":"abc","preferred_username":"admin1","parcel_roles":["ROLE_ADMIN","default-roles-parcel"]}
                """);

        AccessToken token = AccessToken.parse(jwt, jsonMapper);

        assertThat(token.username()).isEqualTo("admin1");
        assertThat(token.roles()).containsExactly("ROLE_ADMIN");
        assertThat(token.isAdmin()).isTrue();
    }

    @Test
    void tokenWithoutRolesIsNotAdmin() {
        AccessToken token = AccessToken.parse(jwt("{\"preferred_username\":\"courier1\"}"), jsonMapper);

        assertThat(token.roles()).isEmpty();
        assertThat(token.isAdmin()).isFalse();
    }

    private static String jwt(String payloadJson) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString("{\"alg\":\"RS256\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + encoder.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8)) + ".signature";
    }
}
