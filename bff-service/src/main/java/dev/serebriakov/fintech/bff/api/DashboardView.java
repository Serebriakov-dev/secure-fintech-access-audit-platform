package dev.serebriakov.fintech.bff.api;

public record DashboardView(
        int pendingRequests,
        int activeAssignments,
        String auditIntegrityStatus,
        int auditEventsChecked
) {
}
