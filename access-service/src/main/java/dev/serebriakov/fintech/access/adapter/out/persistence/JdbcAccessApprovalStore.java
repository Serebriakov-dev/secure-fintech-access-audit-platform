package dev.serebriakov.fintech.access.adapter.out.persistence;

import dev.serebriakov.fintech.access.application.port.out.AccessApprovalStore;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalWorkflow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcAccessApprovalStore implements AccessApprovalStore {

    private static final String LOCK_REQUEST_SQL = """
            SELECT
                correlation_id,
                requester_id,
                target_user_id,
                target_application,
                requested_entitlement,
                requested_duration_days,
                policy_maximum_duration_days,
                status
            FROM access_requests
            WHERE request_id = :requestId
            FOR UPDATE
            """;

    private static final String REQUIRED_ROLES_SQL = """
            SELECT approval_role
            FROM access_request_policy_required_approvals
            WHERE request_id = :requestId
            ORDER BY sequence_number
            """;

    private static final String APPROVED_ROLES_SQL = """
            SELECT approval_role
            FROM access_request_approvals
            WHERE request_id = :requestId
              AND decision = 'APPROVE'
            ORDER BY decided_at, approval_id
            """;

    private static final String RECORDED_APPROVERS_SQL = """
            SELECT approver_id
            FROM access_request_approvals
            WHERE request_id = :requestId
            ORDER BY decided_at, approval_id
            """;

    private static final String INSERT_APPROVAL_SQL = """
            INSERT INTO access_request_approvals (
                approval_id,
                request_id,
                decided_at,
                approver_id,
                approval_role,
                decision,
                comment
            ) VALUES (
                :approvalId,
                :requestId,
                :decidedAt,
                :approverId,
                :approvalRole,
                :decision,
                :comment
            )
            """;

    private static final String UPDATE_STATUS_SQL = """
            UPDATE access_requests
            SET status = :status
            WHERE request_id = :requestId
            """;

    private final JdbcClient jdbcClient;

    public JdbcAccessApprovalStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<ApprovalWorkflow> lockWorkflow(UUID requestId) {
        Optional<LockedRequest> lockedRequest = jdbcClient.sql(LOCK_REQUEST_SQL)
                .param("requestId", requestId)
                .query((resultSet, rowNumber) -> new LockedRequest(
                        resultSet.getString("correlation_id"),
                        resultSet.getString("requester_id"),
                        resultSet.getString("target_user_id"),
                        resultSet.getString("target_application"),
                        resultSet.getString("requested_entitlement"),
                        resultSet.getInt("requested_duration_days"),
                        resultSet.getInt("policy_maximum_duration_days"),
                        AccessRequestStatus.valueOf(resultSet.getString("status"))
                ))
                .optional();

        if (lockedRequest.isEmpty()) {
            return Optional.empty();
        }

        List<String> requiredRoles = jdbcClient.sql(REQUIRED_ROLES_SQL)
                .param("requestId", requestId)
                .query(String.class)
                .list();
        List<String> approvedRoles = jdbcClient.sql(APPROVED_ROLES_SQL)
                .param("requestId", requestId)
                .query(String.class)
                .list();
        List<String> recordedApprovers = jdbcClient.sql(RECORDED_APPROVERS_SQL)
                .param("requestId", requestId)
                .query(String.class)
                .list();

        return Optional.of(new ApprovalWorkflow(
                requestId,
                lockedRequest.get().correlationId(),
                lockedRequest.get().requesterId(),
                lockedRequest.get().targetUserId(),
                lockedRequest.get().targetApplication(),
                lockedRequest.get().requestedEntitlement(),
                lockedRequest.get().requestedDurationDays(),
                lockedRequest.get().policyMaximumDurationDays(),
                lockedRequest.get().status(),
                new LinkedHashSet<>(requiredRoles),
                new LinkedHashSet<>(approvedRoles),
                new LinkedHashSet<>(recordedApprovers)
        ));
    }

    @Override
    public void save(AccessApproval approval) {
        int updatedRows = jdbcClient.sql(INSERT_APPROVAL_SQL)
                .param("approvalId", approval.approvalId())
                .param("requestId", approval.requestId())
                .param(
                        "decidedAt",
                        OffsetDateTime.ofInstant(approval.decidedAt(), ZoneOffset.UTC)
                )
                .param("approverId", approval.approverId())
                .param("approvalRole", approval.approvalRole())
                .param("decision", approval.decision().name())
                .param("comment", approval.comment())
                .update();

        if (updatedRows != 1) {
            throw new IllegalStateException("Access approval was not stored");
        }
    }

    @Override
    public void updateRequestStatus(UUID requestId, AccessRequestStatus status) {
        int updatedRows = jdbcClient.sql(UPDATE_STATUS_SQL)
                .param("requestId", requestId)
                .param("status", status.name())
                .update();

        if (updatedRows != 1) {
            throw new IllegalStateException("Access request status was not updated");
        }
    }

    private record LockedRequest(
            String correlationId,
            String requesterId,
            String targetUserId,
            String targetApplication,
            String requestedEntitlement,
            int requestedDurationDays,
            int policyMaximumDurationDays,
            AccessRequestStatus status
    ) {
    }
}
