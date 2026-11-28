package dev.serebriakov.fintech.policy.domain;

import java.util.List;

public record PolicyDecision(
        PolicyDecisionType decision,
        RiskLevel riskLevel,
        String policyVersion,
        int maximumDurationDays,
        List<String> reasonCodes,
        List<String> matchedRules,
        List<ApprovalRole> requiredApprovals
) {

    public PolicyDecision {
        reasonCodes = List.copyOf(reasonCodes);
        matchedRules = List.copyOf(matchedRules);
        requiredApprovals = List.copyOf(requiredApprovals);
    }
}
