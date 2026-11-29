package dev.serebriakov.fintech.bff.api;

public record AuditEventFilterInput(
        String correlationId,
        String sourceService,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        String outcome,
        String occurredFrom,
        String occurredTo
) {
}
