package dev.serebriakov.fintech.audit.adapter.out.persistence;

import dev.serebriakov.fintech.audit.application.port.out.AuditEventStore;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

@Repository
public class JdbcAuditEventStore implements AuditEventStore {

    private static final String LOCK_CHAIN_SQL = """
            SELECT last_sequence, last_hash
            FROM audit_chain_state
            WHERE chain_id = 1
            FOR UPDATE
            """;

    private static final String EVENT_EXISTS_SQL = """
            SELECT EXISTS (
                SELECT 1 FROM audit_events WHERE event_id = :eventId
            )
            """;

    private static final String INSERT_SQL = """
            INSERT INTO audit_events (
                event_id,
                schema_version,
                occurred_at,
                received_at,
                correlation_id,
                source_service,
                actor_id,
                action,
                resource_type,
                resource_id,
                outcome,
                sequence_number,
                previous_hash,
                event_hash
            )
            VALUES (
                :eventId,
                :schemaVersion,
                :occurredAt,
                CURRENT_TIMESTAMP,
                :correlationId,
                :sourceService,
                :actorId,
                :action,
                :resourceType,
                :resourceId,
                :outcome,
                :sequenceNumber,
                :previousHash,
                calculate_audit_event_hash(
                    :sequenceNumber,
                    :previousHash,
                    :eventId,
                    :schemaVersion,
                    :occurredAt,
                    CURRENT_TIMESTAMP,
                    :correlationId,
                    :sourceService,
                    :actorId,
                    :action,
                    :resourceType,
                    :resourceId,
                    :outcome
                )
            )
            ON CONFLICT (event_id) DO NOTHING
            RETURNING event_hash
            """;

    private static final String UPDATE_CHAIN_SQL = """
            UPDATE audit_chain_state
            SET last_sequence = :lastSequence,
                last_hash = :lastHash
            WHERE chain_id = 1
            """;

    private final JdbcClient jdbcClient;

    public JdbcAuditEventStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public boolean append(AuditEvent event) {
        ChainHead chainHead = jdbcClient.sql(LOCK_CHAIN_SQL)
                .query((resultSet, rowNumber) -> new ChainHead(
                        resultSet.getLong("last_sequence"),
                        resultSet.getString("last_hash")
                ))
                .single();

        boolean exists = jdbcClient.sql(EVENT_EXISTS_SQL)
                .param("eventId", event.eventId())
                .query(Boolean.class)
                .single();
        if (exists) {
            return false;
        }

        long sequenceNumber = Math.addExact(chainHead.lastSequence(), 1);
        OffsetDateTime occurredAt = OffsetDateTime.ofInstant(
                event.occurredAt(),
                ZoneOffset.UTC
        );
        Optional<String> eventHash = jdbcClient.sql(INSERT_SQL)
                .param("eventId", event.eventId())
                .param("schemaVersion", event.schemaVersion())
                .param("occurredAt", occurredAt)
                .param("correlationId", event.correlationId())
                .param("sourceService", event.sourceService())
                .param("actorId", event.actorId())
                .param("action", event.action())
                .param("resourceType", event.resourceType())
                .param("resourceId", event.resourceId())
                .param("outcome", event.outcome())
                .param("sequenceNumber", sequenceNumber)
                .param("previousHash", chainHead.lastHash())
                .query(String.class)
                .optional();

        if (eventHash.isEmpty()) {
            return false;
        }

        int updated = jdbcClient.sql(UPDATE_CHAIN_SQL)
                .param("lastSequence", sequenceNumber)
                .param("lastHash", eventHash.get())
                .update();
        if (updated != 1) {
            throw new IllegalStateException("Audit chain head was not updated");
        }
        return true;
    }

    private record ChainHead(long lastSequence, String lastHash) {
    }
}
