package dev.serebriakov.fintech.bff.api;

import java.util.UUID;

public record AuditEventView(
        UUID eventId,
        String occurredAt,
        String receivedAt,
        String correlationId,
        String sourceService,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        String outcome,
        String sequenceNumber,
        String previousHash,
        String eventHash
) {
}
