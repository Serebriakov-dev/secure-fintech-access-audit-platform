package dev.serebriakov.fintech.access.application;

import dev.serebriakov.fintech.access.application.port.out.AccessRequestQueryRepository;
import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;
import dev.serebriakov.fintech.access.domain.PolicyDecisionType;
import dev.serebriakov.fintech.access.domain.PolicyRiskLevel;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccessRequestQueryServiceTest {

    private static final UUID REQUEST_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );

    @Mock
    private AccessRequestQueryRepository repository;

    @ParameterizedTest
    @MethodSource("authorizedActors")
    void returnsDetailsToAuthorizedActor(AuthenticatedActor actor) {
        AccessRequestDetails details = details();
        when(repository.findDetailsById(REQUEST_ID))
                .thenReturn(Optional.of(details));
        AccessRequestQueryService service = new AccessRequestQueryService(repository);

        assertThat(service.getDetails(REQUEST_ID, actor)).isSameAs(details);
    }

    @Test
    void hidesRequestFromUnrelatedActor() {
        when(repository.findDetailsById(REQUEST_ID))
                .thenReturn(Optional.of(details()));
        AccessRequestQueryService service = new AccessRequestQueryService(repository);

        assertThatThrownBy(() -> service.getDetails(
                REQUEST_ID,
                new AuthenticatedActor("stranger-100", Set.of("ACCESS_REQUESTER"))
        )).isInstanceOf(AccessRequestNotFoundException.class);
    }

    @Test
    void returnsOnlyRequestsCreatedByAuthenticatedActor() {
        AuthenticatedActor actor = new AuthenticatedActor(
                "requester-100",
                Set.of("ACCESS_REQUESTER")
        );
        PageResult<AccessRequestSummary> expected = PageResult.of(
                List.of(),
                1,
                10,
                0
        );
        when(repository.findByRequester(
                "requester-100",
                AccessRequestStatus.PENDING,
                1,
                10
        )).thenReturn(expected);
        AccessRequestQueryService service = new AccessRequestQueryService(repository);

        assertThat(service.findOwnRequests(
                actor,
                AccessRequestStatus.PENDING,
                1,
                10
        )).isSameAs(expected);
    }

    @Test
    void passesOnlySupportedRolesToApprovalQueue() {
        AuthenticatedActor actor = new AuthenticatedActor(
                "manager-100",
                Set.of("MANAGER", "AUDITOR", "OFFLINE_ACCESS")
        );
        PageResult<AccessRequestSummary> expected = PageResult.of(
                List.of(),
                0,
                20,
                0
        );
        when(repository.findApprovalQueue(
                "manager-100",
                Set.of("MANAGER"),
                0,
                20
        )).thenReturn(expected);
        AccessRequestQueryService service = new AccessRequestQueryService(repository);

        assertThat(service.findApprovalQueue(actor, 0, 20)).isSameAs(expected);
        verify(repository).findApprovalQueue(
                "manager-100",
                Set.of("MANAGER"),
                0,
                20
        );
    }

    @Test
    void rejectsApprovalQueueWithoutApprovalRole() {
        AccessRequestQueryService service = new AccessRequestQueryService(repository);

        assertThatThrownBy(() -> service.findApprovalQueue(
                new AuthenticatedActor("auditor-100", Set.of("AUDITOR")),
                0,
                20
        )).isInstanceOf(AccessApprovalForbiddenException.class);
    }

    private static Stream<Arguments> authorizedActors() {
        return Stream.of(
                Arguments.of(new AuthenticatedActor(
                        "requester-100",
                        Set.of("ACCESS_REQUESTER")
                )),
                Arguments.of(new AuthenticatedActor(
                        "target-100",
                        Set.of("ACCESS_REQUESTER")
                )),
                Arguments.of(new AuthenticatedActor(
                        "manager-100",
                        Set.of("MANAGER")
                )),
                Arguments.of(new AuthenticatedActor(
                        "auditor-100",
                        Set.of("AUDITOR")
                ))
        );
    }

    private static AccessRequestDetails details() {
        return new AccessRequestDetails(
                new AccessRequest(
                        REQUEST_ID,
                        Instant.parse("2026-11-28T20:00:00Z"),
                        "correlation-100",
                        "requester-100",
                        "target-100",
                        "PAYMENTS_CORE",
                        "PAYMENT_REVIEWER",
                        30,
                        AccessRequestStatus.PENDING,
                        new PolicyDecision(
                                PolicyDecisionType.REQUIRES_APPROVAL,
                                PolicyRiskLevel.HIGH,
                                "2026.11.1",
                                90,
                                List.of("APPROVAL_REQUIRED"),
                                List.of("catalog:payment-reviewer"),
                                List.of("MANAGER", "APPLICATION_OWNER")
                        )
                ),
                List.of()
        );
    }
}
