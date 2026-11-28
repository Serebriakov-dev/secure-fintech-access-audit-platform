package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.domain.ApprovalDecision;

public record SubmitAccessApprovalCommand(
        String approvalRole,
        ApprovalDecision decision,
        String comment
) {
}
