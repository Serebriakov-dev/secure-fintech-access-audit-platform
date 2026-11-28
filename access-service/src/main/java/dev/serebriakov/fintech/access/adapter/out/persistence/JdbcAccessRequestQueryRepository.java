package dev.serebriakov.fintech.access.adapter.out.persistence;

import dev.serebriakov.fintech.access.application.AccessRequestDetails;
import dev.serebriakov.fintech.access.application.AccessRequestSummary;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.application.port.out.AccessRequestQueryRepository;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class JdbcAccessRequestQueryRepository
        implements AccessRequestQueryRepository {

    private static final String REQUEST_COLUMNS = """
            request_id,
            created_at,
            correlation_id,
            requester_id,
            target_user_id,
            target_application,
            requested_entitlement,
            requested_duration_days,
            status,
            policy_decision,
            policy_risk_level,
            policy_version,
            policy_maximum_duration_days
            """;

    private static final String FIND_DETAILS_SQL = """
            SELECT %s
            FROM access_requests
            WHERE request_id = :requestId
            """.formatted(REQUEST_COLUMNS);

    private static final String FIND_BY_REQUESTER_SQL = """
            SELECT %s
            FROM access_requests
            WHERE requester_id = :requesterId
            ORDER BY created_at DESC, request_id DESC
            LIMIT :size OFFSET :offset
            """.formatted(REQUEST_COLUMNS);

    private static final String FIND_BY_REQUESTER_AND_STATUS_SQL = """
            SELECT %s
            FROM access_requests
            WHERE requester_id = :requesterId
              AND status = :status
            ORDER BY created_at DESC, request_id DESC
            LIMIT :size OFFSET :offset
            """.formatted(REQUEST_COLUMNS);

    private static final String COUNT_BY_REQUESTER_SQL = """
            SELECT COUNT(*)
            FROM access_requests
            WHERE requester_id = :requesterId
            """;

    private static final String COUNT_BY_REQUESTER_AND_STATUS_SQL = """
            SELECT COUNT(*)
            FROM access_requests
            WHERE requester_id = :requesterId
              AND status = :status
            """;

    private static final String APPROVAL_QUEUE_FILTER = """
            ar.status = 'PENDING'
            AND ar.requester_id <> :approverId
            AND NOT EXISTS (
                SELECT 1
                FROM access_request_approvals actor_decision
                WHERE actor_decision.request_id = ar.request_id
                  AND actor_decision.approver_id = :approverId
            )
            AND EXISTS (
                SELECT 1
                FROM access_request_policy_required_approvals required_approval
                WHERE required_approval.request_id = ar.request_id
                  AND required_approval.approval_role IN (:approvalRoles)
                  AND NOT EXISTS (
                      SELECT 1
                      FROM access_request_approvals completed
                      WHERE completed.request_id = ar.request_id
                        AND completed.approval_role = required_approval.approval_role
                  )
            )
            """;

    private static final String FIND_APPROVAL_QUEUE_SQL = """
            SELECT %s
            FROM access_requests ar
            WHERE %s
            ORDER BY ar.created_at, ar.request_id
            LIMIT :size OFFSET :offset
            """.formatted(prefixColumns("ar"), APPROVAL_QUEUE_FILTER);

    private static final String COUNT_APPROVAL_QUEUE_SQL = """
            SELECT COUNT(*)
            FROM access_requests ar
            WHERE %s
            """.formatted(APPROVAL_QUEUE_FILTER);

    private static final String REASON_CODES_SQL = """
            SELECT reason_code
            FROM access_request_policy_reason_codes
            WHERE request_id = :requestId
            ORDER BY sequence_number
            """;

    private static final String MATCHED_RULES_SQL = """
            SELECT rule_id
            FROM access_request_policy_matched_rules
            WHERE request_id = :requestId
            ORDER BY sequence_number
            """;

    private static final String REQUIRED_APPROVALS_SQL = """
            SELECT approval_role
            FROM access_request_policy_required_approvals
            WHERE request_id = :requestId
            ORDER BY sequence_number
            """;

    private static final String APPROVAL_HISTORY_SQL = """
            SELECT
                approval_id,
                request_id,
                decided_at,
                approver_id,
                approval_role,
                decision,
                comment
            FROM access_request_approvals
            WHERE request_id = :requestId
            ORDER BY decided_at, approval_id
            """;

    private final JdbcClient jdbcClient;

    public JdbcAccessRequestQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<AccessRequestDetails> findDetailsById(UUID requestId) {
        return jdbcClient.sql(FIND_DETAILS_SQL)
                .param("requestId", requestId)
                .query(JdbcAccessRequestQueryRepository::mapRequestRow)
                .optional()
                .map(row -> new AccessRequestDetails(
                        toAccessRequest(row),
                        findApprovals(requestId)
                ));
    }

    @Override
    public PageResult<AccessRequestSummary> findByRequester(
            String requesterId,
            AccessRequestStatus status,
            int page,
            int size
    ) {
        String querySql = status == null
                ? FIND_BY_REQUESTER_SQL
                : FIND_BY_REQUESTER_AND_STATUS_SQL;
        String countSql = status == null
                ? COUNT_BY_REQUESTER_SQL
                : COUNT_BY_REQUESTER_AND_STATUS_SQL;

        JdbcClient.StatementSpec query = jdbcClient.sql(querySql)
                .param("requesterId", requesterId)
                .param("size", size)
                .param("offset", offset(page, size));
        JdbcClient.StatementSpec count = jdbcClient.sql(countSql)
                .param("requesterId", requesterId);
        if (status != null) {
            query = query.param("status", status.name());
            count = count.param("status", status.name());
        }

        List<AccessRequestSummary> items = query
                .query(JdbcAccessRequestQueryRepository::mapSummary)
                .list();
        long total = count.query(Long.class).single();
        return PageResult.of(items, page, size, total);
    }

    @Override
    public PageResult<AccessRequestSummary> findApprovalQueue(
            String approverId,
            Set<String> approvalRoles,
            int page,
            int size
    ) {
        List<AccessRequestSummary> items = jdbcClient.sql(FIND_APPROVAL_QUEUE_SQL)
                .param("approverId", approverId)
                .param("approvalRoles", approvalRoles)
                .param("size", size)
                .param("offset", offset(page, size))
                .query(JdbcAccessRequestQueryRepository::mapSummary)
                .list();
        long total = jdbcClient.sql(COUNT_APPROVAL_QUEUE_SQL)
                .param("approverId", approverId)
                .param("approvalRoles", approvalRoles)
                .query(Long.class)
                .single();
        return PageResult.of(items, page, size, total);
    }

    private AccessRequest toAccessRequest(RequestRow row) {
        UUID requestId = row.requestId();
        PolicyDecision policyDecision = new PolicyDecision(
                row.policyDecision(),
                row.policyRiskLevel(),
                row.policyVersion(),
                row.policyMaximumDurationDays(),
                findStrings(REASON_CODES_SQL, requestId),
                findStrings(MATCHED_RULES_SQL, requestId),
                findStrings(REQUIRED_APPROVALS_SQL, requestId)
        );
        return new AccessRequest(
                requestId,
                row.createdAt(),
                row.correlationId(),
                row.requesterId(),
                row.targetUserId(),
                row.targetApplication(),
                row.requestedEntitlement(),
                row.requestedDurationDays(),
                row.status(),
                policyDecision
        );
    }

    private List<String> findStrings(String sql, UUID requestId) {
        return jdbcClient.sql(sql)
                .param("requestId", requestId)
                .query(String.class)
                .list();
    }

    private List<AccessApproval> findApprovals(UUID requestId) {
        return jdbcClient.sql(APPROVAL_HISTORY_SQL)
                .param("requestId", requestId)
                .query((resultSet, rowNumber) -> new AccessApproval(
                        resultSet.getObject("approval_id", UUID.class),
                        resultSet.getObject("request_id", UUID.class),
                        resultSet.getObject(
                                "decided_at",
                                OffsetDateTime.class
                        ).toInstant(),
                        resultSet.getString("approver_id"),
                        resultSet.getString("approval_role"),
                        ApprovalDecision.valueOf(resultSet.getString("decision")),
                        resultSet.getString("comment")
                ))
                .list();
    }

    private static AccessRequestSummary mapSummary(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        RequestRow row = mapRequestRow(resultSet, rowNumber);
        return new AccessRequestSummary(
                row.requestId(),
                row.createdAt(),
                row.correlationId(),
                row.requesterId(),
                row.targetUserId(),
                row.targetApplication(),
                row.requestedEntitlement(),
                row.requestedDurationDays(),
                row.status(),
                row.policyDecision(),
                row.policyRiskLevel()
        );
    }

    private static RequestRow mapRequestRow(
            ResultSet resultSet,
            int rowNumber
    ) throws SQLException {
        return new RequestRow(
                resultSet.getObject("request_id", UUID.class),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getString("correlation_id"),
                resultSet.getString("requester_id"),
                resultSet.getString("target_user_id"),
                resultSet.getString("target_application"),
                resultSet.getString("requested_entitlement"),
                resultSet.getInt("requested_duration_days"),
                AccessRequestStatus.valueOf(resultSet.getString("status")),
                PolicyDecisionType.valueOf(resultSet.getString("policy_decision")),
                PolicyRiskLevel.valueOf(resultSet.getString("policy_risk_level")),
                resultSet.getString("policy_version"),
                resultSet.getInt("policy_maximum_duration_days")
        );
    }

    private static long offset(int page, int size) {
        return Math.multiplyExact((long) page, size);
    }

    private static String prefixColumns(String tableAlias) {
        return REQUEST_COLUMNS.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .map(line -> tableAlias + "." + line)
                .reduce((left, right) -> left + System.lineSeparator() + right)
                .orElseThrow();
    }

    private record RequestRow(
            UUID requestId,
            java.time.Instant createdAt,
            String correlationId,
            String requesterId,
            String targetUserId,
            String targetApplication,
            String requestedEntitlement,
            int requestedDurationDays,
            AccessRequestStatus status,
            PolicyDecisionType policyDecision,
            PolicyRiskLevel policyRiskLevel,
            String policyVersion,
            int policyMaximumDurationDays
    ) {
    }
}
