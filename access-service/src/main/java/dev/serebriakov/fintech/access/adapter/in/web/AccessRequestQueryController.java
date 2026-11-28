package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessRequestDetails;
import dev.serebriakov.fintech.access.application.AccessRequestQueryService;
import dev.serebriakov.fintech.access.application.AccessRequestSummary;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/access-requests")
public class AccessRequestQueryController {

    private final AccessRequestQueryService queryService;

    public AccessRequestQueryController(AccessRequestQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/{requestId}")
    public AccessRequestDetailsResponse getDetails(
            @PathVariable UUID requestId,
            JwtAuthenticationToken authentication
    ) {
        AccessRequestDetails details = queryService.getDetails(
                requestId,
                AuthenticatedActor.from(authentication)
        );
        return AccessRequestDetailsResponse.from(details);
    }

    @GetMapping
    public PageResponse<AccessRequestSummaryResponse> findOwnRequests(
            JwtAuthenticationToken authentication,
            @RequestParam(required = false) AccessRequestStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int size
    ) {
        PageResult<AccessRequestSummary> result = queryService.findOwnRequests(
                AuthenticatedActor.from(authentication),
                status,
                page,
                size
        );
        return PageResponse.from(result, AccessRequestSummaryResponse::from);
    }

    @GetMapping("/approval-queue")
    public PageResponse<AccessRequestSummaryResponse> findApprovalQueue(
            JwtAuthenticationToken authentication,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int size
    ) {
        PageResult<AccessRequestSummary> result = queryService.findApprovalQueue(
                AuthenticatedActor.from(authentication),
                page,
                size
        );
        return PageResponse.from(result, AccessRequestSummaryResponse::from);
    }

    @GetMapping("/{requestId}/approvals")
    public List<ApprovalHistoryItemResponse> getApprovalHistory(
            @PathVariable UUID requestId,
            JwtAuthenticationToken authentication
    ) {
        List<AccessApproval> approvals = queryService.getApprovalHistory(
                requestId,
                AuthenticatedActor.from(authentication)
        );
        return approvals.stream()
                .map(ApprovalHistoryItemResponse::from)
                .toList();
    }
}
