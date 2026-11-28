package dev.serebriakov.fintech.access.application.port.out;

import dev.serebriakov.fintech.events.audit.AuditEvent;

public interface AuditEventOutbox {

    void enqueue(AuditEvent event);
}
