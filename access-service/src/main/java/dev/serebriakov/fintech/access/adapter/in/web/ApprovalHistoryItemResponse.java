package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;

import java.time.Instant;
import java.util.UUID;

public record ApprovalHistoryItemResponse(
        UUID approvalId,
        UUID requestId,
        Instant decidedAt,
        String approverId,
        String approvalRole,
        ApprovalDecision decision,
        String comment
) {
    static ApprovalHistoryItemResponse from(AccessApproval approval) {
        return new ApprovalHistoryItemResponse(
                approval.approvalId(),
                approval.requestId(),
                approval.decidedAt(),
                approval.approverId(),
                approval.approvalRole(),
                approval.decision(),
                approval.comment()
        );
    }
}
