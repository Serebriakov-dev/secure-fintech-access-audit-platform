package dev.serebriakov.fintech.access;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;
import dev.serebriakov.fintech.access.audit.AuditOutboxStore;
import dev.serebriakov.fintech.access.audit.OutboxAuditEvent;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "app.audit.outbox.enabled=false")
@Import(TestcontainersConfiguration.class)
class AuditOutboxIntegrationTest {

    @Autowired
    private AuditEventOutbox auditEventOutbox;

    @Autowired
    private AuditOutboxStore auditOutboxStore;

    @Autowired
    private AccessRequestStore accessRequestStore;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void claimsPublishesAndCleansUpOutboxEvent() {
        AuditEvent event = auditEvent();
        UUID workerId = UUID.randomUUID();
        enqueue(event);
        Instant claimedAt = Instant.now().plusSeconds(1);

        List<OutboxAuditEvent> claimed = auditOutboxStore.claimBatch(
                workerId,
                claimedAt,
                claimedAt.minusSeconds(30),
                10
        );

        assertThat(claimed).hasSize(1);
        assertThat(claimed.getFirst().event()).isEqualTo(event);
        assertThat(claimed.getFirst().attemptCount()).isEqualTo(1);
        assertThat(auditOutboxStore.claimBatch(
                UUID.randomUUID(),
                claimedAt.plusSeconds(1),
                claimedAt.minusSeconds(29),
                10
        )).isEmpty();

        assertThat(auditOutboxStore.markPublished(
                event.eventId(),
                workerId,
                claimedAt.plusSeconds(2)
        )).isTrue();
        assertThat(outboxStatus(event.eventId())).isEqualTo("PUBLISHED");

        int deleted = auditOutboxStore.deletePublishedBefore(
                claimedAt.plusSeconds(3),
                10
        );
        assertThat(deleted).isEqualTo(1);
        assertThat(outboxCount(event.eventId())).isZero();
    }

    @Test
    void reclaimsEventAfterWorkerLockBecomesStale() {
        AuditEvent event = auditEvent();
        UUID firstWorker = UUID.randomUUID();
        UUID recoveryWorker = UUID.randomUUID();
        enqueue(event);
        Instant firstClaim = Instant.now().plusSeconds(1);

        auditOutboxStore.claimBatch(
                firstWorker,
                firstClaim,
                firstClaim.minusSeconds(30),
                10
        );
        List<OutboxAuditEvent> recovered = auditOutboxStore.claimBatch(
                recoveryWorker,
                firstClaim.plusSeconds(31),
                firstClaim.plusSeconds(1),
                10
        );

        assertThat(recovered).hasSize(1);
        assertThat(recovered.getFirst().attemptCount()).isEqualTo(2);
        assertThat(auditOutboxStore.markFailed(
                event.eventId(),
                recoveryWorker,
                "Test cleanup"
        )).isTrue();
    }

    @Test
    void rollsBackBusinessDataAndAuditEventTogether() {
        UUID requestId = UUID.randomUUID();
        AuditEvent event = auditEvent(requestId);
        AccessRequest request = accessRequest(requestId);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            accessRequestStore.save(request);
            auditEventOutbox.enqueue(event);
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("force rollback");

        assertThat(requestCount(requestId)).isZero();
        assertThat(outboxCount(event.eventId())).isZero();
    }

    private String outboxStatus(UUID eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM audit_event_outbox WHERE event_id = ?",
                String.class,
                eventId
        );
    }

    private void enqueue(AuditEvent event) {
        transactionTemplate.executeWithoutResult(
                status -> auditEventOutbox.enqueue(event)
        );
    }

    private long outboxCount(UUID eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_event_outbox WHERE event_id = ?",
                Long.class,
                eventId
        );
    }

    private long requestCount(UUID requestId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM access_requests WHERE request_id = ?",
                Long.class,
                requestId
        );
    }

    private static AuditEvent auditEvent() {
        return auditEvent(UUID.randomUUID());
    }

    private static AuditEvent auditEvent(UUID requestId) {
        return new AuditEvent(
                UUID.randomUUID(),
                1,
                Instant.parse("2026-11-28T17:59:00Z"),
                "correlation-" + requestId,
                "access-service",
                "requester-100",
                "ACCESS_REQUEST_CREATED",
                "ACCESS_REQUEST",
                requestId.toString(),
                "REQUIRES_APPROVAL"
        );
    }

    private static AccessRequest accessRequest(UUID requestId) {
        return new AccessRequest(
                requestId,
                Instant.parse("2026-11-28T17:59:00Z"),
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
                        List.of("MANAGER")
                )
        );
    }
}
