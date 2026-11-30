package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessAssignmentRepository;
import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;
import dev.serebriakov.fintech.access.audit.AuditEventFactory;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessAssignmentServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-28T20:00:00Z");
    private static final UUID REQUEST_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );
    private static final UUID ASSIGNMENT_ID = UUID.fromString(
            "22222222-2222-2222-2222-222222222222"
    );

    @Mock
    private AccessAssignmentRepository repository;

    @Mock
    private AuditEventOutbox auditEventOutbox;

    private AccessAssignmentService service;

    @BeforeEach
    void setUp() {
        service = new AccessAssignmentService(
                repository,
                new AuditEventFactory(),
                auditEventOutbox,
                new AccessAssignmentExpirationProperties(100),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void grantsTimeBoundAssignmentAndQueuesAuditEvent() {
        when(repository.create(any(AccessAssignment.class))).thenReturn(true);

        AccessAssignment result = service.grant(request(), "POLICY_ENGINE");

        ArgumentCaptor<AccessAssignment> assignmentCaptor =
                ArgumentCaptor.forClass(AccessAssignment.class);
        verify(repository).create(assignmentCaptor.capture());
        AccessAssignment stored = assignmentCaptor.getValue();
        assertThat(result).isEqualTo(stored);
        assertThat(stored.status()).isEqualTo(AccessAssignmentStatus.ACTIVE);
        assertThat(stored.validFrom()).isEqualTo(NOW);
        assertThat(stored.validUntil()).isEqualTo(NOW.plusSeconds(10L * 86_400));

        ArgumentCaptor<AuditEvent> eventCaptor =
                ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditEventOutbox).enqueue(eventCaptor.capture());
        assertThat(eventCaptor.getValue().action()).isEqualTo("ACCESS_GRANTED");
        assertThat(eventCaptor.getValue().resourceId())
                .isEqualTo(stored.assignmentId().toString());
    }

    @Test
    void returnsExistingAssignmentWithoutDuplicatingAuditEvent() {
        AccessAssignment existing = assignment(AccessAssignmentStatus.ACTIVE);
        when(repository.create(any(AccessAssignment.class))).thenReturn(false);
        when(repository.findByRequestId(REQUEST_ID))
                .thenReturn(Optional.of(existing));

        assertThat(service.grant(request(), "POLICY_ENGINE"))
                .isEqualTo(existing);

        verifyNoInteractions(auditEventOutbox);
    }

    @Test
    void hidesAssignmentFromUnrelatedUser() {
        when(repository.findById(ASSIGNMENT_ID))
                .thenReturn(Optional.of(assignment(AccessAssignmentStatus.ACTIVE)));

        assertThatThrownBy(() -> service.get(
                ASSIGNMENT_ID,
                new AuthenticatedActor("unrelated-100", Set.of("ACCESS_REQUESTER"))
        )).isInstanceOf(AccessAssignmentNotFoundException.class);
    }

    @Test
    void allowsAdministratorToRevokeActiveAssignment() {
        AccessAssignment active = assignment(AccessAssignmentStatus.ACTIVE);
        AccessAssignment revoked = revokedAssignment();
        when(repository.lockById(ASSIGNMENT_ID))
                .thenReturn(Optional.of(active));
        when(repository.revoke(
                ASSIGNMENT_ID,
                NOW,
                "admin-100",
                "Employment ended"
        )).thenReturn(Optional.of(revoked));

        AccessAssignment result = service.revoke(
                ASSIGNMENT_ID,
                new AuthenticatedActor("admin-100", Set.of("ACCESS_ADMIN")),
                "Employment ended"
        );

        assertThat(result.status()).isEqualTo(AccessAssignmentStatus.REVOKED);
        ArgumentCaptor<AuditEvent> eventCaptor =
                ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditEventOutbox).enqueue(eventCaptor.capture());
        assertThat(eventCaptor.getValue().action()).isEqualTo("ACCESS_REVOKED");
    }

    @Test
    void rejectsRevocationWithoutAdministrativeRole() {
        assertThatThrownBy(() -> service.revoke(
                ASSIGNMENT_ID,
                new AuthenticatedActor("target-100", Set.of("ACCESS_REQUESTER")),
                "No longer needed"
        )).isInstanceOf(AccessAssignmentForbiddenException.class);

        verifyNoInteractions(repository, auditEventOutbox);
    }

    @Test
    void expiresDueAssignmentsAndQueuesAuditEvents() {
        AccessAssignment expired = assignment(AccessAssignmentStatus.EXPIRED);
        when(repository.expireDue(NOW, 100)).thenReturn(List.of(expired));

        assertThat(service.expireDueAssignments()).isEqualTo(1);

        ArgumentCaptor<AuditEvent> eventCaptor =
                ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditEventOutbox).enqueue(eventCaptor.capture());
        assertThat(eventCaptor.getValue().action()).isEqualTo("ACCESS_EXPIRED");
        assertThat(eventCaptor.getValue().actorId())
                .isEqualTo("ACCESS_EXPIRATION_JOB");
    }

    @Test
    void givesAuditorAccessToGlobalAssignmentPage() {
        when(repository.findVisible(
                eq("auditor-100"),
                eq(true),
                eq(AccessAssignmentStatus.ACTIVE),
                eq(0),
                eq(20)
        )).thenReturn(PageResult.of(List.of(), 0, 20, 0));

        service.find(
                new AuthenticatedActor("auditor-100", Set.of("AUDITOR")),
                AccessAssignmentStatus.ACTIVE,
                0,
                20
        );

        verify(repository).findVisible(
                "auditor-100",
                true,
                AccessAssignmentStatus.ACTIVE,
                0,
                20
        );
        verify(repository, never()).findById(any());
    }

    private static AccessRequest request() {
        return new AccessRequest(
                REQUEST_ID,
                NOW.minusSeconds(60),
                "correlation-100",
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
                        10,
                        List.of("ENTITLEMENT_ALLOWED"),
                        List.of("catalog:payment-viewer"),
                        List.of()
                )
        );
    }

    private static AccessAssignment assignment(AccessAssignmentStatus status) {
        return new AccessAssignment(
                ASSIGNMENT_ID,
                REQUEST_ID,
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                NOW.minusSeconds(60),
                "POLICY_ENGINE",
                NOW.minusSeconds(60),
                NOW.plusSeconds(3_600),
                status,
                null,
                null,
                null
        );
    }

    private static AccessAssignment revokedAssignment() {
        AccessAssignment active = assignment(AccessAssignmentStatus.ACTIVE);
        return new AccessAssignment(
                active.assignmentId(),
                active.requestId(),
                active.correlationId(),
                active.requesterId(),
                active.targetUserId(),
                active.targetApplication(),
                active.entitlement(),
                active.grantedAt(),
                active.grantedBy(),
                active.validFrom(),
                active.validUntil(),
                AccessAssignmentStatus.REVOKED,
                NOW,
                "admin-100",
                "Employment ended"
        );
    }
}
