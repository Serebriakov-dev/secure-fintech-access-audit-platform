package dev.serebriakov.fintech.policy.application;

import dev.serebriakov.fintech.policy.domain.ApprovalRole;
import dev.serebriakov.fintech.policy.domain.PolicyDecision;
import dev.serebriakov.fintech.policy.domain.PolicyDecisionType;
import dev.serebriakov.fintech.policy.domain.PolicyEvaluationCommand;
import dev.serebriakov.fintech.policy.domain.RiskLevel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PolicyEvaluationService {

    static final String POLICY_VERSION = "policy-v1";

    private static final String ENTITLEMENT_CATALOG_RULE = "ENTITLEMENT-CATALOG-001";
    private static final String APPLICATION_BOUNDARY_RULE = "APPLICATION-BOUNDARY-001";
    private static final String SOD_RULE = "SOD-PAYMENTS-001";
    private static final String DURATION_RULE = "DURATION-BY-RISK-001";
    private static final String APPROVAL_RULE = "APPROVAL-BY-RISK-001";

    private static final Map<String, EntitlementPolicy> ENTITLEMENT_POLICIES = Map.of(
            "PAYMENT_VIEWER", new EntitlementPolicy("PAYMENTS_CORE", RiskLevel.LOW, 365),
            "PAYMENT_INITIATOR", new EntitlementPolicy("PAYMENTS_CORE", RiskLevel.MEDIUM, 180),
            "PAYMENT_REVIEWER", new EntitlementPolicy("PAYMENTS_CORE", RiskLevel.HIGH, 90),
            "CUSTOMER_DATA_EXPORT", new EntitlementPolicy("CUSTOMER_DATA", RiskLevel.HIGH, 90),
            "TREASURY_ADMIN", new EntitlementPolicy("TREASURY", RiskLevel.CRITICAL, 30)
    );

    private static final Map<String, Set<String>> CONFLICTING_ENTITLEMENTS = Map.of(
            "PAYMENT_INITIATOR", Set.of("PAYMENT_REVIEWER"),
            "PAYMENT_REVIEWER", Set.of("PAYMENT_INITIATOR")
    );

    public PolicyDecision evaluate(PolicyEvaluationCommand command) {
        validate(command);

        EntitlementPolicy policy = ENTITLEMENT_POLICIES.get(command.requestedEntitlement());
        if (policy == null) {
            return deny(
                    RiskLevel.CRITICAL,
                    0,
                    "ENTITLEMENT_NOT_CATALOGUED",
                    ENTITLEMENT_CATALOG_RULE
            );
        }

        if (!policy.targetApplication().equals(command.targetApplication())) {
            return deny(
                    policy.riskLevel(),
                    policy.maximumDurationDays(),
                    "ENTITLEMENT_APPLICATION_MISMATCH",
                    APPLICATION_BOUNDARY_RULE
            );
        }

        if (hasSeparationOfDutiesConflict(command)) {
            return deny(
                    policy.riskLevel(),
                    policy.maximumDurationDays(),
                    "SOD_CONFLICT",
                    SOD_RULE
            );
        }

        if (command.requestedDurationDays() > policy.maximumDurationDays()) {
            return deny(
                    policy.riskLevel(),
                    policy.maximumDurationDays(),
                    "DURATION_EXCEEDS_POLICY",
                    DURATION_RULE
            );
        }

        List<ApprovalRole> approvals = approvalsFor(policy.riskLevel());
        if (approvals.isEmpty()) {
            return new PolicyDecision(
                    PolicyDecisionType.ALLOW,
                    policy.riskLevel(),
                    POLICY_VERSION,
                    policy.maximumDurationDays(),
                    List.of("POLICY_ALLOW"),
                    List.of(DURATION_RULE, APPROVAL_RULE),
                    List.of()
            );
        }

        return new PolicyDecision(
                PolicyDecisionType.REQUIRES_APPROVAL,
                policy.riskLevel(),
                POLICY_VERSION,
                policy.maximumDurationDays(),
                List.of("APPROVAL_REQUIRED"),
                List.of(DURATION_RULE, APPROVAL_RULE),
                approvals
        );
    }

    private static void validate(PolicyEvaluationCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("Policy evaluation command is required");
        }
        requireText(command.requestId(), "requestId");
        requireText(command.correlationId(), "correlationId");
        requireText(command.requesterId(), "requesterId");
        requireText(command.targetUserId(), "targetUserId");
        requireText(command.targetApplication(), "targetApplication");
        requireText(command.requestedEntitlement(), "requestedEntitlement");
        if (command.requestedDurationDays() <= 0) {
            throw new IllegalArgumentException("requestedDurationDays must be positive");
        }
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
    }

    private static boolean hasSeparationOfDutiesConflict(PolicyEvaluationCommand command) {
        Set<String> conflicts = CONFLICTING_ENTITLEMENTS.getOrDefault(
                command.requestedEntitlement(),
                Set.of()
        );
        return command.currentEntitlements().stream().anyMatch(conflicts::contains);
    }

    private static List<ApprovalRole> approvalsFor(RiskLevel riskLevel) {
        List<ApprovalRole> approvals = new ArrayList<>();
        switch (riskLevel) {
            case LOW -> {
                return List.of();
            }
            case MEDIUM -> approvals.add(ApprovalRole.MANAGER);
            case HIGH -> {
                approvals.add(ApprovalRole.MANAGER);
                approvals.add(ApprovalRole.APPLICATION_OWNER);
            }
            case CRITICAL -> {
                approvals.add(ApprovalRole.MANAGER);
                approvals.add(ApprovalRole.APPLICATION_OWNER);
                approvals.add(ApprovalRole.SECURITY_OFFICER);
            }
        }
        return List.copyOf(approvals);
    }

    private static PolicyDecision deny(
            RiskLevel riskLevel,
            int maximumDurationDays,
            String reasonCode,
            String matchedRule
    ) {
        return new PolicyDecision(
                PolicyDecisionType.DENY,
                riskLevel,
                POLICY_VERSION,
                maximumDurationDays,
                List.of(reasonCode),
                List.of(matchedRule),
                List.of()
        );
    }

    private record EntitlementPolicy(
            String targetApplication,
            RiskLevel riskLevel,
            int maximumDurationDays
    ) {
    }
}
