package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;
import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.application.port.out.PolicyDecisionClient;
import dev.serebriakov.fintech.access.application.port.out.PolicyEvaluation;
import dev.serebriakov.fintech.access.audit.AuditEventFactory;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
public class AccessRequestService {

    private static final String AUDIT_ACTION = "ACCESS_REQUEST_CREATED";
    private static final String AUDIT_RESOURCE_TYPE = "ACCESS_REQUEST";
    private final AccessRequestStore accessRequestStore;
    private final PolicyDecisionClient policyDecisionClient;
    private final AuditEventFactory auditEventFactory;
    private final AuditEventOutbox auditEventOutbox;
    private final AccessAssignmentService assignmentService;

    public AccessRequestService(
            AccessRequestStore accessRequestStore,
            PolicyDecisionClient policyDecisionClient,
            AuditEventFactory auditEventFactory,
            AuditEventOutbox auditEventOutbox,
            AccessAssignmentService assignmentService
    ) {
        this.accessRequestStore = accessRequestStore;
        this.policyDecisionClient = policyDecisionClient;
        this.auditEventFactory = auditEventFactory;
        this.auditEventOutbox = auditEventOutbox;
        this.assignmentService = assignmentService;
    }

    @Transactional
    public AccessRequest submit(SubmitAccessRequestCommand command) {
        UUID requestId = UUID.randomUUID();
        PolicyDecision policyDecision = policyDecisionClient.evaluate(
                new PolicyEvaluation(
                        requestId.toString(),
                        command.correlationId(),
                        command.requesterId(),
                        command.targetUserId(),
                        command.targetApplication(),
                        command.requestedEntitlement(),
                        command.requestedDurationDays(),
                        Set.of()
                )
        );

        AccessRequest request = new AccessRequest(
                requestId,
                Instant.now(),
                command.correlationId(),
                command.requesterId(),
                command.targetUserId(),
                command.targetApplication(),
                command.requestedEntitlement(),
                command.requestedDurationDays(),
                toStatus(policyDecision.decision()),
                policyDecision
        );

        accessRequestStore.save(request);

        AuditEvent auditEvent = auditEventFactory.create(
                request.correlationId(),
                request.requesterId(),
                AUDIT_ACTION,
                AUDIT_RESOURCE_TYPE,
                request.requestId().toString(),
                policyDecision.decision().name()
        );
        auditEventOutbox.enqueue(auditEvent);

        if (request.status() == AccessRequestStatus.APPROVED) {
            assignmentService.grant(request, "POLICY_ENGINE");
        }

        return request;
    }

    private static AccessRequestStatus toStatus(PolicyDecisionType decision) {
        return switch (decision) {
            case ALLOW -> AccessRequestStatus.APPROVED;
            case DENY -> AccessRequestStatus.DENIED;
            case REQUIRES_APPROVAL -> AccessRequestStatus.PENDING;
        };
    }
}
