package dev.serebriakov.fintech.access.adapter.out.policy;

import dev.serebriakov.fintech.access.application.PolicyServiceUnavailableException;
import dev.serebriakov.fintech.access.application.port.out.PolicyEvaluation;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.policy.contract.v1.ApprovalRole;
import dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionServiceGrpc;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationRequest;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationResponse;
import dev.serebriakov.fintech.policy.contract.v1.RiskLevel;
import io.grpc.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GrpcPolicyDecisionClientTest {

    @Mock
    private PolicyDecisionServiceGrpc.PolicyDecisionServiceBlockingStub stub;

    private GrpcPolicyDecisionClient client;

    @BeforeEach
    void setUp() {
        when(stub.withDeadlineAfter(1500, TimeUnit.MILLISECONDS)).thenReturn(stub);
        client = new GrpcPolicyDecisionClient(stub, Duration.ofMillis(1500));
    }

    @Test
    void sendsEvaluationAndMapsResponse() {
        PolicyEvaluationResponse response = PolicyEvaluationResponse.newBuilder()
                .setDecision(
                        dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType
                                .REQUIRES_APPROVAL
                )
                .setRiskLevel(RiskLevel.HIGH)
                .setPolicyVersion("2026.11.1")
                .setMaximumDurationDays(90)
                .addReasonCodes("APPROVAL_REQUIRED")
                .addMatchedRules("catalog:payment-reviewer")
                .addRequiredApprovals(ApprovalRole.MANAGER)
                .build();
        when(stub.evaluate(any(PolicyEvaluationRequest.class))).thenReturn(response);

        PolicyDecision decision = client.evaluate(evaluation());

        assertThat(decision.decision()).isEqualTo(PolicyDecisionType.REQUIRES_APPROVAL);
        assertThat(decision.riskLevel()).isEqualTo(PolicyRiskLevel.HIGH);
        assertThat(decision.requiredApprovals()).containsExactly("MANAGER");

        ArgumentCaptor<PolicyEvaluationRequest> requestCaptor =
                ArgumentCaptor.forClass(PolicyEvaluationRequest.class);
        verify(stub).evaluate(requestCaptor.capture());
        PolicyEvaluationRequest request = requestCaptor.getValue();
        assertThat(request.getRequestId()).isEqualTo("request-100");
        assertThat(request.getCurrentEntitlementsList())
                .containsExactly("PAYMENT_INITIATOR");
    }

    @Test
    void failsClosedWhenGrpcCallIsUnavailable() {
        when(stub.evaluate(any(PolicyEvaluationRequest.class)))
                .thenThrow(Status.UNAVAILABLE.asRuntimeException());

        assertThatThrownBy(() -> client.evaluate(evaluation()))
                .isInstanceOf(PolicyServiceUnavailableException.class)
                .hasMessage("No valid policy decision was available");
    }

    private static PolicyEvaluation evaluation() {
        return new PolicyEvaluation(
                "request-100",
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                Set.of("PAYMENT_INITIATOR")
        );
    }
}
