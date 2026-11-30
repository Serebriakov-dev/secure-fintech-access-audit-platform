package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessApprovalResult;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AccessApprovalResponse(
        UUID approvalId,
        UUID requestId,
        Instant decidedAt,
        String approverId,
        String approvalRole,
        ApprovalDecision decision,
        String comment,
        AccessRequestStatus requestStatus,
        List<String> remainingApprovalRoles
) {
    static AccessApprovalResponse from(AccessApprovalResult result) {
        return new AccessApprovalResponse(
                result.approval().approvalId(),
                result.approval().requestId(),
                result.approval().decidedAt(),
                result.approval().approverId(),
                result.approval().approvalRole(),
                result.approval().decision(),
                result.approval().comment(),
                result.requestStatus(),
                List.copyOf(result.remainingApprovalRoles())
        );
    }
}
