package dev.serebriakov.fintech.access.domain;

import java.time.Instant;
import java.util.UUID;

public record AccessRequest(
        UUID requestId,
        Instant createdAt,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        AccessRequestStatus status,
        PolicyDecision policyDecision
) {
}
