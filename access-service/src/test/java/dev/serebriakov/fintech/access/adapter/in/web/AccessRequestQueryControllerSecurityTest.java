package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessRequestDetails;
import dev.serebriakov.fintech.access.application.AccessRequestQueryService;
import dev.serebriakov.fintech.access.application.AccessRequestSummary;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import dev.serebriakov.fintech.access.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccessRequestQueryController.class)
@Import(SecurityConfiguration.class)
class AccessRequestQueryControllerSecurityTest {

    private static final UUID REQUEST_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessRequestQueryService queryService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void rejectsUnauthenticatedQuery() throws Exception {
        mockMvc.perform(get("/api/v1/access-requests"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(queryService);
    }

    @Test
    void returnsAuthenticatedUsersRequestsWithPagination() throws Exception {
        when(queryService.findOwnRequests(
                any(AuthenticatedActor.class),
                eq(AccessRequestStatus.PENDING),
                eq(0),
                eq(20)
        )).thenReturn(PageResult.of(List.of(summary()), 0, 20, 1));

        mockMvc.perform(get("/api/v1/access-requests")
                        .param("status", "PENDING")
                        .with(jwt().jwt(token -> token.subject("requester-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].requestId")
                        .value(REQUEST_ID.toString()))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));

        verify(queryService).findOwnRequests(
                eq(new AuthenticatedActor(
                        "requester-100",
                        Set.of("ACCESS_REQUESTER")
                )),
                eq(AccessRequestStatus.PENDING),
                eq(0),
                eq(20)
        );
    }

    @Test
    void rejectsApprovalQueueWithoutApprovalRole() throws Exception {
        mockMvc.perform(get("/api/v1/access-requests/approval-queue")
                        .with(jwt().jwt(token -> token.subject("requester-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(queryService);
    }

    @Test
    void passesApproverIdentityAndRolesToQueueService() throws Exception {
        when(queryService.findApprovalQueue(
                any(AuthenticatedActor.class),
                eq(0),
                eq(20)
        )).thenReturn(PageResult.of(List.of(summary()), 0, 20, 1));

        mockMvc.perform(get("/api/v1/access-requests/approval-queue")
                        .with(jwt().jwt(token -> token.subject("manager-100"))
                                .authorities(
                                        new SimpleGrantedAuthority("ROLE_MANAGER"),
                                        new SimpleGrantedAuthority("SCOPE_openid")
                                )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].requestId")
                        .value(REQUEST_ID.toString()));

        verify(queryService).findApprovalQueue(
                eq(new AuthenticatedActor("manager-100", Set.of("MANAGER"))),
                eq(0),
                eq(20)
        );
    }

    @Test
    void returnsRequestDetailsAndApprovalHistory() throws Exception {
        when(queryService.getDetails(eq(REQUEST_ID), any(AuthenticatedActor.class)))
                .thenReturn(details());

        mockMvc.perform(get("/api/v1/access-requests/{requestId}", REQUEST_ID)
                        .with(jwt().jwt(token -> token.subject("requester-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.requestId")
                        .value(REQUEST_ID.toString()))
                .andExpect(jsonPath("$.request.policyDecision.riskLevel")
                        .value("HIGH"))
                .andExpect(jsonPath("$.approvals[0].approvalRole")
                        .value("MANAGER"));
    }

    @Test
    void rejectsOversizedPage() throws Exception {
        mockMvc.perform(get("/api/v1/access-requests")
                        .param("size", "101")
                        .with(jwt().jwt(token -> token.subject("requester-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER"))))
                .andExpect(status().isBadRequest());
    }

    private static AccessRequestSummary summary() {
        return new AccessRequestSummary(
                REQUEST_ID,
                Instant.parse("2026-11-28T20:00:00Z"),
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                AccessRequestStatus.PENDING,
                PolicyDecisionType.REQUIRES_APPROVAL,
                PolicyRiskLevel.HIGH
        );
    }

    private static AccessRequestDetails details() {
        AccessRequest request = new AccessRequest(
                REQUEST_ID,
                Instant.parse("2026-11-28T20:00:00Z"),
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                AccessRequestStatus.PENDING,
                new PolicyDecision(
                        PolicyDecisionType.REQUIRES_APPROVAL,
                        PolicyRiskLevel.HIGH,
                        "2026.11.1",
                        90,
                        List.of("APPROVAL_REQUIRED"),
                        List.of("catalog:payment-reviewer"),
                        List.of("MANAGER")
                )
        );
        AccessApproval approval = new AccessApproval(
                UUID.fromString("22222222-2222-2222-2222-222222222222"),
                REQUEST_ID,
                Instant.parse("2026-11-28T20:05:00Z"),
                "manager-100",
                "MANAGER",
                ApprovalDecision.APPROVE,
                "Reviewed"
        );
        return new AccessRequestDetails(request, List.of(approval));
    }
}
