package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessAssignmentRepository;
import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;
import dev.serebriakov.fintech.access.audit.AuditEventFactory;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.ApprovalWorkflow;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AccessAssignmentService {

    private static final String RESOURCE_TYPE = "ACCESS_ASSIGNMENT";
    private static final String GRANTED_ACTION = "ACCESS_GRANTED";
    private static final String REVOKED_ACTION = "ACCESS_REVOKED";
    private static final String EXPIRED_ACTION = "ACCESS_EXPIRED";
    private static final String SYSTEM_ACTOR = "ACCESS_EXPIRATION_JOB";
    private static final Set<String> READ_ALL_ROLES = Set.of(
            "ACCESS_ADMIN",
            "SECURITY_OFFICER",
            "AUDITOR"
    );
    private static final Set<String> REVOCATION_ROLES = Set.of(
            "ACCESS_ADMIN",
            "SECURITY_OFFICER"
    );

    private final AccessAssignmentRepository repository;
    private final AuditEventFactory auditEventFactory;
    private final AuditEventOutbox auditEventOutbox;
    private final AccessAssignmentExpirationProperties expirationProperties;
    private final Clock clock;

    public AccessAssignmentService(
            AccessAssignmentRepository repository,
            AuditEventFactory auditEventFactory,
            AuditEventOutbox auditEventOutbox,
            AccessAssignmentExpirationProperties expirationProperties,
            Clock clock
    ) {
        this.repository = repository;
        this.auditEventFactory = auditEventFactory;
        this.auditEventOutbox = auditEventOutbox;
        this.expirationProperties = expirationProperties;
        this.clock = clock;
    }

    @Transactional
    public AccessAssignment grant(AccessRequest request, String grantedBy) {
        return grant(
                request.requestId(),
                request.correlationId(),
                request.requesterId(),
                request.targetUserId(),
                request.targetApplication(),
                request.requestedEntitlement(),
                request.requestedDurationDays(),
                request.policyDecision().maximumDurationDays(),
                grantedBy
        );
    }

    @Transactional
    public AccessAssignment grant(ApprovalWorkflow workflow, String grantedBy) {
        return grant(
                workflow.requestId(),
                workflow.correlationId(),
                workflow.requesterId(),
                workflow.targetUserId(),
                workflow.targetApplication(),
                workflow.requestedEntitlement(),
                workflow.requestedDurationDays(),
                workflow.policyMaximumDurationDays(),
                grantedBy
        );
    }

    @Transactional(readOnly = true)
    public AccessAssignment get(
            UUID assignmentId,
            AuthenticatedActor actor
    ) {
        AccessAssignment assignment = repository.findById(assignmentId)
                .orElseThrow(() -> new AccessAssignmentNotFoundException(
                        assignmentId
                ));
        if (!canView(assignment, actor)) {
            throw new AccessAssignmentNotFoundException(assignmentId);
        }
        return assignment;
    }

    @Transactional(readOnly = true)
    public PageResult<AccessAssignment> find(
            AuthenticatedActor actor,
            AccessAssignmentStatus status,
            int page,
            int size
    ) {
        return repository.findVisible(
                actor.actorId(),
                hasAnyRole(actor, READ_ALL_ROLES),
                status,
                page,
                size
        );
    }

    @Transactional
    public AccessAssignment revoke(
            UUID assignmentId,
            AuthenticatedActor actor,
            String reason
    ) {
        if (!hasAnyRole(actor, REVOCATION_ROLES)) {
            throw new AccessAssignmentForbiddenException(
                    "The authenticated user cannot revoke access assignments"
            );
        }

        AccessAssignment current = repository.lockById(assignmentId)
                .orElseThrow(() -> new AccessAssignmentNotFoundException(
                        assignmentId
                ));
        if (current.status() != AccessAssignmentStatus.ACTIVE) {
            throw new AccessAssignmentConflictException(
                    "Access assignment is already %s".formatted(current.status())
            );
        }

        AccessAssignment revoked = repository.revoke(
                assignmentId,
                clock.instant(),
                actor.actorId(),
                reason.trim()
        ).orElseThrow(() -> new AccessAssignmentConflictException(
                "Access assignment could not be revoked"
        ));
        enqueueAudit(revoked, actor.actorId(), REVOKED_ACTION, "REVOKED");
        return revoked;
    }

    @Transactional
    public int expireDueAssignments() {
        List<AccessAssignment> expired = repository.expireDue(
                clock.instant(),
                expirationProperties.batchSize()
        );
        expired.forEach(assignment -> enqueueAudit(
                assignment,
                SYSTEM_ACTOR,
                EXPIRED_ACTION,
                "EXPIRED"
        ));
        return expired.size();
    }

    private AccessAssignment grant(
            UUID requestId,
            String correlationId,
            String requesterId,
            String targetUserId,
            String targetApplication,
            String entitlement,
            int requestedDurationDays,
            int policyMaximumDurationDays,
            String grantedBy
    ) {
        Instant grantedAt = clock.instant();
        int durationDays = effectiveDuration(
                requestedDurationDays,
                policyMaximumDurationDays
        );
        AccessAssignment assignment = new AccessAssignment(
                UUID.randomUUID(),
                requestId,
                correlationId,
                requesterId,
                targetUserId,
                targetApplication,
                entitlement,
                grantedAt,
                grantedBy,
                grantedAt,
                grantedAt.plus(Duration.ofDays(durationDays)),
                AccessAssignmentStatus.ACTIVE,
                null,
                null,
                null
        );

        if (repository.create(assignment)) {
            enqueueAudit(assignment, grantedBy, GRANTED_ACTION, "ACTIVE");
            return assignment;
        }
        return repository.findByRequestId(requestId)
                .orElseThrow(() -> new IllegalStateException(
                        "Idempotent access assignment lookup failed"
                ));
    }

    private void enqueueAudit(
            AccessAssignment assignment,
            String actorId,
            String action,
            String outcome
    ) {
        AuditEvent event = auditEventFactory.create(
                assignment.correlationId(),
                actorId,
                action,
                RESOURCE_TYPE,
                assignment.assignmentId().toString(),
                outcome
        );
        auditEventOutbox.enqueue(event);
    }

    private static int effectiveDuration(int requested, int maximum) {
        if (maximum < 1) {
            throw new IllegalStateException(
                    "Approved policy decision has no valid maximum duration"
            );
        }
        return Math.min(requested, maximum);
    }

    private static boolean canView(
            AccessAssignment assignment,
            AuthenticatedActor actor
    ) {
        return hasAnyRole(actor, READ_ALL_ROLES)
                || assignment.requesterId().equals(actor.actorId())
                || assignment.targetUserId().equals(actor.actorId());
    }

    private static boolean hasAnyRole(
            AuthenticatedActor actor,
            Set<String> roles
    ) {
        return actor.roles().stream().anyMatch(roles::contains);
    }
}
