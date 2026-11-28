package dev.serebriakov.fintech.access.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

public record AuthenticatedActor(
        String actorId,
        Set<String> roles
) {
    private static final String ROLE_PREFIX = "ROLE_";

    public AuthenticatedActor {
        roles = Collections.unmodifiableSet(new LinkedHashSet<>(roles));
    }

    public static AuthenticatedActor from(JwtAuthenticationToken authentication) {
        Set<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new AuthenticatedActor(
                authentication.getToken().getSubject(),
                roles
        );
    }
}
