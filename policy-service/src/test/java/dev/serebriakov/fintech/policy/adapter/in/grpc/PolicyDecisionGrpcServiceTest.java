package dev.serebriakov.fintech.policy.adapter.in.grpc;

import dev.serebriakov.fintech.policy.application.PolicyEvaluationService;
import dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionType;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationRequest;
import dev.serebriakov.fintech.policy.contract.v1.PolicyEvaluationResponse;
import dev.serebriakov.fintech.policy.contract.v1.RiskLevel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PolicyDecisionGrpcServiceTest {

    private final PolicyDecisionGrpcService grpcService = new PolicyDecisionGrpcService(
            new PolicyEvaluationService()
    );

    @Test
    void mapsTheDomainDecisionToTheGrpcContract() {
        @SuppressWarnings("unchecked")
        StreamObserver<PolicyEvaluationResponse> observer = mock(StreamObserver.class);

        grpcService.evaluate(
                requestBuilder()
                        .setTargetApplication("TREASURY")
                        .setRequestedEntitlement("TREASURY_ADMIN")
                        .setRequestedDurationDays(14)
                        .build(),
                observer
        );

        ArgumentCaptor<PolicyEvaluationResponse> response = ArgumentCaptor.forClass(
                PolicyEvaluationResponse.class
        );
        verify(observer).onNext(response.capture());
        verify(observer).onCompleted();

        assertThat(response.getValue().getDecision()).isEqualTo(
                PolicyDecisionType.REQUIRES_APPROVAL
        );
        assertThat(response.getValue().getRiskLevel()).isEqualTo(RiskLevel.CRITICAL);
        assertThat(response.getValue().getRequiredApprovalsCount()).isEqualTo(3);
        assertThat(response.getValue().getPolicyVersion()).isEqualTo("policy-v1");
    }

    @Test
    void returnsInvalidArgumentForAnIncompleteRequest() {
        @SuppressWarnings("unchecked")
        StreamObserver<PolicyEvaluationResponse> observer = mock(StreamObserver.class);

        grpcService.evaluate(requestBuilder().build(), observer);

        ArgumentCaptor<Throwable> error = ArgumentCaptor.forClass(Throwable.class);
        verify(observer).onError(error.capture());

        assertThat(error.getValue()).isInstanceOf(StatusRuntimeException.class);
        assertThat(Status.fromThrowable(error.getValue()).getCode())
                .isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    private static PolicyEvaluationRequest.Builder requestBuilder() {
        return PolicyEvaluationRequest.newBuilder()
                .setRequestId("request-1")
                .setCorrelationId("correlation-1")
                .setRequesterId("requester-1")
                .setTargetUserId("target-1");
    }
}
