package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestSummary(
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
}
