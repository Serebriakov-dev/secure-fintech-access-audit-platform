package dev.serebriakov.fintech.audit.application;

import java.time.Instant;

public record AuditIntegrityResult(
        AuditIntegrityStatus status,
        long checkedEvents,
        Long firstBrokenSequence,
        String failureReason,
        String expectedValue,
        String storedValue,
        long chainHeadSequence,
        String chainHeadHash,
        Instant verifiedAt
) {
}
