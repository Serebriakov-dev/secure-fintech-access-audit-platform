package dev.serebriakov.fintech.bff.api;

import java.util.UUID;

public record AccessAssignmentView(
        UUID assignmentId,
        UUID requestId,
        String targetUserId,
        String targetApplication,
        String entitlement,
        String validFrom,
        String validUntil,
        String status,
        String revokedAt,
        String revocationReason
) {
}
