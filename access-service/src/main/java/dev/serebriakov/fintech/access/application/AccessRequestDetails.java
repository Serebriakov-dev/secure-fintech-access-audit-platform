package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequest;

import java.util.List;

public record AccessRequestDetails(
        AccessRequest request,
        List<AccessApproval> approvals
) {
    public AccessRequestDetails {
        approvals = List.copyOf(approvals);
    }
}
