package dev.serebriakov.fintech.bff.web;

import dev.serebriakov.fintech.bff.client.AccessServiceClient;
import dev.serebriakov.fintech.bff.security.SessionAccessTokenProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.UUID;

@RestController
public class AccessCommandController {

    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    private final AccessServiceClient accessService;
    private final SessionAccessTokenProvider tokenProvider;

    public AccessCommandController(
            AccessServiceClient accessService,
            SessionAccessTokenProvider tokenProvider
    ) {
        this.accessService = accessService;
        this.tokenProvider = tokenProvider;
    }

    @PostMapping("/api/v1/access-requests")
    public ResponseEntity<JsonNode> submitRequest(
            @RequestHeader(
                    name = CORRELATION_ID_HEADER,
                    required = false
            ) String correlationId,
            @RequestBody ObjectNode request
    ) {
        ObjectNode payload = request.deepCopy();
        if (!payload.hasNonNull("correlationId")) {
            payload.put(
                    "correlationId",
                    correlationId == null || correlationId.isBlank()
                            ? UUID.randomUUID().toString()
                            : correlationId
            );
        }
        return accessService.submitRequest(
                tokenProvider.currentAccessToken(),
                payload
        );
    }

    @PostMapping("/api/v1/access-requests/{requestId}/approvals")
    public ResponseEntity<JsonNode> submitApproval(
            @PathVariable UUID requestId,
            @RequestBody JsonNode request
    ) {
        return accessService.submitApproval(
                tokenProvider.currentAccessToken(),
                requestId,
                request
        );
    }

    @PostMapping("/api/v1/access-assignments/{assignmentId}/revocations")
    public ResponseEntity<JsonNode> revokeAssignment(
            @PathVariable UUID assignmentId,
            @RequestBody JsonNode request
    ) {
        return accessService.revokeAssignment(
                tokenProvider.currentAccessToken(),
                assignmentId,
                request
        );
    }
}
