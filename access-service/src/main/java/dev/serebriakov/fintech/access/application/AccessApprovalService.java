package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessApprovalStore;
import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;
import dev.serebriakov.fintech.access.audit.AuditEventFactory;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import dev.serebriakov.fintech.access.domain.ApprovalWorkflow;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class AccessApprovalService {

    private static final String AUDIT_ACTION = "ACCESS_REQUEST_APPROVAL_RECORDED";
    private static final String AUDIT_RESOURCE_TYPE = "ACCESS_REQUEST";

    private final AccessApprovalStore approvalStore;
    private final AuditEventFactory auditEventFactory;
    private final AuditEventOutbox auditEventOutbox;
    private final AccessAssignmentService assignmentService;

    public AccessApprovalService(
            AccessApprovalStore approvalStore,
            AuditEventFactory auditEventFactory,
            AuditEventOutbox auditEventOutbox,
            AccessAssignmentService assignmentService
    ) {
        this.approvalStore = approvalStore;
        this.auditEventFactory = auditEventFactory;
        this.auditEventOutbox = auditEventOutbox;
        this.assignmentService = assignmentService;
    }

    @Transactional
    public AccessApprovalResult decide(
            UUID requestId,
            String approverId,
            Set<String> approverRoles,
            SubmitAccessApprovalCommand command
    ) {
        ApprovalWorkflow workflow = approvalStore.lockWorkflow(requestId)
                .orElseThrow(() -> new AccessRequestNotFoundException(requestId));

        requirePending(workflow);
        requireIndependentApprover(workflow, approverId);
        requireRole(workflow, approverRoles, command.approvalRole());

        AccessApproval approval = new AccessApproval(
                UUID.randomUUID(),
                requestId,
                Instant.now(),
                approverId,
                command.approvalRole(),
                command.decision(),
                normalizeComment(command.comment())
        );

        AccessRequestStatus newStatus;
        Set<String> remainingRoles = new LinkedHashSet<>(workflow.requiredRoles());

        if (command.decision() == ApprovalDecision.REJECT) {
            newStatus = AccessRequestStatus.DENIED;
            remainingRoles.clear();
        } else {
            Set<String> completedRoles = new LinkedHashSet<>(workflow.approvedRoles());
            completedRoles.add(command.approvalRole());
            remainingRoles.removeAll(completedRoles);
            newStatus = remainingRoles.isEmpty()
                    ? AccessRequestStatus.APPROVED
                    : AccessRequestStatus.PENDING;
        }

        approvalStore.save(approval);
        if (newStatus != workflow.status()) {
            approvalStore.updateRequestStatus(requestId, newStatus);
        }

        AuditEvent auditEvent = auditEventFactory.create(
                workflow.correlationId(),
                approverId,
                AUDIT_ACTION,
                AUDIT_RESOURCE_TYPE,
                requestId.toString(),
                command.decision().name()
        );
        auditEventOutbox.enqueue(auditEvent);

        if (newStatus == AccessRequestStatus.APPROVED) {
            assignmentService.grant(workflow, approverId);
        }

        return new AccessApprovalResult(approval, newStatus, remainingRoles);
    }

    private static void requirePending(ApprovalWorkflow workflow) {
        if (workflow.status() != AccessRequestStatus.PENDING) {
            throw new AccessApprovalConflictException(
                    "Access request is already %s".formatted(workflow.status())
            );
        }
    }

    private static void requireRole(
            ApprovalWorkflow workflow,
            Set<String> approverRoles,
            String approvalRole
    ) {
        if (!workflow.requiredRoles().contains(approvalRole)) {
            throw new AccessApprovalConflictException(
                    "Role %s is not required for this request".formatted(approvalRole)
            );
        }
        if (!approverRoles.contains(approvalRole)) {
            throw new AccessApprovalForbiddenException(
                    "The authenticated user does not have role %s".formatted(approvalRole)
            );
        }
        if (workflow.approvedRoles().contains(approvalRole)) {
            throw new AccessApprovalConflictException(
                    "Role %s has already approved this request".formatted(approvalRole)
            );
        }
    }

    private static void requireIndependentApprover(
            ApprovalWorkflow workflow,
            String approverId
    ) {
        if (workflow.requesterId().equals(approverId)) {
            throw new AccessApprovalForbiddenException(
                    "A requester cannot approve their own access request"
            );
        }
        if (workflow.recordedApproverIds().contains(approverId)) {
            throw new AccessApprovalConflictException(
                    "The same approver cannot complete multiple approval stages"
            );
        }
    }

    private static String normalizeComment(String comment) {
        return comment == null || comment.isBlank() ? null : comment.trim();
    }
}
