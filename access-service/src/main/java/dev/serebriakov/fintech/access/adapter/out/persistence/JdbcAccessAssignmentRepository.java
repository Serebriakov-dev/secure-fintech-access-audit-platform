package dev.serebriakov.fintech.access.adapter.out.persistence;

import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.application.port.out.AccessAssignmentRepository;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcAccessAssignmentRepository
        implements AccessAssignmentRepository {

    private static final String COLUMNS = """
            assignment_id,
            request_id,
            correlation_id,
            requester_id,
            target_user_id,
            target_application,
            entitlement,
            granted_at,
            granted_by,
            valid_from,
            valid_until,
            status,
            revoked_at,
            revoked_by,
            revocation_reason
            """;

    private static final String INSERT_SQL = """
            INSERT INTO access_assignments (
                assignment_id,
                request_id,
                correlation_id,
                requester_id,
                target_user_id,
                target_application,
                entitlement,
                granted_at,
                granted_by,
                valid_from,
                valid_until,
                status
            ) VALUES (
                :assignmentId,
                :requestId,
                :correlationId,
                :requesterId,
                :targetUserId,
                :targetApplication,
                :entitlement,
                :grantedAt,
                :grantedBy,
                :validFrom,
                :validUntil,
                :status
            )
            ON CONFLICT (request_id) DO NOTHING
            """;

    private static final String FIND_BY_REQUEST_SQL = """
            SELECT %s
            FROM access_assignments
            WHERE request_id = :requestId
            """.formatted(COLUMNS);

    private static final String FIND_BY_ID_SQL = """
            SELECT %s
            FROM access_assignments
            WHERE assignment_id = :assignmentId
            """.formatted(COLUMNS);

    private static final String LOCK_BY_ID_SQL = FIND_BY_ID_SQL + " FOR UPDATE";

    private static final String VISIBLE_FILTER = """
            (requester_id = :actorId OR target_user_id = :actorId)
            """;

    private static final String PAGE_SQL = """
            SELECT %s
            FROM access_assignments
            WHERE %s
            ORDER BY granted_at DESC, assignment_id DESC
            LIMIT :size OFFSET :offset
            """;

    private static final String COUNT_SQL = """
            SELECT COUNT(*)
            FROM access_assignments
            WHERE %s
            """;

    private static final String REVOKE_SQL = """
            UPDATE access_assignments
            SET status = 'REVOKED',
                revoked_at = :revokedAt,
                revoked_by = :revokedBy,
                revocation_reason = :reason
            WHERE assignment_id = :assignmentId
              AND status = 'ACTIVE'
            RETURNING %s
            """.formatted(COLUMNS);

    private static final String EXPIRE_DUE_SQL = """
            WITH due AS (
                SELECT assignment_id
                FROM access_assignments
                WHERE status = 'ACTIVE'
                  AND valid_until <= :now
                ORDER BY valid_until, assignment_id
                FOR UPDATE SKIP LOCKED
                LIMIT :batchSize
            )
            UPDATE access_assignments assignment
            SET status = 'EXPIRED'
            FROM due
            WHERE assignment.assignment_id = due.assignment_id
            RETURNING %s
            """.formatted(prefixColumns("assignment"));

    private final JdbcClient jdbcClient;

    public JdbcAccessAssignmentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public boolean create(AccessAssignment assignment) {
        return jdbcClient.sql(INSERT_SQL)
                .param("assignmentId", assignment.assignmentId())
                .param("requestId", assignment.requestId())
                .param("correlationId", assignment.correlationId())
                .param("requesterId", assignment.requesterId())
                .param("targetUserId", assignment.targetUserId())
                .param("targetApplication", assignment.targetApplication())
                .param("entitlement", assignment.entitlement())
                .param("grantedAt", toOffsetDateTime(assignment.grantedAt()))
                .param("grantedBy", assignment.grantedBy())
                .param("validFrom", toOffsetDateTime(assignment.validFrom()))
                .param("validUntil", toOffsetDateTime(assignment.validUntil()))
                .param("status", assignment.status().name())
                .update() == 1;
    }

    @Override
    public Optional<AccessAssignment> findByRequestId(UUID requestId) {
        return jdbcClient.sql(FIND_BY_REQUEST_SQL)
                .param("requestId", requestId)
                .query(JdbcAccessAssignmentRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<AccessAssignment> findById(UUID assignmentId) {
        return jdbcClient.sql(FIND_BY_ID_SQL)
                .param("assignmentId", assignmentId)
                .query(JdbcAccessAssignmentRepository::mapRow)
                .optional();
    }

    @Override
    public Optional<AccessAssignment> lockById(UUID assignmentId) {
        return jdbcClient.sql(LOCK_BY_ID_SQL)
                .param("assignmentId", assignmentId)
                .query(JdbcAccessAssignmentRepository::mapRow)
                .optional();
    }

    @Override
    public PageResult<AccessAssignment> findVisible(
            String actorId,
            boolean privileged,
            AccessAssignmentStatus status,
            int page,
            int size
    ) {
        String filter = privileged ? "TRUE" : VISIBLE_FILTER;
        if (status != null) {
            filter += " AND status = :status";
        }

        JdbcClient.StatementSpec query = jdbcClient
                .sql(PAGE_SQL.formatted(COLUMNS, filter))
                .param("size", size)
                .param("offset", Math.multiplyExact((long) page, size));
        JdbcClient.StatementSpec count = jdbcClient
                .sql(COUNT_SQL.formatted(filter));
        if (!privileged) {
            query = query.param("actorId", actorId);
            count = count.param("actorId", actorId);
        }
        if (status != null) {
            query = query.param("status", status.name());
            count = count.param("status", status.name());
        }

        List<AccessAssignment> items = query
                .query(JdbcAccessAssignmentRepository::mapRow)
                .list();
        long totalElements = count.query(Long.class).single();
        return PageResult.of(items, page, size, totalElements);
    }

    @Override
    public Optional<AccessAssignment> revoke(
            UUID assignmentId,
            Instant revokedAt,
            String revokedBy,
            String reason
    ) {
        return jdbcClient.sql(REVOKE_SQL)
                .param("assignmentId", assignmentId)
                .param("revokedAt", toOffsetDateTime(revokedAt))
                .param("revokedBy", revokedBy)
                .param("reason", reason)
                .query(JdbcAccessAssignmentRepository::mapRow)
                .optional();
    }

    @Override
    public List<AccessAssignment> expireDue(Instant now, int batchSize) {
        return jdbcClient.sql(EXPIRE_DUE_SQL)
                .param("now", toOffsetDateTime(now))
                .param("batchSize", batchSize)
                .query(JdbcAccessAssignmentRepository::mapRow)
                .list();
    }

    private static AccessAssignment mapRow(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        return new AccessAssignment(
                resultSet.getObject("assignment_id", UUID.class),
                resultSet.getObject("request_id", UUID.class),
                resultSet.getString("correlation_id"),
                resultSet.getString("requester_id"),
                resultSet.getString("target_user_id"),
                resultSet.getString("target_application"),
                resultSet.getString("entitlement"),
                toInstant(resultSet, "granted_at"),
                resultSet.getString("granted_by"),
                toInstant(resultSet, "valid_from"),
                toInstant(resultSet, "valid_until"),
                AccessAssignmentStatus.valueOf(resultSet.getString("status")),
                toNullableInstant(resultSet, "revoked_at"),
                resultSet.getString("revoked_by"),
                resultSet.getString("revocation_reason")
        );
    }

    private static OffsetDateTime toOffsetDateTime(Instant value) {
        return OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    private static Instant toInstant(ResultSet resultSet, String column)
            throws SQLException {
        return resultSet.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static Instant toNullableInstant(
            ResultSet resultSet,
            String column
    ) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static String prefixColumns(String tableAlias) {
        return COLUMNS.lines()
                .map(String::trim)
                .filter(line -> !line.isBlank())
                .map(line -> line.endsWith(",")
                        ? tableAlias + "." + line
                        : tableAlias + "." + line)
                .reduce((left, right) -> left + "\n" + right)
                .orElseThrow();
    }
}
