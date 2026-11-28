package dev.serebriakov.fintech.access.audit;

import dev.serebriakov.fintech.events.audit.AuditEvent;

public record OutboxAuditEvent(
        AuditEvent event,
        int attemptCount
) {
}
