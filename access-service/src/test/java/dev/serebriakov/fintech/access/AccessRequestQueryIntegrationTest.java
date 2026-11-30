package dev.serebriakov.fintech.access;

import dev.serebriakov.fintech.access.application.AccessRequestDetails;
import dev.serebriakov.fintech.access.application.AccessRequestSummary;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.application.port.out.AccessApprovalStore;
import dev.serebriakov.fintech.access.application.port.out.AccessRequestQueryRepository;
import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.domain.AccessApproval;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.audit.outbox.enabled=false")
@Import(TestcontainersConfiguration.class)
@Transactional
class AccessRequestQueryIntegrationTest {

    @Autowired
    private AccessRequestStore accessRequestStore;

    @Autowired
    private AccessApprovalStore accessApprovalStore;

    @Autowired
    private AccessRequestQueryRepository queryRepository;

    @Test
    void reconstructsRequestPolicyAndApprovalHistory() {
        UUID requestId = UUID.randomUUID();
        AccessRequest request = request(
                requestId,
                "requester-detail-" + requestId,
                AccessRequestStatus.PENDING,
                List.of("MANAGER", "APPLICATION_OWNER")
        );
        accessRequestStore.save(request);
        accessApprovalStore.save(new AccessApproval(
                UUID.randomUUID(),
                requestId,
                Instant.parse("2026-11-28T20:05:00Z"),
                "manager-detail-100",
                "MANAGER",
                ApprovalDecision.APPROVE,
                "Business need confirmed"
        ));

        AccessRequestDetails details = queryRepository
                .findDetailsById(requestId)
                .orElseThrow();

        assertThat(details.request()).isEqualTo(request);
        assertThat(details.approvals()).hasSize(1);
        assertThat(details.approvals().getFirst().approvalRole())
                .isEqualTo("MANAGER");
        assertThat(details.approvals().getFirst().comment())
                .isEqualTo("Business need confirmed");
    }

    @Test
    void filtersAndPaginatesRequestsByRequesterAndStatus() {
        String requesterId = "requester-list-" + UUID.randomUUID();
        AccessRequest pending = request(
                UUID.randomUUID(),
                requesterId,
                AccessRequestStatus.PENDING,
                List.of("MANAGER")
        );
        AccessRequest approved = request(
                UUID.randomUUID(),
                requesterId,
                AccessRequestStatus.APPROVED,
                List.of()
        );
        accessRequestStore.save(pending);
        accessRequestStore.save(approved);

        PageResult<AccessRequestSummary> result = queryRepository.findByRequester(
                requesterId,
                AccessRequestStatus.PENDING,
                0,
                1
        );

        assertThat(result.items()).extracting(AccessRequestSummary::requestId)
                .containsExactly(pending.requestId());
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.totalPages()).isEqualTo(1);
    }

    @Test
    void approvalQueueExcludesOwnAndCompletedRequests() {
        String approverId = "manager-queue-" + UUID.randomUUID();
        AccessRequest eligible = request(
                UUID.randomUUID(),
                "requester-eligible-" + UUID.randomUUID(),
                AccessRequestStatus.PENDING,
                List.of("MANAGER")
        );
        AccessRequest own = request(
                UUID.randomUUID(),
                approverId,
                AccessRequestStatus.PENDING,
                List.of("MANAGER")
        );
        AccessRequest alreadyCompleted = request(
                UUID.randomUUID(),
                "requester-completed-" + UUID.randomUUID(),
                AccessRequestStatus.PENDING,
                List.of("MANAGER", "APPLICATION_OWNER")
        );
        AccessRequest wrongRole = request(
                UUID.randomUUID(),
                "requester-owner-" + UUID.randomUUID(),
                AccessRequestStatus.PENDING,
                List.of("APPLICATION_OWNER")
        );
        accessRequestStore.save(eligible);
        accessRequestStore.save(own);
        accessRequestStore.save(alreadyCompleted);
        accessRequestStore.save(wrongRole);
        accessApprovalStore.save(new AccessApproval(
                UUID.randomUUID(),
                alreadyCompleted.requestId(),
                Instant.parse("2026-11-28T20:05:00Z"),
                "another-manager-100",
                "MANAGER",
                ApprovalDecision.APPROVE,
                "Reviewed"
        ));

        PageResult<AccessRequestSummary> result =
                queryRepository.findApprovalQueue(
                        approverId,
                        Set.of("MANAGER"),
                        0,
                        20
                );

        assertThat(result.items()).extracting(AccessRequestSummary::requestId)
                .containsExactly(eligible.requestId());
        assertThat(result.totalElements()).isEqualTo(1);
    }

    private static AccessRequest request(
            UUID requestId,
            String requesterId,
            AccessRequestStatus status,
            List<String> requiredApprovals
    ) {
        PolicyDecisionType decision = status == AccessRequestStatus.PENDING
                ? PolicyDecisionType.REQUIRES_APPROVAL
                : PolicyDecisionType.ALLOW;
        return new AccessRequest(
                requestId,
                Instant.parse("2026-11-28T20:00:00Z"),
                "correlation-" + requestId,
                requesterId,
                "target-" + requestId,
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                status,
                new PolicyDecision(
                        decision,
                        PolicyRiskLevel.HIGH,
                        "2026.11.1",
                        90,
                        List.of("APPROVAL_REQUIRED"),
                        List.of("catalog:payment-reviewer"),
                        requiredApprovals
                )
        );
    }
}
