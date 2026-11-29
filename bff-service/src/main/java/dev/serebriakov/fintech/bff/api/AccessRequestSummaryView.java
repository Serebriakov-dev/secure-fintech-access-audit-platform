package dev.serebriakov.fintech.bff.api;

import java.util.UUID;

public record AccessRequestSummaryView(
        UUID requestId,
        String createdAt,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        String status,
        String policyDecision,
        String policyRiskLevel
) {
}
