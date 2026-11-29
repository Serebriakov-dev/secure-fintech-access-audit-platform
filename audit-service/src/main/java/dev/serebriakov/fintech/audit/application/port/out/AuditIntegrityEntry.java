package dev.serebriakov.fintech.audit.application.port.out;

public record AuditIntegrityEntry(
        long sequenceNumber,
        String previousHash,
        String eventHash,
        String calculatedHash
) {
}
