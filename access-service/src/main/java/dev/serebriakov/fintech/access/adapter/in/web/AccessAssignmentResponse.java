package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;

import java.time.Instant;
import java.util.UUID;

public record AccessAssignmentResponse(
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
    static AccessAssignmentResponse from(AccessAssignment assignment) {
        return new AccessAssignmentResponse(
                assignment.assignmentId(),
                assignment.requestId(),
                assignment.correlationId(),
                assignment.requesterId(),
                assignment.targetUserId(),
                assignment.targetApplication(),
                assignment.entitlement(),
                assignment.grantedAt(),
                assignment.grantedBy(),
                assignment.validFrom(),
                assignment.validUntil(),
                assignment.status(),
                assignment.revokedAt(),
                assignment.revokedBy(),
                assignment.revocationReason()
        );
    }
}
