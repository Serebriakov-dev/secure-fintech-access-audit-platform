package dev.serebriakov.fintech.access.adapter.out.persistence;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Repository
public class JdbcAccessRequestStore implements AccessRequestStore {

    private static final String INSERT_SQL = """
            INSERT INTO access_requests (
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
            )
            VALUES (
                :requestId,
                :createdAt,
                :correlationId,
                :requesterId,
                :targetUserId,
                :targetApplication,
                :requestedEntitlement,
                :requestedDurationDays,
                :status,
                :policyDecision,
                :policyRiskLevel,
                :policyVersion,
                :policyMaximumDurationDays
            )
            """;

    private static final String INSERT_REASON_CODE_SQL = """
            INSERT INTO access_request_policy_reason_codes (
                request_id, sequence_number, reason_code
            ) VALUES (:requestId, :sequenceNumber, :value)
            """;

    private static final String INSERT_MATCHED_RULE_SQL = """
            INSERT INTO access_request_policy_matched_rules (
                request_id, sequence_number, rule_id
            ) VALUES (:requestId, :sequenceNumber, :value)
            """;

    private static final String INSERT_REQUIRED_APPROVAL_SQL = """
            INSERT INTO access_request_policy_required_approvals (
                request_id, sequence_number, approval_role
            ) VALUES (:requestId, :sequenceNumber, :value)
            """;

    private final JdbcClient jdbcClient;

    public JdbcAccessRequestStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    @Transactional
    public void save(AccessRequest request) {
        int updatedRows = jdbcClient.sql(INSERT_SQL)
                .param("requestId", request.requestId())
                .param(
                        "createdAt",
                        OffsetDateTime.ofInstant(
                                request.createdAt(),
                                ZoneOffset.UTC
                        )
                )
                .param("correlationId", request.correlationId())
                .param("requesterId", request.requesterId())
                .param("targetUserId", request.targetUserId())
                .param("targetApplication", request.targetApplication())
                .param("requestedEntitlement", request.requestedEntitlement())
                .param("requestedDurationDays", request.requestedDurationDays())
                .param("status", request.status().name())
                .param("policyDecision", request.policyDecision().decision().name())
                .param("policyRiskLevel", request.policyDecision().riskLevel().name())
                .param("policyVersion", request.policyDecision().policyVersion())
                .param(
                        "policyMaximumDurationDays",
                        request.policyDecision().maximumDurationDays()
                )
                .update();

        if (updatedRows != 1) {
            throw new IllegalStateException("Access request was not stored");
        }

        saveDetails(
                INSERT_REASON_CODE_SQL,
                request.requestId(),
                request.policyDecision().reasonCodes()
        );
        saveDetails(
                INSERT_MATCHED_RULE_SQL,
                request.requestId(),
                request.policyDecision().matchedRules()
        );
        saveDetails(
                INSERT_REQUIRED_APPROVAL_SQL,
                request.requestId(),
                request.policyDecision().requiredApprovals()
        );
    }

    private void saveDetails(String sql, UUID requestId, List<String> values) {
        for (int index = 0; index < values.size(); index++) {
            jdbcClient.sql(sql)
                    .param("requestId", requestId)
                    .param("sequenceNumber", index)
                    .param("value", values.get(index))
                    .update();
        }
    }
}
