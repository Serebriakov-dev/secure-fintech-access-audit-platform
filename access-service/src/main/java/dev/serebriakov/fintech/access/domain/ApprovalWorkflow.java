package dev.serebriakov.fintech.access.domain;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public record ApprovalWorkflow(
        UUID requestId,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        int policyMaximumDurationDays,
        AccessRequestStatus status,
        Set<String> requiredRoles,
        Set<String> approvedRoles,
        Set<String> recordedApproverIds
) {
    public ApprovalWorkflow {
        requiredRoles = Collections.unmodifiableSet(new LinkedHashSet<>(requiredRoles));
        approvedRoles = Collections.unmodifiableSet(new LinkedHashSet<>(approvedRoles));
        recordedApproverIds = Collections.unmodifiableSet(
                new LinkedHashSet<>(recordedApproverIds)
        );
    }
}
