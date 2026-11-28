package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestStore;
import dev.serebriakov.fintech.access.application.port.out.PolicyDecisionClient;
import dev.serebriakov.fintech.access.application.port.out.PolicyEvaluation;
import dev.serebriakov.fintech.access.audit.AuditEventFactory;
import dev.serebriakov.fintech.access.audit.KafkaAuditEventPublisher;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessRequestServiceTest {

    @Mock
    private AccessRequestStore accessRequestStore;

    @Mock
    private PolicyDecisionClient policyDecisionClient;

    @Mock
    private KafkaAuditEventPublisher auditEventPublisher;

    private AccessRequestService service;

    @BeforeEach
    void setUp() {
        service = new AccessRequestService(
                accessRequestStore,
                policyDecisionClient,
                new AuditEventFactory(),
                auditEventPublisher
        );
    }

    @Test
    void storesApprovedRequestAndPublishesPolicyOutcome() {
        when(policyDecisionClient.evaluate(any(PolicyEvaluation.class)))
                .thenReturn(decision(PolicyDecisionType.ALLOW));
        when(auditEventPublisher.publish(any(AuditEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        AccessRequest request = service.submit(command());

        assertThat(request.requestId()).isNotNull();
        assertThat(request.createdAt()).isNotNull();
        assertThat(request.status()).isEqualTo(AccessRequestStatus.APPROVED);
        assertThat(request.requestedEntitlement()).isEqualTo("PAYMENT_VIEWER");
        verify(accessRequestStore).save(request);

        ArgumentCaptor<PolicyEvaluation> evaluationCaptor =
                ArgumentCaptor.forClass(PolicyEvaluation.class);
        verify(policyDecisionClient).evaluate(evaluationCaptor.capture());
        PolicyEvaluation evaluation = evaluationCaptor.getValue();
        assertThat(evaluation.requestId()).isEqualTo(request.requestId().toString());
        assertThat(evaluation.requesterId()).isEqualTo("requester-100");
        assertThat(evaluation.targetUserId()).isEqualTo("target-100");
        assertThat(evaluation.currentEntitlements()).isEmpty();

        ArgumentCaptor<AuditEvent> eventCaptor =
                ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditEventPublisher).publish(eventCaptor.capture());
        AuditEvent event = eventCaptor.getValue();
        assertThat(event.action()).isEqualTo("ACCESS_REQUEST_CREATED");
        assertThat(event.outcome()).isEqualTo("ALLOW");
    }

    @ParameterizedTest
    @CsvSource({
            "DENY,DENIED",
            "REQUIRES_APPROVAL,PENDING"
    })
    void mapsPolicyDecisionToWorkflowStatus(
            PolicyDecisionType decisionType,
            AccessRequestStatus expectedStatus
    ) {
        when(policyDecisionClient.evaluate(any(PolicyEvaluation.class)))
                .thenReturn(decision(decisionType));
        when(auditEventPublisher.publish(any(AuditEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        AccessRequest request = service.submit(command());

        assertThat(request.status()).isEqualTo(expectedStatus);
        verify(accessRequestStore).save(request);
    }

    @Test
    void doesNotStoreRequestWhenPolicyDecisionIsUnavailable() {
        PolicyServiceUnavailableException failure = new PolicyServiceUnavailableException(
                "No policy decision",
                new IllegalStateException("connection failed")
        );
        when(policyDecisionClient.evaluate(any(PolicyEvaluation.class)))
                .thenThrow(failure);

        assertThatThrownBy(() -> service.submit(command()))
                .isSameAs(failure);

        verifyNoInteractions(accessRequestStore, auditEventPublisher);
    }

    private static SubmitAccessRequestCommand command() {
        return new SubmitAccessRequestCommand(
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                30
        );
    }

    private static PolicyDecision decision(PolicyDecisionType decisionType) {
        return new PolicyDecision(
                decisionType,
                PolicyRiskLevel.LOW,
                "2026.11.1",
                365,
                List.of("ENTITLEMENT_ALLOWED"),
                List.of("catalog:payment-viewer"),
                List.of()
        );
    }
}
