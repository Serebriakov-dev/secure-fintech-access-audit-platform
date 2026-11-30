package dev.serebriakov.fintech.bff.client;

import dev.serebriakov.fintech.bff.api.AccessAssignmentView;
import dev.serebriakov.fintech.bff.api.AccessRequestSummaryView;
import dev.serebriakov.fintech.bff.api.PageView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.util.Optional;
import java.util.UUID;

@Component
public class AccessServiceClient {

    private static final ParameterizedTypeReference<
            PageView<AccessRequestSummaryView>> REQUEST_PAGE_TYPE =
            new ParameterizedTypeReference<>() {
            };
    private static final ParameterizedTypeReference<
            PageView<AccessAssignmentView>> ASSIGNMENT_PAGE_TYPE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;

    public AccessServiceClient(
            @Qualifier("accessServiceRestClient") RestClient restClient
    ) {
        this.restClient = restClient;
    }

    public PageView<AccessRequestSummaryView> findOwnRequests(
            String token,
            String status,
            int page,
            int size
    ) {
        String path = UriComponentsBuilder
                .fromPath("/api/v1/access-requests")
                .queryParamIfPresent("status", Optional.ofNullable(status))
                .queryParam("page", page)
                .queryParam("size", size)
                .toUriString();
        return get(token, path, REQUEST_PAGE_TYPE);
    }

    public PageView<AccessRequestSummaryView> findApprovalQueue(
            String token,
            int page,
            int size
    ) {
        String path = UriComponentsBuilder
                .fromPath("/api/v1/access-requests/approval-queue")
                .queryParam("page", page)
                .queryParam("size", size)
                .toUriString();
        return get(token, path, REQUEST_PAGE_TYPE);
    }

    public PageView<AccessAssignmentView> findAssignments(
            String token,
            String status,
            int page,
            int size
    ) {
        String path = UriComponentsBuilder
                .fromPath("/api/v1/access-assignments")
                .queryParamIfPresent("status", Optional.ofNullable(status))
                .queryParam("page", page)
                .queryParam("size", size)
                .toUriString();
        return get(token, path, ASSIGNMENT_PAGE_TYPE);
    }

    public ResponseEntity<JsonNode> submitRequest(
            String token,
            JsonNode request
    ) {
        return post(token, "/api/v1/access-requests", request);
    }

    public ResponseEntity<JsonNode> submitApproval(
            String token,
            UUID requestId,
            JsonNode request
    ) {
        return post(
                token,
                "/api/v1/access-requests/%s/approvals".formatted(requestId),
                request
        );
    }

    public ResponseEntity<JsonNode> revokeAssignment(
            String token,
            UUID assignmentId,
            JsonNode request
    ) {
        return post(
                token,
                "/api/v1/access-assignments/%s/revocations"
                        .formatted(assignmentId),
                request
        );
    }

    private <T> T get(
            String token,
            String path,
            ParameterizedTypeReference<T> type
    ) {
        return restClient.get()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        DownstreamResponseHandlers::throwIfError
                )
                .body(type);
    }

    private ResponseEntity<JsonNode> post(
            String token,
            String path,
            JsonNode request
    ) {
        return restClient.post()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .body(request)
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        DownstreamResponseHandlers::throwIfError
                )
                .toEntity(JsonNode.class);
    }
}
