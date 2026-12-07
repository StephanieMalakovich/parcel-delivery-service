package by.delivery.notification_service.security;

import java.security.Principal;
import java.util.Set;

public record StompPrincipal(String sub, String username, Set<String> roles) implements Principal {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";

    @Override
    public String getName() {
        return sub;
    }

    public boolean isAdmin() {
        return roles.contains(ROLE_ADMIN);
    }
}
