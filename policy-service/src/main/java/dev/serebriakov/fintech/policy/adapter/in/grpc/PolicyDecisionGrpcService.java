package dev.serebriakov.fintech.policy.adapter.in.grpc;

import dev.serebriakov.fintech.policy.application.PolicyEvaluationService;
import dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionServiceGrpc;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationRequest;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationResponse;
import dev.serebriakov.fintech.policy.domain.ApprovalRole;
import dev.serebriakov.fintech.policy.domain.PolicyDecision;
import dev.serebriakov.fintech.policy.domain.PolicyEvaluationCommand;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;

import java.util.Set;

@GrpcService
public class PolicyDecisionGrpcService extends PolicyDecisionServiceGrpc.PolicyDecisionServiceImplBase {

    private final PolicyEvaluationService policyEvaluationService;

    public PolicyDecisionGrpcService(PolicyEvaluationService policyEvaluationService) {
        this.policyEvaluationService = policyEvaluationService;
    }

    @Override
    public void evaluate(
            PolicyEvaluationRequest request,
            StreamObserver<PolicyEvaluationResponse> responseObserver
    ) {
        try {
            PolicyDecision decision = policyEvaluationService.evaluate(
                    new PolicyEvaluationCommand(
                            request.getRequestId(),
                            request.getCorrelationId(),
                            request.getRequesterId(),
                            request.getTargetUserId(),
                            request.getTargetApplication(),
                            request.getRequestedEntitlement(),
                            request.getRequestedDurationDays(),
                            Set.copyOf(request.getCurrentEntitlementsList())
                    )
            );

            responseObserver.onNext(toResponse(decision));
            responseObserver.onCompleted();
        } catch (IllegalArgumentException exception) {
            responseObserver.onError(
                    Status.INVALID_ARGUMENT
                            .withDescription(exception.getMessage())
                            .asRuntimeException()
            );
        }
    }

    private static PolicyEvaluationResponse toResponse(PolicyDecision decision) {
        return PolicyEvaluationResponse.newBuilder()
                .setDecision(toContractDecision(decision.decision()))
                .setRiskLevel(toContractRisk(decision.riskLevel()))
                .setPolicyVersion(decision.policyVersion())
                .setMaximumDurationDays(decision.maximumDurationDays())
                .addAllReasonCodes(decision.reasonCodes())
                .addAllMatchedRules(decision.matchedRules())
                .addAllRequiredApprovals(
                        decision.requiredApprovals().stream()
                                .map(PolicyDecisionGrpcService::toContractApprovalRole)
                                .toList()
                )
                .build();
    }

    private static dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType toContractDecision(
            dev.serebriakov.fintech.policy.domain.PolicyDecisionType decision
    ) {
        return switch (decision) {
            case ALLOW -> dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType.ALLOW;
            case DENY -> dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType.DENY;
            case REQUIRES_APPROVAL ->
                    dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType.REQUIRES_APPROVAL;
        };
    }

    private static dev.serebriakov.fintech.policy.contract.v1.RiskLevel toContractRisk(
            dev.serebriakov.fintech.policy.domain.RiskLevel riskLevel
    ) {
        return switch (riskLevel) {
            case LOW -> dev.serebriakov.fintech.policy.contract.v1.RiskLevel.LOW;
            case MEDIUM -> dev.serebriakov.fintech.policy.contract.v1.RiskLevel.MEDIUM;
            case HIGH -> dev.serebriakov.fintech.policy.contract.v1.RiskLevel.HIGH;
            case CRITICAL -> dev.serebriakov.fintech.policy.contract.v1.RiskLevel.CRITICAL;
        };
    }

    private static dev.serebriakov.fintech.policy.contract.v1.ApprovalRole toContractApprovalRole(
            ApprovalRole role
    ) {
        return switch (role) {
            case MANAGER -> dev.serebriakov.fintech.policy.contract.v1.ApprovalRole.MANAGER;
            case APPLICATION_OWNER ->
                    dev.serebriakov.fintech.policy.contract.v1.ApprovalRole.APPLICATION_OWNER;
            case SECURITY_OFFICER ->
                    dev.serebriakov.fintech.policy.contract.v1.ApprovalRole.SECURITY_OFFICER;
        };
    }
}
