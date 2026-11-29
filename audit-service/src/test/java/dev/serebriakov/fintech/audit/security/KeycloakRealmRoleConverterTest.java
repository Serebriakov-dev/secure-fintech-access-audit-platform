package dev.serebriakov.fintech.audit.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter =
            new KeycloakRealmRoleConverter();

    @Test
    void convertsKeycloakRealmRoles() {
        Jwt jwt = jwt(Map.of(
                "realm_access",
                Map.of("roles", List.of("AUDITOR", "SECURITY_OFFICER"))
        ));

        assertThat(converter.convert(jwt))
                .extracting("authority")
                .containsExactly("ROLE_AUDITOR", "ROLE_SECURITY_OFFICER");
    }

    @Test
    void returnsEmptyAuthoritiesForMissingRealmClaim() {
        assertThat(converter.convert(jwt(Map.of(
                "sub", "user-without-realm-roles"
        )))).isEmpty();
    }

    private static Jwt jwt(Map<String, Object> claims) {
        return new Jwt(
                "token",
                Instant.parse("2026-11-29T09:00:00Z"),
                Instant.parse("2026-11-29T10:00:00Z"),
                Map.of("alg", "RS256"),
                claims
        );
    }
}
