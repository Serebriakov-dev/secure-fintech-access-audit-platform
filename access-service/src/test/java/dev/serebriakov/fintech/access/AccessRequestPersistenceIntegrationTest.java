package dev.serebriakov.fintech.access;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccessRequestPersistenceIntegrationTest {

    @Autowired
    private AccessRequestStore accessRequestStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void storesAccessRequestAndPolicyDecision() {
        AccessRequest request = new AccessRequest(
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                Instant.parse("2026-11-22T10:00:00Z"),
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                AccessRequestStatus.PENDING,
                new PolicyDecision(
                        PolicyDecisionType.REQUIRES_APPROVAL,
                        PolicyRiskLevel.HIGH,
                        "2026.11.1",
                        90,
                        List.of("APPROVAL_REQUIRED"),
                        List.of("catalog:payment-reviewer"),
                        List.of("MANAGER", "APPLICATION_OWNER")
                )
        );

        accessRequestStore.save(request);

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM access_requests WHERE request_id = ?",
                Long.class,
                request.requestId()
        );
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM access_requests WHERE request_id = ?",
                String.class,
                request.requestId()
        );
        String policyDecision = jdbcTemplate.queryForObject(
                "SELECT policy_decision FROM access_requests WHERE request_id = ?",
                String.class,
                request.requestId()
        );
        Long approvalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM access_request_policy_required_approvals "
                        + "WHERE request_id = ?",
                Long.class,
                request.requestId()
        );

        assertThat(count).isEqualTo(1L);
        assertThat(status).isEqualTo("PENDING");
        assertThat(policyDecision).isEqualTo("REQUIRES_APPROVAL");
        assertThat(approvalCount).isEqualTo(2L);
    }
}
