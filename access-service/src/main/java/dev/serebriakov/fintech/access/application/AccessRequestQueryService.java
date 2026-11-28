package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestQueryRepository;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AccessRequestQueryService {

    private static final String AUDITOR_ROLE = "AUDITOR";
    private static final Set<String> APPROVAL_ROLES = Set.of(
            "MANAGER",
            "APPLICATION_OWNER",
            "SECURITY_OFFICER"
    );

    private final AccessRequestQueryRepository repository;

    public AccessRequestQueryService(AccessRequestQueryRepository repository) {
        this.repository = repository;
    }

    public AccessRequestDetails getDetails(
            UUID requestId,
            AuthenticatedActor actor
    ) {
        AccessRequestDetails details = repository.findDetailsById(requestId)
                .orElseThrow(() -> new AccessRequestNotFoundException(requestId));
        if (!canView(details.request(), actor)) {
            throw new AccessRequestNotFoundException(requestId);
        }
        return details;
    }

    public PageResult<AccessRequestSummary> findOwnRequests(
            AuthenticatedActor actor,
            AccessRequestStatus status,
            int page,
            int size
    ) {
        return repository.findByRequester(
                actor.actorId(),
                status,
                page,
                size
        );
    }

    public PageResult<AccessRequestSummary> findApprovalQueue(
            AuthenticatedActor actor,
            int page,
            int size
    ) {
        Set<String> approvalRoles = new LinkedHashSet<>(actor.roles());
        approvalRoles.retainAll(APPROVAL_ROLES);
        if (approvalRoles.isEmpty()) {
            throw new AccessApprovalForbiddenException(
                    "The authenticated user has no approval role"
            );
        }
        return repository.findApprovalQueue(
                actor.actorId(),
                approvalRoles,
                page,
                size
        );
    }

    public List<AccessApproval> getApprovalHistory(
            UUID requestId,
            AuthenticatedActor actor
    ) {
        return getDetails(requestId, actor).approvals();
    }

    private static boolean canView(
            AccessRequest request,
            AuthenticatedActor actor
    ) {
        if (actor.roles().contains(AUDITOR_ROLE)
                || request.requesterId().equals(actor.actorId())
                || request.targetUserId().equals(actor.actorId())) {
            return true;
        }
        return request.policyDecision().requiredApprovals().stream()
                .anyMatch(actor.roles()::contains);
    }
}
