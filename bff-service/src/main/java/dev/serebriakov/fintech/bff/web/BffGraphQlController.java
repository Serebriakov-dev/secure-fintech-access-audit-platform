package dev.serebriakov.fintech.bff.web;

import dev.serebriakov.fintech.bff.api.AccessAssignmentView;
import dev.serebriakov.fintech.bff.api.AccessRequestSummaryView;
import dev.serebriakov.fintech.bff.api.AuditEventFilterInput;
import dev.serebriakov.fintech.bff.api.AuditEventView;
import dev.serebriakov.fintech.bff.api.AuditIntegrityView;
import dev.serebriakov.fintech.bff.api.DashboardView;
import dev.serebriakov.fintech.bff.api.PageView;
import dev.serebriakov.fintech.bff.client.AccessServiceClient;
import dev.serebriakov.fintech.bff.client.AuditServiceClient;
import dev.serebriakov.fintech.bff.security.SessionAccessTokenProvider;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
public class BffGraphQlController {

    private final AccessServiceClient accessService;
    private final AuditServiceClient auditService;
    private final SessionAccessTokenProvider tokenProvider;

    public BffGraphQlController(
            AccessServiceClient accessService,
            AuditServiceClient auditService,
            SessionAccessTokenProvider tokenProvider
    ) {
        this.accessService = accessService;
        this.auditService = auditService;
        this.tokenProvider = tokenProvider;
    }

    @QueryMapping
    public DashboardView dashboard() {
        String token = tokenProvider.currentAccessToken();
        PageView<AccessRequestSummaryView> requests =
                accessService.findOwnRequests(token, "PENDING", 0, 1);
        PageView<AccessAssignmentView> assignments =
                accessService.findAssignments(token, "ACTIVE", 0, 1);
        AuditIntegrityView integrity = auditService.verifyIntegrity(token);
        return new DashboardView(
                requests.totalElements(),
                assignments.totalElements(),
                integrity.status(),
                integrity.checkedEvents()
        );
    }

    @QueryMapping
    public PageView<AccessRequestSummaryView> myAccessRequests(
            @Argument String status,
            @Argument int page,
            @Argument int size
    ) {
        return accessService.findOwnRequests(
                tokenProvider.currentAccessToken(),
                status,
                page,
                size
        );
    }

    @QueryMapping
    public PageView<AccessRequestSummaryView> approvalQueue(
            @Argument int page,
            @Argument int size
    ) {
        return accessService.findApprovalQueue(
                tokenProvider.currentAccessToken(),
                page,
                size
        );
    }

    @QueryMapping
    public PageView<AccessAssignmentView> accessAssignments(
            @Argument String status,
            @Argument int page,
            @Argument int size
    ) {
        return accessService.findAssignments(
                tokenProvider.currentAccessToken(),
                status,
                page,
                size
        );
    }

    @QueryMapping
    public PageView<AuditEventView> auditEvents(
            @Argument AuditEventFilterInput filter,
            @Argument int page,
            @Argument int size
    ) {
        return auditService.findEvents(
                tokenProvider.currentAccessToken(),
                filter,
                page,
                size
        );
    }

    @QueryMapping
    public AuditIntegrityView auditIntegrity() {
        return auditService.verifyIntegrity(
                tokenProvider.currentAccessToken()
        );
    }
}
