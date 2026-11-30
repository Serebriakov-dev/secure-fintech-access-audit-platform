package dev.serebriakov.fintech.access;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.application.port.out.AccessApprovalStore;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import dev.serebriakov.fintech.access.domain.ApprovalWorkflow;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccessRequestPersistenceIntegrationTest {

    @Autowired
    private AccessRequestStore accessRequestStore;

    @Autowired
    private AccessApprovalStore accessApprovalStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void storesAccessRequestAndPolicyDecision() {
        AccessRequest request = new AccessRequest(
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                Instant.parse("2026-11-22T10:00:00Z"),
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
                        List.of("MANAGER", "APPLICATION_OWNER")
                )
        );

        accessRequestStore.save(request);

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM access_requests WHERE request_id = ?",
                Long.class,
                request.requestId()
        );
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM access_requests WHERE request_id = ?",
                String.class,
                request.requestId()
        );
        String policyDecision = jdbcTemplate.queryForObject(
                "SELECT policy_decision FROM access_requests WHERE request_id = ?",
                String.class,
                request.requestId()
        );
        Long approvalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM access_request_policy_required_approvals "
                        + "WHERE request_id = ?",
                Long.class,
                request.requestId()
        );

        assertThat(count).isEqualTo(1L);
        assertThat(status).isEqualTo("PENDING");
        assertThat(policyDecision).isEqualTo("REQUIRES_APPROVAL");
        assertThat(approvalCount).isEqualTo(2L);
    }

    @Test
    @Transactional
    void locksWorkflowAndStoresApprovalDecision() {
        UUID requestId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        AccessRequest request = pendingRequest(requestId);
        accessRequestStore.save(request);

        ApprovalWorkflow workflow = accessApprovalStore.lockWorkflow(requestId)
                .orElseThrow();
        assertThat(workflow.requiredRoles())
                .containsExactly("MANAGER", "APPLICATION_OWNER");

        accessApprovalStore.save(new AccessApproval(
                UUID.fromString("44444444-4444-4444-4444-444444444444"),
                requestId,
                Instant.parse("2026-11-28T14:00:00Z"),
                "manager-100",
                "MANAGER",
                ApprovalDecision.APPROVE,
                "Business need confirmed"
        ));
        accessApprovalStore.save(new AccessApproval(
                UUID.fromString("55555555-5555-5555-5555-555555555555"),
                requestId,
                Instant.parse("2026-11-28T14:05:00Z"),
                "owner-100",
                "APPLICATION_OWNER",
                ApprovalDecision.APPROVE,
                "Application ownership confirmed"
        ));

        accessApprovalStore.updateRequestStatus(
                requestId,
                AccessRequestStatus.APPROVED
        );

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM access_requests WHERE request_id = ?",
                String.class,
                requestId
        );
        Long approvalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM access_request_approvals WHERE request_id = ?",
                Long.class,
                requestId
        );

        assertThat(status).isEqualTo("APPROVED");
        assertThat(approvalCount).isEqualTo(2L);
    }

    private static AccessRequest pendingRequest(UUID requestId) {
        return new AccessRequest(
                requestId,
                Instant.parse("2026-11-28T13:00:00Z"),
                "correlation-approval-100",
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
                        List.of("MANAGER", "APPLICATION_OWNER")
                )
        );
    }
}
