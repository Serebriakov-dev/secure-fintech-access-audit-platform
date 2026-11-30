package dev.serebriakov.fintech.access.application.port.out;

import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccessAssignmentRepository {

    boolean create(AccessAssignment assignment);

    Optional<AccessAssignment> findByRequestId(UUID requestId);

    Optional<AccessAssignment> findById(UUID assignmentId);

    Optional<AccessAssignment> lockById(UUID assignmentId);

    PageResult<AccessAssignment> findVisible(
            String actorId,
            boolean privileged,
            AccessAssignmentStatus status,
            int page,
            int size
    );

    Optional<AccessAssignment> revoke(
            UUID assignmentId,
            Instant revokedAt,
            String revokedBy,
            String reason
    );

    List<AccessAssignment> expireDue(Instant now, int batchSize);
}
