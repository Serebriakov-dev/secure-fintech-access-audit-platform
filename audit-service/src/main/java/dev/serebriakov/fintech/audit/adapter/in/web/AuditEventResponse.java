package dev.serebriakov.fintech.audit.adapter.in.web;

import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;

import java.time.Instant;
import java.util.UUID;

public record AuditEventResponse(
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
    static AuditEventResponse from(StoredAuditEvent event) {
        return new AuditEventResponse(
                event.eventId(),
                event.schemaVersion(),
                event.occurredAt(),
                event.receivedAt(),
                event.correlationId(),
                event.sourceService(),
                event.actorId(),
                event.action(),
                event.resourceType(),
                event.resourceId(),
                event.outcome(),
                event.sequenceNumber(),
                event.previousHash(),
                event.eventHash()
        );
    }
}
