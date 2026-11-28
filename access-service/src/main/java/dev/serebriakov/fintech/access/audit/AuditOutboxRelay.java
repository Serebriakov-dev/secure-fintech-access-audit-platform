package dev.serebriakov.fintech.access.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@ConditionalOnProperty(
        prefix = "app.audit.outbox",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public final class AuditOutboxRelay {

    private static final int MAX_CLEANUP_BATCHES = 10;
    private static final Logger LOGGER = LoggerFactory.getLogger(
            AuditOutboxRelay.class
    );

    private final AuditOutboxStore outboxStore;
    private final KafkaAuditEventPublisher eventPublisher;
    private final AuditOutboxProperties properties;
    private final Clock clock;
    private final UUID workerId;

    @Autowired
    public AuditOutboxRelay(
            AuditOutboxStore outboxStore,
            KafkaAuditEventPublisher eventPublisher,
            AuditOutboxProperties properties,
            Clock clock
    ) {
        this(
                outboxStore,
                eventPublisher,
                properties,
                clock,
                UUID.randomUUID()
        );
    }

    AuditOutboxRelay(
            AuditOutboxStore outboxStore,
            KafkaAuditEventPublisher eventPublisher,
            AuditOutboxProperties properties,
            Clock clock,
            UUID workerId
    ) {
        this.outboxStore = outboxStore;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
        this.clock = clock;
        this.workerId = workerId;
    }

    @Scheduled(
            fixedDelayString = "${app.audit.outbox.poll-interval:1s}",
            initialDelayString = "${app.audit.outbox.poll-interval:1s}"
    )
    public void relayPendingEvents() {
        Instant claimedAt = clock.instant();
        List<OutboxAuditEvent> events = outboxStore.claimBatch(
                workerId,
                claimedAt,
                claimedAt.minus(properties.lockTimeout()),
                properties.batchSize()
        );

        for (OutboxAuditEvent event : events) {
            publish(event);
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
        }
    }

    @Scheduled(
            fixedDelayString = "${app.audit.outbox.cleanup-interval:1h}",
            initialDelayString = "${app.audit.outbox.cleanup-interval:1h}"
    )
    public void cleanupPublishedEvents() {
        Instant cutoff = clock.instant().minus(properties.retention());
        int totalDeleted = 0;

        for (int batch = 0; batch < MAX_CLEANUP_BATCHES; batch++) {
            int deleted = outboxStore.deletePublishedBefore(
                    cutoff,
                    properties.cleanupBatchSize()
            );
            totalDeleted += deleted;
            if (deleted < properties.cleanupBatchSize()) {
                break;
            }
        }

        if (totalDeleted > 0) {
            LOGGER.info(
                    "Deleted {} published audit outbox events",
                    totalDeleted
            );
        }
    }

    private void publish(OutboxAuditEvent outboxEvent) {
        try {
            eventPublisher.publish(outboxEvent.event())
                    .get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
            boolean updated = outboxStore.markPublished(
                    outboxEvent.event().eventId(),
                    workerId,
                    clock.instant()
            );
            if (!updated) {
                LOGGER.warn(
                        "Audit outbox ownership was lost after publication: eventId={}",
                        outboxEvent.event().eventId()
                );
            }
        } catch (InterruptedException exception) {
            handleFailure(outboxEvent, exception);
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            handleFailure(outboxEvent, rootCause(exception));
        }
    }

    private void handleFailure(OutboxAuditEvent outboxEvent, Throwable failure) {
        UUID eventId = outboxEvent.event().eventId();
        String error = failureSummary(failure);

        if (outboxEvent.attemptCount() >= properties.maxAttempts()) {
            boolean updated = outboxStore.markFailed(eventId, workerId, error);
            if (updated) {
                LOGGER.error(
                        "Audit event exhausted delivery attempts: eventId={}, attempts={}",
                        eventId,
                        outboxEvent.attemptCount(),
                        failure
                );
            }
            return;
        }

        Instant availableAt = clock.instant().plus(
                retryDelay(outboxEvent.attemptCount())
        );
        boolean updated = outboxStore.reschedule(
                eventId,
                workerId,
                availableAt,
                error
        );
        if (updated) {
            LOGGER.warn(
                    "Audit event publication failed and was rescheduled: "
                            + "eventId={}, attempt={}, availableAt={}",
                    eventId,
                    outboxEvent.attemptCount(),
                    availableAt
            );
        }
    }

    private Duration retryDelay(int attemptCount) {
        Duration delay = properties.initialRetryDelay();
        Duration maximum = properties.maxRetryDelay();

        for (int attempt = 1; attempt < attemptCount; attempt++) {
            if (delay.compareTo(maximum.dividedBy(2)) >= 0) {
                return maximum;
            }
            delay = delay.multipliedBy(2);
        }
        return delay.compareTo(maximum) > 0 ? maximum : delay;
    }

    private static Throwable rootCause(Throwable failure) {
        if (failure instanceof ExecutionException && failure.getCause() != null) {
            return failure.getCause();
        }
        return failure;
    }

    private static String failureSummary(Throwable failure) {
        String message = failure.getMessage();
        return failure.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message);
    }
}
