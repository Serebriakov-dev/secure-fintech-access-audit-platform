package dev.serebriakov.fintech.bff.web;

import dev.serebriakov.fintech.bff.client.AccessServiceClient;
import dev.serebriakov.fintech.bff.security.SessionAccessTokenProvider;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccessCommandControllerTest {

    private final AccessServiceClient accessService =
            mock(AccessServiceClient.class);
    private final SessionAccessTokenProvider tokenProvider =
            mock(SessionAccessTokenProvider.class);
    private final AccessCommandController controller =
            new AccessCommandController(accessService, tokenProvider);

    @Test
    void injectsGatewayCorrelationIdAndRelaysSessionToken() {
        ObjectNode request = new ObjectMapper().createObjectNode()
                .put("targetUserId", "user-42")
                .put("targetApplication", "payments")
                .put("requestedEntitlement", "PAYMENT_VIEWER")
                .put("requestedDurationDays", 30);
        when(tokenProvider.currentAccessToken()).thenReturn("access-token");
        when(accessService.submitRequest(
                org.mockito.ArgumentMatchers.eq("access-token"),
                org.mockito.ArgumentMatchers.any(JsonNode.class)
        )).thenReturn(ResponseEntity.status(HttpStatus.CREATED).build());

        ResponseEntity<JsonNode> response = controller.submitRequest(
                "correlation-42",
                request
        );

        ArgumentCaptor<JsonNode> payload = ArgumentCaptor.forClass(
                JsonNode.class
        );
        verify(accessService).submitRequest(
                org.mockito.ArgumentMatchers.eq("access-token"),
                payload.capture()
        );
        assertThat(payload.getValue().get("correlationId").asText())
                .isEqualTo("correlation-42");
        assertThat(request.has("correlationId")).isFalse();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }
}
