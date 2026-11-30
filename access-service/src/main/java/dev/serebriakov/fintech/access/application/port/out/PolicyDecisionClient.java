package dev.serebriakov.fintech.access.application.port.out;

import dev.serebriakov.fintech.access.domain.PolicyDecision;

public interface PolicyDecisionClient {

    PolicyDecision evaluate(PolicyEvaluation evaluation);
}
