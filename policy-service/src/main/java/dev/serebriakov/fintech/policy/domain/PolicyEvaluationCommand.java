package dev.serebriakov.fintech.policy.domain;

import java.util.Set;

public record PolicyEvaluationCommand(
        String requestId,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        Set<String> currentEntitlements
) {

    public PolicyEvaluationCommand {
        currentEntitlements = currentEntitlements == null
                ? Set.of()
                : Set.copyOf(currentEntitlements);
    }
}
