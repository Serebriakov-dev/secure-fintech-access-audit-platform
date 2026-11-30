package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public record AccessApprovalResult(
        AccessApproval approval,
        AccessRequestStatus requestStatus,
        Set<String> remainingApprovalRoles
) {
    public AccessApprovalResult {
        remainingApprovalRoles = Collections.unmodifiableSet(
                new LinkedHashSet<>(remainingApprovalRoles)
        );
    }
}
