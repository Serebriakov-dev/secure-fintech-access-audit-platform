package dev.serebriakov.fintech.audit.domain;

import java.time.Instant;
import java.util.UUID;

public record StoredAuditEvent(
        UUID eventId,
        int schemaVersion,
        Instant occurredAt,
        Instant receivedAt,
        String correlationId,
        String sourceService,
        String actorId,
        String action,
        String resourceType,
        String resourceId,
        String outcome,
        long sequenceNumber,
        String previousHash,
        String eventHash
) {
}
