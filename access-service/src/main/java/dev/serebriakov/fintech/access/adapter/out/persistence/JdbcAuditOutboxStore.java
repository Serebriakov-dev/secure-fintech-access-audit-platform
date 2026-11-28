package dev.serebriakov.fintech.access.adapter.out.persistence;

import dev.serebriakov.fintech.access.audit.AuditOutboxStore;
import dev.serebriakov.fintech.access.audit.OutboxAuditEvent;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Repository
public class JdbcAuditOutboxStore implements AuditOutboxStore {

    private static final int MAX_ERROR_LENGTH = 1000;

    private static final String INSERT_SQL = """
            INSERT INTO audit_event_outbox (
                event_id,
                schema_version,
                occurred_at,
                correlation_id,
                source_service,
                actor_id,
                action,
                resource_type,
                resource_id,
                outcome
            ) VALUES (
                :eventId,
                :schemaVersion,
                :occurredAt,
                :correlationId,
                :sourceService,
                :actorId,
                :action,
                :resourceType,
                :resourceId,
                :outcome
            )
            """;

    private static final String CLAIM_SQL = """
            WITH candidates AS (
                SELECT event_id
                FROM audit_event_outbox
                WHERE (status = 'PENDING' AND available_at <= :claimedAt)
                   OR (status = 'PROCESSING' AND locked_at <= :staleBefore)
                ORDER BY created_at, event_id
                FOR UPDATE SKIP LOCKED
                LIMIT :batchSize
            )
            UPDATE audit_event_outbox AS outbox
            SET status = 'PROCESSING',
                locked_at = :claimedAt,
                locked_by = :workerId,
                attempt_count = outbox.attempt_count + 1,
                last_error = NULL
            FROM candidates
            WHERE outbox.event_id = candidates.event_id
            RETURNING
                outbox.event_id,
                outbox.schema_version,
                outbox.occurred_at,
                outbox.correlation_id,
                outbox.source_service,
                outbox.actor_id,
                outbox.action,
                outbox.resource_type,
                outbox.resource_id,
                outbox.outcome,
                outbox.attempt_count
            """;

    private static final String MARK_PUBLISHED_SQL = """
            UPDATE audit_event_outbox
            SET status = 'PUBLISHED',
                published_at = :publishedAt,
                locked_at = NULL,
                locked_by = NULL,
                last_error = NULL
            WHERE event_id = :eventId
              AND status = 'PROCESSING'
              AND locked_by = :workerId
            """;

    private static final String RESCHEDULE_SQL = """
            UPDATE audit_event_outbox
            SET status = 'PENDING',
                available_at = :availableAt,
                locked_at = NULL,
                locked_by = NULL,
                last_error = :error
            WHERE event_id = :eventId
              AND status = 'PROCESSING'
              AND locked_by = :workerId
            """;

    private static final String MARK_FAILED_SQL = """
            UPDATE audit_event_outbox
            SET status = 'FAILED',
                locked_at = NULL,
                locked_by = NULL,
                last_error = :error
            WHERE event_id = :eventId
              AND status = 'PROCESSING'
              AND locked_by = :workerId
            """;

    private static final String DELETE_PUBLISHED_SQL = """
            WITH candidates AS (
                SELECT event_id
                FROM audit_event_outbox
                WHERE status = 'PUBLISHED'
                  AND published_at < :cutoff
                ORDER BY published_at, event_id
                LIMIT :batchSize
            )
            DELETE FROM audit_event_outbox AS outbox
            USING candidates
            WHERE outbox.event_id = candidates.event_id
            """;

    private final JdbcClient jdbcClient;

    public JdbcAuditOutboxStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(AuditEvent event) {
        int updatedRows = jdbcClient.sql(INSERT_SQL)
                .param("eventId", event.eventId())
                .param("schemaVersion", event.schemaVersion())
                .param("occurredAt", toOffsetDateTime(event.occurredAt()))
                .param("correlationId", event.correlationId())
                .param("sourceService", event.sourceService())
                .param("actorId", event.actorId())
                .param("action", event.action())
                .param("resourceType", event.resourceType())
                .param("resourceId", event.resourceId())
                .param("outcome", event.outcome())
                .update();

        if (updatedRows != 1) {
            throw new IllegalStateException("Audit event was not added to the outbox");
        }
    }

    @Override
    @Transactional
    public List<OutboxAuditEvent> claimBatch(
            UUID workerId,
            Instant claimedAt,
            Instant staleBefore,
            int batchSize
    ) {
        return jdbcClient.sql(CLAIM_SQL)
                .param("workerId", workerId)
                .param("claimedAt", toOffsetDateTime(claimedAt))
                .param("staleBefore", toOffsetDateTime(staleBefore))
                .param("batchSize", batchSize)
                .query(JdbcAuditOutboxStore::mapOutboxEvent)
                .list();
    }

    @Override
    public boolean markPublished(
            UUID eventId,
            UUID workerId,
            Instant publishedAt
    ) {
        return jdbcClient.sql(MARK_PUBLISHED_SQL)
                .param("eventId", eventId)
                .param("workerId", workerId)
                .param("publishedAt", toOffsetDateTime(publishedAt))
                .update() == 1;
    }

    @Override
    public boolean reschedule(
            UUID eventId,
            UUID workerId,
            Instant availableAt,
            String error
    ) {
        return jdbcClient.sql(RESCHEDULE_SQL)
                .param("eventId", eventId)
                .param("workerId", workerId)
                .param("availableAt", toOffsetDateTime(availableAt))
                .param("error", truncate(error))
                .update() == 1;
    }

    @Override
    public boolean markFailed(UUID eventId, UUID workerId, String error) {
        return jdbcClient.sql(MARK_FAILED_SQL)
                .param("eventId", eventId)
                .param("workerId", workerId)
                .param("error", truncate(error))
                .update() == 1;
    }

    @Override
    public int deletePublishedBefore(Instant cutoff, int batchSize) {
        return jdbcClient.sql(DELETE_PUBLISHED_SQL)
                .param("cutoff", toOffsetDateTime(cutoff))
                .param("batchSize", batchSize)
                .update();
    }

    private static OutboxAuditEvent mapOutboxEvent(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        AuditEvent event = new AuditEvent(
                resultSet.getObject("event_id", UUID.class),
                resultSet.getInt("schema_version"),
                resultSet.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                resultSet.getString("correlation_id"),
                resultSet.getString("source_service"),
                resultSet.getString("actor_id"),
                resultSet.getString("action"),
                resultSet.getString("resource_type"),
                resultSet.getString("resource_id"),
                resultSet.getString("outcome")
        );
        return new OutboxAuditEvent(event, resultSet.getInt("attempt_count"));
    }

    private static OffsetDateTime toOffsetDateTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static String truncate(String error) {
        String normalized = error == null || error.isBlank()
                ? "Unknown publication failure"
                : error;
        return normalized.length() <= MAX_ERROR_LENGTH
                ? normalized
                : normalized.substring(0, MAX_ERROR_LENGTH);
    }
}
