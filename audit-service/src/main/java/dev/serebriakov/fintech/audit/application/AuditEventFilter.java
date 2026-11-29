package dev.serebriakov.fintech.audit.application;

import java.time.Instant;

public record AuditEventFilter(
        String correlationId,
        String sourceService,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        String outcome,
        Instant occurredFrom,
        Instant occurredTo
) {
    public AuditEventFilter {
        if (occurredFrom != null
                && occurredTo != null
                && occurredFrom.isAfter(occurredTo)) {
            throw new IllegalArgumentException(
                    "occurredFrom must not be after occurredTo"
            );
        }
    }
}
