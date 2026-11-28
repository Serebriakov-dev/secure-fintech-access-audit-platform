package dev.serebriakov.fintech.access.application.port.out;

import dev.serebriakov.fintech.access.application.AccessRequestDetails;
import dev.serebriakov.fintech.access.application.AccessRequestSummary;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AccessRequestQueryRepository {

    Optional<AccessRequestDetails> findDetailsById(UUID requestId);

    PageResult<AccessRequestSummary> findByRequester(
            String requesterId,
            AccessRequestStatus status,
            int page,
            int size
    );

    PageResult<AccessRequestSummary> findApprovalQueue(
            String approverId,
            Set<String> approvalRoles,
            int page,
            int size
    );
}
