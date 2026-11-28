package dev.serebriakov.fintech.policy.application;

import dev.serebriakov.fintech.policy.domain.ApprovalRole;
import dev.serebriakov.fintech.policy.domain.PolicyDecision;
import dev.serebriakov.fintech.policy.domain.PolicyDecisionType;
import dev.serebriakov.fintech.policy.domain.PolicyEvaluationCommand;
import dev.serebriakov.fintech.policy.domain.RiskLevel;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PolicyEvaluationServiceTest {

    private final PolicyEvaluationService service = new PolicyEvaluationService();

    @Test
    void allowsLowRiskAccessWithinTheDurationLimit() {
        PolicyDecision decision = service.evaluate(command(
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                30,
                Set.of()
        ));

        assertThat(decision.decision()).isEqualTo(PolicyDecisionType.ALLOW);
        assertThat(decision.riskLevel()).isEqualTo(RiskLevel.LOW);
        assertThat(decision.maximumDurationDays()).isEqualTo(365);
        assertThat(decision.requiredApprovals()).isEmpty();
    }

    @Test
    void requiresThreeApprovalsForCriticalAccess() {
        PolicyDecision decision = service.evaluate(command(
                "TREASURY",
                "TREASURY_ADMIN",
                14,
                Set.of()
        ));

        assertThat(decision.decision()).isEqualTo(PolicyDecisionType.REQUIRES_APPROVAL);
        assertThat(decision.riskLevel()).isEqualTo(RiskLevel.CRITICAL);
        assertThat(decision.requiredApprovals()).containsExactly(
                ApprovalRole.MANAGER,
                ApprovalRole.APPLICATION_OWNER,
                ApprovalRole.SECURITY_OFFICER
        );
    }

    @Test
    void deniesConflictingPaymentEntitlements() {
        PolicyDecision decision = service.evaluate(command(
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                Set.of("PAYMENT_INITIATOR")
        ));

        assertThat(decision.decision()).isEqualTo(PolicyDecisionType.DENY);
        assertThat(decision.reasonCodes()).containsExactly("SOD_CONFLICT");
        assertThat(decision.matchedRules()).containsExactly("SOD-PAYMENTS-001");
    }

    @Test
    void deniesDurationAboveTheRiskLimit() {
        PolicyDecision decision = service.evaluate(command(
                "CUSTOMER_DATA",
                "CUSTOMER_DATA_EXPORT",
                120,
                Set.of()
        ));

        assertThat(decision.decision()).isEqualTo(PolicyDecisionType.DENY);
        assertThat(decision.maximumDurationDays()).isEqualTo(90);
        assertThat(decision.reasonCodes()).containsExactly("DURATION_EXCEEDS_POLICY");
    }

    @Test
    void deniesUnknownEntitlementsByDefault() {
        PolicyDecision decision = service.evaluate(command(
                "PAYMENTS_CORE",
                "UNREGISTERED_ROLE",
                30,
                Set.of()
        ));

        assertThat(decision.decision()).isEqualTo(PolicyDecisionType.DENY);
        assertThat(decision.riskLevel()).isEqualTo(RiskLevel.CRITICAL);
        assertThat(decision.reasonCodes()).containsExactly("ENTITLEMENT_NOT_CATALOGUED");
    }

    @Test
    void rejectsIncompleteRequests() {
        PolicyEvaluationCommand invalid = new PolicyEvaluationCommand(
                "request-1",
                "correlation-1",
                "requester-1",
                "target-1",
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                0,
                Set.of()
        );

        assertThatThrownBy(() -> service.evaluate(invalid))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("requestedDurationDays must be positive");
    }

    private static PolicyEvaluationCommand command(
            String targetApplication,
            String requestedEntitlement,
            int durationDays,
            Set<String> currentEntitlements
    ) {
        return new PolicyEvaluationCommand(
                "request-1",
                "correlation-1",
                "requester-1",
                "target-1",
                targetApplication,
                requestedEntitlement,
                durationDays,
                currentEntitlements
        );
    }
}
