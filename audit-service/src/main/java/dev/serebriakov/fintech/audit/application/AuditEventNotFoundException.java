package dev.serebriakov.fintech.audit.application;

import java.util.UUID;

public final class AuditEventNotFoundException extends RuntimeException {

    public AuditEventNotFoundException(UUID eventId) {
        super("Audit event %s was not found".formatted(eventId));
    }
}
