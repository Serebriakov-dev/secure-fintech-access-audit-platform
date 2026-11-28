package dev.serebriakov.fintech.access.application.port.out;

import java.util.Set;

public record PolicyEvaluation(
        String requestId,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        Set<String> currentEntitlements
) {
    public PolicyEvaluation {
        currentEntitlements = Set.copyOf(currentEntitlements);
    }
}
