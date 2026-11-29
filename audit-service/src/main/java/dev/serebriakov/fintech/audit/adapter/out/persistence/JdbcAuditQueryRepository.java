package dev.serebriakov.fintech.audit.adapter.out.persistence;

import dev.serebriakov.fintech.audit.application.AuditEventFilter;
import dev.serebriakov.fintech.audit.application.PageResult;
import dev.serebriakov.fintech.audit.application.port.out.AuditChainHead;
import dev.serebriakov.fintech.audit.application.port.out.AuditIntegrityEntry;
import dev.serebriakov.fintech.audit.application.port.out.AuditQueryRepository;
import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.UUID;

@Repository
public class JdbcAuditQueryRepository implements AuditQueryRepository {

    private static final String COLUMNS = """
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
            """;

    private static final String FIND_BY_ID_SQL = """
            SELECT %s
            FROM audit_events
            WHERE event_id = :eventId
            """.formatted(COLUMNS);

    private static final String SEARCH_SQL = """
            SELECT %s
            FROM audit_events
            WHERE %s
            ORDER BY occurred_at DESC, sequence_number DESC
            LIMIT :size OFFSET :offset
            """;

    private static final String COUNT_SQL = """
            SELECT COUNT(*)
            FROM audit_events
            WHERE %s
            """;

    private static final String INTEGRITY_SQL = """
            SELECT
                sequence_number,
                previous_hash,
                event_hash,
                calculate_audit_event_hash(
                    sequence_number,
                    previous_hash,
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
                    outcome
                ) AS calculated_hash
            FROM audit_events
            ORDER BY sequence_number
            """;

    private static final String CHAIN_HEAD_SQL = """
            SELECT last_sequence, last_hash
            FROM audit_chain_state
            WHERE chain_id = 1
            """;

    private final JdbcClient jdbcClient;

    public JdbcAuditQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<StoredAuditEvent> findById(UUID eventId) {
        return jdbcClient.sql(FIND_BY_ID_SQL)
                .param("eventId", eventId)
                .query(JdbcAuditQueryRepository::mapEvent)
                .optional();
    }

    @Override
    public PageResult<StoredAuditEvent> search(
            AuditEventFilter filter,
            int page,
            int size
    ) {
        FilterClause clause = filterClause(filter);
        JdbcClient.StatementSpec query = bind(
                jdbcClient.sql(SEARCH_SQL.formatted(COLUMNS, clause.sql()))
                        .param("size", size)
                        .param("offset", Math.multiplyExact((long) page, size)),
                clause.parameters()
        );
        JdbcClient.StatementSpec count = bind(
                jdbcClient.sql(COUNT_SQL.formatted(clause.sql())),
                clause.parameters()
        );

        List<StoredAuditEvent> items = query
                .query(JdbcAuditQueryRepository::mapEvent)
                .list();
        long total = count.query(Long.class).single();
        return PageResult.of(items, page, size, total);
    }

    @Override
    public List<AuditIntegrityEntry> loadIntegrityEntries() {
        return jdbcClient.sql(INTEGRITY_SQL)
                .query((resultSet, rowNumber) -> new AuditIntegrityEntry(
                        resultSet.getLong("sequence_number"),
                        resultSet.getString("previous_hash"),
                        resultSet.getString("event_hash"),
                        resultSet.getString("calculated_hash")
                ))
                .list();
    }

    @Override
    public AuditChainHead loadChainHead() {
        return jdbcClient.sql(CHAIN_HEAD_SQL)
                .query((resultSet, rowNumber) -> new AuditChainHead(
                        resultSet.getLong("last_sequence"),
                        resultSet.getString("last_hash")
                ))
                .single();
    }

    private static StoredAuditEvent mapEvent(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        return new StoredAuditEvent(
                resultSet.getObject("event_id", UUID.class),
                resultSet.getInt("schema_version"),
                resultSet.getObject("occurred_at", OffsetDateTime.class)
                        .toInstant(),
                resultSet.getObject("received_at", OffsetDateTime.class)
                        .toInstant(),
                resultSet.getString("correlation_id"),
                resultSet.getString("source_service"),
                resultSet.getString("actor_id"),
                resultSet.getString("action"),
                resultSet.getString("resource_type"),
                resultSet.getString("resource_id"),
                resultSet.getString("outcome"),
                resultSet.getLong("sequence_number"),
                resultSet.getString("previous_hash"),
                resultSet.getString("event_hash")
        );
    }

    private static FilterClause filterClause(AuditEventFilter filter) {
        StringJoiner where = new StringJoiner(" AND ");
        Map<String, Object> parameters = new LinkedHashMap<>();

        addEqual(where, parameters, "correlation_id", "correlationId",
                filter.correlationId());
        addEqual(where, parameters, "source_service", "sourceService",
                filter.sourceService());
        addEqual(where, parameters, "actor_id", "actorId", filter.actorId());
        addEqual(where, parameters, "action", "action", filter.action());
        addEqual(where, parameters, "resource_type", "resourceType",
                filter.resourceType());
        addEqual(where, parameters, "resource_id", "resourceId",
                filter.resourceId());
        addEqual(where, parameters, "outcome", "outcome", filter.outcome());

        if (filter.occurredFrom() != null) {
            where.add("occurred_at >= :occurredFrom");
            parameters.put("occurredFrom", toOffsetDateTime(
                    filter.occurredFrom()
            ));
        }
        if (filter.occurredTo() != null) {
            where.add("occurred_at <= :occurredTo");
            parameters.put("occurredTo", toOffsetDateTime(filter.occurredTo()));
        }

        return new FilterClause(
                where.length() == 0 ? "TRUE" : where.toString(),
                parameters
        );
    }

    private static void addEqual(
            StringJoiner where,
            Map<String, Object> parameters,
            String column,
            String parameter,
            String value
    ) {
        if (value != null) {
            where.add(column + " = :" + parameter);
            parameters.put(parameter, value);
        }
    }

    private static JdbcClient.StatementSpec bind(
            JdbcClient.StatementSpec statement,
            Map<String, Object> parameters
    ) {
        JdbcClient.StatementSpec bound = statement;
        for (Map.Entry<String, Object> parameter : parameters.entrySet()) {
            bound = bound.param(parameter.getKey(), parameter.getValue());
        }
        return bound;
    }

    private static OffsetDateTime toOffsetDateTime(Instant value) {
        return OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    private record FilterClause(String sql, Map<String, Object> parameters) {
    }
}
