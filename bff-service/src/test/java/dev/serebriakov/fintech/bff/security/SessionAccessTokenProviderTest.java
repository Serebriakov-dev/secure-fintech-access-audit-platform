package dev.serebriakov.fintech.bff.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.core.OAuth2AccessToken;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SessionAccessTokenProviderTest {

    private final OAuth2AuthorizedClientManager manager =
            mock(OAuth2AuthorizedClientManager.class);
    private final SessionAccessTokenProvider provider =
            new SessionAccessTokenProvider(manager);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsTokenFromAuthorizedBrowserSession() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "user-42",
                        "n/a",
                        Set.of()
                )
        );
        OAuth2AuthorizedClient client = mock(OAuth2AuthorizedClient.class);
        when(client.getAccessToken()).thenReturn(new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "access-token",
                Instant.now().minusSeconds(10),
                Instant.now().plusSeconds(300)
        ));
        when(manager.authorize(any())).thenReturn(client);

        assertThat(provider.currentAccessToken()).isEqualTo("access-token");
    }

    @Test
    void rejectsMissingBrowserSession() {
        assertThatThrownBy(provider::currentAccessToken)
                .isInstanceOf(
                        AuthenticationCredentialsNotFoundException.class
                );
    }
}
