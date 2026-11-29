package dev.serebriakov.fintech.audit.adapter.in.web;

import dev.serebriakov.fintech.audit.application.AuditIntegrityResult;
import dev.serebriakov.fintech.audit.application.AuditIntegrityStatus;

import java.time.Instant;

public record AuditIntegrityResponse(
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
    static AuditIntegrityResponse from(AuditIntegrityResult result) {
        return new AuditIntegrityResponse(
                result.status(),
                result.checkedEvents(),
                result.firstBrokenSequence(),
                result.failureReason(),
                result.expectedValue(),
                result.storedValue(),
                result.chainHeadSequence(),
                result.chainHeadHash(),
                result.verifiedAt()
        );
    }
}
