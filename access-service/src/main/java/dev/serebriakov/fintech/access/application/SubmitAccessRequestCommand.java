package dev.serebriakov.fintech.access.application;

public record SubmitAccessRequestCommand(
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays
) {
}
