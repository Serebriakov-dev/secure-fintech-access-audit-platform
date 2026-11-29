package dev.serebriakov.fintech.bff.client;

import dev.serebriakov.fintech.bff.api.AuditEventFilterInput;
import dev.serebriakov.fintech.bff.api.AuditEventView;
import dev.serebriakov.fintech.bff.api.AuditIntegrityView;
import dev.serebriakov.fintech.bff.api.PageView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Optional;

@Component
public class AuditServiceClient {

    private static final ParameterizedTypeReference<PageView<AuditEventView>>
            AUDIT_PAGE_TYPE = new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;

    public AuditServiceClient(
            @Qualifier("auditServiceRestClient") RestClient restClient
    ) {
        this.restClient = restClient;
    }

    public PageView<AuditEventView> findEvents(
            String token,
            AuditEventFilterInput filter,
            int page,
            int size
    ) {
        AuditEventFilterInput effective = filter == null
                ? new AuditEventFilterInput(
                        null, null, null, null, null,
                        null, null, null, null
                )
                : filter;
        UriComponentsBuilder uri = UriComponentsBuilder
                .fromPath("/api/v1/audit-events")
                .queryParamIfPresent(
                        "correlationId",
                        Optional.ofNullable(effective.correlationId())
                )
                .queryParamIfPresent(
                        "sourceService",
                        Optional.ofNullable(effective.sourceService())
                )
                .queryParamIfPresent(
                        "actorId",
                        Optional.ofNullable(effective.actorId())
                )
                .queryParamIfPresent(
                        "action",
                        Optional.ofNullable(effective.action())
                )
                .queryParamIfPresent(
                        "resourceType",
                        Optional.ofNullable(effective.resourceType())
                )
                .queryParamIfPresent(
                        "resourceId",
                        Optional.ofNullable(effective.resourceId())
                )
                .queryParamIfPresent(
                        "outcome",
                        Optional.ofNullable(effective.outcome())
                )
                .queryParamIfPresent(
                        "occurredFrom",
                        Optional.ofNullable(effective.occurredFrom())
                )
                .queryParamIfPresent(
                        "occurredTo",
                        Optional.ofNullable(effective.occurredTo())
                )
                .queryParam("page", page)
                .queryParam("size", size);
        return restClient.get()
                .uri(uri.toUriString())
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        DownstreamResponseHandlers::throwIfError
                )
                .body(AUDIT_PAGE_TYPE);
    }

    public AuditIntegrityView verifyIntegrity(String token) {
        return restClient.post()
                .uri("/api/v1/audit-integrity/verifications")
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .onStatus(
                        HttpStatusCode::isError,
                        DownstreamResponseHandlers::throwIfError
                )
                .body(AuditIntegrityView.class);
    }
}
