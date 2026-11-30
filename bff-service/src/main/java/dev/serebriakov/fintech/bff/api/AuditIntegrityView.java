package dev.serebriakov.fintech.bff.api;

public record AuditIntegrityView(
        String status,
        int checkedEvents,
        String firstBrokenSequence,
        String failureReason,
        String chainHeadSequence,
        String chainHeadHash,
        String verifiedAt
) {
}
