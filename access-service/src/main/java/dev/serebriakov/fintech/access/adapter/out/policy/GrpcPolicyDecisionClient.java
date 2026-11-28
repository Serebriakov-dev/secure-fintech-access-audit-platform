package dev.serebriakov.fintech.access.adapter.out.policy;

import dev.serebriakov.fintech.access.application.PolicyServiceUnavailableException;
import dev.serebriakov.fintech.access.application.port.out.PolicyDecisionClient;
import dev.serebriakov.fintech.access.application.port.out.PolicyEvaluation;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionServiceGrpc;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationRequest;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationResponse;
import io.grpc.StatusRuntimeException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class GrpcPolicyDecisionClient implements PolicyDecisionClient {

    private final PolicyDecisionServiceGrpc.PolicyDecisionServiceBlockingStub stub;
    private final Duration deadline;

    public GrpcPolicyDecisionClient(
            PolicyDecisionServiceGrpc.PolicyDecisionServiceBlockingStub stub,
            @Value("${app.policy.client.deadline:1500ms}") Duration deadline
    ) {
        this.stub = stub;
        this.deadline = deadline;
    }

    @Override
    public PolicyDecision evaluate(PolicyEvaluation evaluation) {
        PolicyEvaluationRequest request = PolicyEvaluationRequest.newBuilder()
                .setRequestId(evaluation.requestId())
                .setCorrelationId(evaluation.correlationId())
                .setRequesterId(evaluation.requesterId())
                .setTargetUserId(evaluation.targetUserId())
                .setTargetApplication(evaluation.targetApplication())
                .setRequestedEntitlement(evaluation.requestedEntitlement())
                .setRequestedDurationDays(evaluation.requestedDurationDays())
                .addAllCurrentEntitlements(evaluation.currentEntitlements())
                .build();

        try {
            PolicyEvaluationResponse response = stub
                    .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                    .evaluate(request);
            return toDomain(response);
        } catch (StatusRuntimeException | IllegalStateException exception) {
            throw new PolicyServiceUnavailableException(
                    "No valid policy decision was available",
                    exception
            );
        }
    }

    private static PolicyDecision toDomain(PolicyEvaluationResponse response) {
        return new PolicyDecision(
                toDecision(response.getDecision()),
                toRiskLevel(response.getRiskLevel()),
                response.getPolicyVersion(),
                response.getMaximumDurationDays(),
                response.getReasonCodesList(),
                response.getMatchedRulesList(),
                response.getRequiredApprovalsList().stream()
                        .map(GrpcPolicyDecisionClient::toApprovalRole)
                        .toList()
        );
    }

    private static PolicyDecisionType toDecision(
            dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType decision
    ) {
        return switch (decision) {
            case ALLOW -> PolicyDecisionType.ALLOW;
            case DENY -> PolicyDecisionType.DENY;
            case REQUIRES_APPROVAL -> PolicyDecisionType.REQUIRES_APPROVAL;
            case POLICY_DECISION_TYPE_UNSPECIFIED, UNRECOGNIZED ->
                    throw new IllegalStateException("Policy service returned no decision");
        };
    }

    private static PolicyRiskLevel toRiskLevel(
            dev.serebriakov.fintech.policy.contract.v1.RiskLevel riskLevel
    ) {
        return switch (riskLevel) {
            case LOW -> PolicyRiskLevel.LOW;
            case MEDIUM -> PolicyRiskLevel.MEDIUM;
            case HIGH -> PolicyRiskLevel.HIGH;
            case CRITICAL -> PolicyRiskLevel.CRITICAL;
            case RISK_LEVEL_UNSPECIFIED, UNRECOGNIZED ->
                    throw new IllegalStateException("Policy service returned no risk level");
        };
    }

    private static String toApprovalRole(
            dev.serebriakov.fintech.policy.contract.v1.ApprovalRole role
    ) {
        return switch (role) {
            case MANAGER -> "MANAGER";
            case APPLICATION_OWNER -> "APPLICATION_OWNER";
            case SECURITY_OFFICER -> "SECURITY_OFFICER";
            case APPROVAL_ROLE_UNSPECIFIED, UNRECOGNIZED ->
                    throw new IllegalStateException("Policy service returned an invalid approval role");
        };
    }
}
