package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessRequestSummary;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestSummaryResponse(
        UUID requestId,
        Instant createdAt,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        AccessRequestStatus status,
        PolicyDecisionType policyDecision,
        PolicyRiskLevel policyRiskLevel
) {
    static AccessRequestSummaryResponse from(AccessRequestSummary summary) {
        return new AccessRequestSummaryResponse(
                summary.requestId(),
                summary.createdAt(),
                summary.correlationId(),
                summary.requesterId(),
                summary.targetUserId(),
                summary.targetApplication(),
                summary.requestedEntitlement(),
                summary.requestedDurationDays(),
                summary.status(),
                summary.policyDecision(),
                summary.policyRiskLevel()
        );
    }
}
