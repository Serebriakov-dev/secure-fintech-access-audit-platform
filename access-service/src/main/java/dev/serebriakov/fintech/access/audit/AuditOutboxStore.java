package dev.serebriakov.fintech.access.audit;

import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditOutboxStore extends AuditEventOutbox {

    List<OutboxAuditEvent> claimBatch(
            UUID workerId,
            Instant claimedAt,
            Instant staleBefore,
            int batchSize
    );

    boolean markPublished(UUID eventId, UUID workerId, Instant publishedAt);

    boolean reschedule(
            UUID eventId,
            UUID workerId,
            Instant availableAt,
            String error
    );

    boolean markFailed(UUID eventId, UUID workerId, String error);

    int deletePublishedBefore(Instant cutoff, int batchSize);
}
