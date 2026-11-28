package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessApprovalStore;
import dev.serebriakov.fintech.access.application.port.out.AuditEventOutbox;
import dev.serebriakov.fintech.access.audit.AuditEventFactory;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import dev.serebriakov.fintech.access.domain.ApprovalWorkflow;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessApprovalServiceTest {

    private static final UUID REQUEST_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );

    @Mock
    private AccessApprovalStore approvalStore;

    @Mock
    private AuditEventOutbox auditEventOutbox;

    @Mock
    private AccessAssignmentService assignmentService;

    private AccessApprovalService service;

    @BeforeEach
    void setUp() {
        service = new AccessApprovalService(
                approvalStore,
                new AuditEventFactory(),
                auditEventOutbox,
                assignmentService
        );
    }

    @Test
    void keepsRequestPendingUntilAllRequiredRolesApprove() {
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(workflow(Set.of())));
        AccessApprovalResult result = service.decide(
                REQUEST_ID,
                "manager-100",
                Set.of("MANAGER"),
                command("MANAGER", ApprovalDecision.APPROVE)
        );

        assertThat(result.requestStatus()).isEqualTo(AccessRequestStatus.PENDING);
        assertThat(result.remainingApprovalRoles()).containsExactly("APPLICATION_OWNER");
        verify(approvalStore).save(any(AccessApproval.class));
        verify(approvalStore, never()).updateRequestStatus(any(), any());
        verifyNoInteractions(assignmentService);
    }

    @Test
    void approvesRequestWhenFinalRequiredRoleApproves() {
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(workflow(Set.of("MANAGER"))));
        AccessApprovalResult result = service.decide(
                REQUEST_ID,
                "owner-100",
                Set.of("APPLICATION_OWNER"),
                command("APPLICATION_OWNER", ApprovalDecision.APPROVE)
        );

        assertThat(result.requestStatus()).isEqualTo(AccessRequestStatus.APPROVED);
        assertThat(result.remainingApprovalRoles()).isEmpty();
        verify(approvalStore).updateRequestStatus(
                REQUEST_ID,
                AccessRequestStatus.APPROVED
        );
        verify(assignmentService).grant(any(ApprovalWorkflow.class),
                org.mockito.ArgumentMatchers.eq("owner-100"));
    }

    @Test
    void deniesRequestWhenRequiredApproverRejects() {
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(workflow(Set.of())));
        AccessApprovalResult result = service.decide(
                REQUEST_ID,
                "manager-100",
                Set.of("MANAGER"),
                command("MANAGER", ApprovalDecision.REJECT)
        );

        assertThat(result.requestStatus()).isEqualTo(AccessRequestStatus.DENIED);
        assertThat(result.remainingApprovalRoles()).isEmpty();
        verify(approvalStore).updateRequestStatus(
                REQUEST_ID,
                AccessRequestStatus.DENIED
        );

        ArgumentCaptor<AuditEvent> eventCaptor =
                ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditEventOutbox).enqueue(eventCaptor.capture());
        assertThat(eventCaptor.getValue().actorId()).isEqualTo("manager-100");
        assertThat(eventCaptor.getValue().outcome()).isEqualTo("REJECT");
        verifyNoInteractions(assignmentService);
    }

    @Test
    void rejectsDecisionWhenUserDoesNotHaveSelectedRole() {
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(workflow(Set.of())));

        assertThatThrownBy(() -> service.decide(
                REQUEST_ID,
                "user-100",
                Set.of("APPLICATION_OWNER"),
                command("MANAGER", ApprovalDecision.APPROVE)
        )).isInstanceOf(AccessApprovalForbiddenException.class);

        verify(approvalStore, never()).save(any());
        verify(approvalStore, never()).updateRequestStatus(any(), any());
        verifyNoInteractions(auditEventOutbox);
    }

    @Test
    void rejectsDuplicateApprovalForTheSameRole() {
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(workflow(Set.of("MANAGER"))));

        assertThatThrownBy(() -> service.decide(
                REQUEST_ID,
                "manager-200",
                Set.of("MANAGER"),
                command("MANAGER", ApprovalDecision.APPROVE)
        )).isInstanceOf(AccessApprovalConflictException.class)
                .hasMessageContaining("already approved");

        verify(approvalStore, never()).save(any());
    }

    @Test
    void preventsRequesterFromApprovingOwnRequest() {
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(workflow(Set.of())));

        assertThatThrownBy(() -> service.decide(
                REQUEST_ID,
                "requester-100",
                Set.of("MANAGER"),
                command("MANAGER", ApprovalDecision.APPROVE)
        )).isInstanceOf(AccessApprovalForbiddenException.class)
                .hasMessageContaining("own access request");

        verify(approvalStore, never()).save(any());
    }

    @Test
    void preventsSamePersonFromCompletingMultipleApprovalStages() {
        ApprovalWorkflow partiallyApproved = new ApprovalWorkflow(
                REQUEST_ID,
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                90,
                AccessRequestStatus.PENDING,
                Set.of("MANAGER", "APPLICATION_OWNER"),
                Set.of("MANAGER"),
                Set.of("multi-role-100")
        );
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(partiallyApproved));

        assertThatThrownBy(() -> service.decide(
                REQUEST_ID,
                "multi-role-100",
                Set.of("APPLICATION_OWNER"),
                command("APPLICATION_OWNER", ApprovalDecision.APPROVE)
        )).isInstanceOf(AccessApprovalConflictException.class)
                .hasMessageContaining("multiple approval stages");
    }

    @Test
    void rejectsDecisionForCompletedRequest() {
        ApprovalWorkflow completed = new ApprovalWorkflow(
                REQUEST_ID,
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                90,
                AccessRequestStatus.APPROVED,
                Set.of("MANAGER"),
                Set.of("MANAGER"),
                Set.of("manager-100")
        );
        when(approvalStore.lockWorkflow(REQUEST_ID))
                .thenReturn(Optional.of(completed));

        assertThatThrownBy(() -> service.decide(
                REQUEST_ID,
                "manager-100",
                Set.of("MANAGER"),
                command("MANAGER", ApprovalDecision.APPROVE)
        )).isInstanceOf(AccessApprovalConflictException.class)
                .hasMessageContaining("already APPROVED");
    }

    @Test
    void reportsMissingAccessRequest() {
        when(approvalStore.lockWorkflow(REQUEST_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.decide(
                REQUEST_ID,
                "manager-100",
                Set.of("MANAGER"),
                command("MANAGER", ApprovalDecision.APPROVE)
        )).isInstanceOf(AccessRequestNotFoundException.class);
    }

    private static ApprovalWorkflow workflow(Set<String> approvedRoles) {
        return new ApprovalWorkflow(
                REQUEST_ID,
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_REVIEWER",
                30,
                90,
                AccessRequestStatus.PENDING,
                Set.of("MANAGER", "APPLICATION_OWNER"),
                approvedRoles,
                approvedRoles.isEmpty() ? Set.of() : Set.of("manager-100")
        );
    }

    private static SubmitAccessApprovalCommand command(
            String role,
            ApprovalDecision decision
    ) {
        return new SubmitAccessApprovalCommand(role, decision, "Reviewed");
    }
}
