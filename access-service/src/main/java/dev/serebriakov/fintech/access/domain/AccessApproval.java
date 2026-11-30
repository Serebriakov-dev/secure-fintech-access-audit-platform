package dev.serebriakov.fintech.access.domain;

import java.time.Instant;
import java.util.UUID;

public record AccessApproval(
        UUID approvalId,
        UUID requestId,
        Instant decidedAt,
        String approverId,
        String approvalRole,
        ApprovalDecision decision,
        String comment
) {
}
