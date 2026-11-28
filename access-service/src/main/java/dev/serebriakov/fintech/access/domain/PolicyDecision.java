package dev.serebriakov.fintech.access.domain;

import java.util.List;

public record PolicyDecision(
        PolicyDecisionType decision,
        PolicyRiskLevel riskLevel,
        String policyVersion,
        int maximumDurationDays,
        List<String> reasonCodes,
        List<String> matchedRules,
        List<String> requiredApprovals
) {
    public PolicyDecision {
        reasonCodes = List.copyOf(reasonCodes);
        matchedRules = List.copyOf(matchedRules);
        requiredApprovals = List.copyOf(requiredApprovals);
    }
}
