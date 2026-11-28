package dev.serebriakov.fintech.access.domain;

import java.time.Instant;
import java.util.UUID;

public record AccessAssignment(
        UUID assignmentId,
        UUID requestId,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String entitlement,
        Instant grantedAt,
        String grantedBy,
        Instant validFrom,
        Instant validUntil,
        AccessAssignmentStatus status,
        Instant revokedAt,
        String revokedBy,
        String revocationReason
) {
}
