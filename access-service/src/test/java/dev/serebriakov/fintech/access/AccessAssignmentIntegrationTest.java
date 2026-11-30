package dev.serebriakov.fintech.access;

import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.application.AccessApprovalService;
import dev.serebriakov.fintech.access.application.SubmitAccessApprovalCommand;
import dev.serebriakov.fintech.access.application.port.out.AccessAssignmentRepository;
import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "app.audit.outbox.enabled=false",
        "app.access.assignment-expiration.enabled=false"
})
@Import(TestcontainersConfiguration.class)
class AccessAssignmentIntegrationTest {

    @Autowired
    private AccessAssignmentRepository assignmentRepository;

    @Autowired
    private AccessRequestStore requestStore;

    @Autowired
    private AccessApprovalService approvalService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void finalApprovalCreatesExactlyOneTimeBoundAssignment() {
        UUID requestId = UUID.fromString(
                "67777777-7777-7777-7777-777777777777"
        );
        requestStore.save(pendingRequest(requestId));

        approvalService.decide(
                requestId,
                "manager-100",
                Set.of("MANAGER"),
                new SubmitAccessApprovalCommand(
                        "MANAGER",
                        ApprovalDecision.APPROVE,
                        "Business need confirmed"
                )
        );
        assertThat(assignmentRepository.findByRequestId(requestId)).isEmpty();

        approvalService.decide(
                requestId,
                "owner-100",
                Set.of("APPLICATION_OWNER"),
                new SubmitAccessApprovalCommand(
                        "APPLICATION_OWNER",
                        ApprovalDecision.APPROVE,
                        "Application ownership confirmed"
                )
        );

        AccessAssignment assignment = assignmentRepository
                .findByRequestId(requestId)
                .orElseThrow();
        assertThat(assignment.status()).isEqualTo(AccessAssignmentStatus.ACTIVE);
        assertThat(assignment.grantedBy()).isEqualTo("owner-100");
        assertThat(assignment.validUntil())
                .isEqualTo(assignment.validFrom().plusSeconds(30L * 86_400));
        Long grantAuditEvents = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_event_outbox "
                        + "WHERE action = 'ACCESS_GRANTED' AND resource_id = ?",
                Long.class,
                assignment.assignmentId().toString()
        );
        assertThat(grantAuditEvents).isEqualTo(1L);
    }

    @Test
    void storesQueriesAndRevokesAssignment() {
        UUID requestId = UUID.fromString(
                "61111111-1111-1111-1111-111111111111"
        );
        UUID assignmentId = UUID.fromString(
                "62222222-2222-2222-2222-222222222222"
        );
        requestStore.save(approvedRequest(requestId));
        AccessAssignment assignment = assignment(
                assignmentId,
                requestId,
                Instant.parse("2026-12-28T20:00:00Z")
        );

        assertThat(assignmentRepository.create(assignment)).isTrue();
        assertThat(assignmentRepository.create(assignment)).isFalse();

        PageResult<AccessAssignment> visible = assignmentRepository.findVisible(
                "target-100",
                false,
                AccessAssignmentStatus.ACTIVE,
                0,
                20
        );
        assertThat(visible.items()).extracting(AccessAssignment::assignmentId)
                .contains(assignmentId);
        assertThat(visible.totalElements()).isPositive();

        AccessAssignment revoked = assignmentRepository.revoke(
                assignmentId,
                Instant.parse("2026-11-28T21:00:00Z"),
                "admin-100",
                "Employment ended"
        ).orElseThrow();
        assertThat(revoked.status()).isEqualTo(AccessAssignmentStatus.REVOKED);
        assertThat(revoked.revokedBy()).isEqualTo("admin-100");
        assertThat(assignmentRepository.revoke(
                assignmentId,
                Instant.parse("2026-11-28T21:01:00Z"),
                "admin-200",
                "Repeated request"
        )).isEmpty();
    }

    @Test
    void expiresOnlyDueActiveAssignments() {
        UUID dueRequestId = UUID.fromString(
                "63333333-3333-3333-3333-333333333333"
        );
        UUID futureRequestId = UUID.fromString(
                "64444444-4444-4444-4444-444444444444"
        );
        UUID dueAssignmentId = UUID.fromString(
                "65555555-5555-5555-5555-555555555555"
        );
        UUID futureAssignmentId = UUID.fromString(
                "66666666-6666-6666-6666-666666666666"
        );
        requestStore.save(approvedRequest(dueRequestId));
        requestStore.save(approvedRequest(futureRequestId));
        assignmentRepository.create(assignment(
                dueAssignmentId,
                dueRequestId,
                Instant.parse("2026-11-28T19:00:00Z")
        ));
        assignmentRepository.create(assignment(
                futureAssignmentId,
                futureRequestId,
                Instant.parse("2026-12-28T20:00:00Z")
        ));

        List<AccessAssignment> expired = assignmentRepository.expireDue(
                Instant.parse("2026-11-28T20:00:00Z"),
                10
        );

        assertThat(expired).extracting(AccessAssignment::assignmentId)
                .containsExactly(dueAssignmentId);
        assertThat(assignmentRepository.findById(dueAssignmentId).orElseThrow()
                .status()).isEqualTo(AccessAssignmentStatus.EXPIRED);
        assertThat(assignmentRepository.findById(futureAssignmentId).orElseThrow()
                .status()).isEqualTo(AccessAssignmentStatus.ACTIVE);
    }

    private static AccessRequest approvedRequest(UUID requestId) {
        return new AccessRequest(
                requestId,
                Instant.parse("2026-11-28T18:00:00Z"),
                "correlation-" + requestId,
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                30,
                AccessRequestStatus.APPROVED,
                new PolicyDecision(
                        PolicyDecisionType.ALLOW,
                        PolicyRiskLevel.LOW,
                        "2026.11.1",
                        30,
                        List.of("ENTITLEMENT_ALLOWED"),
                        List.of("catalog:payment-viewer"),
                        List.of()
                )
        );
    }

    private static AccessRequest pendingRequest(UUID requestId) {
        return new AccessRequest(
                requestId,
                Instant.parse("2026-11-28T18:00:00Z"),
                "correlation-" + requestId,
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

    private static AccessAssignment assignment(
            UUID assignmentId,
            UUID requestId,
            Instant validUntil
    ) {
        return new AccessAssignment(
                assignmentId,
                requestId,
                "correlation-" + requestId,
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                Instant.parse("2026-11-28T18:00:00Z"),
                "POLICY_ENGINE",
                Instant.parse("2026-11-28T18:00:00Z"),
                validUntil,
                AccessAssignmentStatus.ACTIVE,
                null,
                null,
                null
        );
    }
}
