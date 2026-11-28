package dev.serebriakov.fintech.access.application.port.out;

import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalWorkflow;

import java.util.Optional;
import java.util.UUID;

public interface AccessApprovalStore {

    Optional<ApprovalWorkflow> lockWorkflow(UUID requestId);

    void save(AccessApproval approval);

    void updateRequestStatus(UUID requestId, AccessRequestStatus status);
}
