package dev.serebriakov.fintech.bff.web;

import dev.serebriakov.fintech.bff.api.AccessAssignmentView;
import dev.serebriakov.fintech.bff.api.AccessRequestSummaryView;
import dev.serebriakov.fintech.bff.api.AuditIntegrityView;
import dev.serebriakov.fintech.bff.api.PageView;
import dev.serebriakov.fintech.bff.client.AccessServiceClient;
import dev.serebriakov.fintech.bff.client.AuditServiceClient;
import dev.serebriakov.fintech.bff.security.SessionAccessTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.mockito.Mockito.when;

@GraphQlTest(BffGraphQlController.class)
class BffGraphQlControllerTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private AccessServiceClient accessService;

    @MockitoBean
    private AuditServiceClient auditService;

    @MockitoBean
    private SessionAccessTokenProvider tokenProvider;

    @Test
    void aggregatesDashboardWithoutExposingAccessToken() {
        when(tokenProvider.currentAccessToken()).thenReturn("secret-token");
        when(accessService.findOwnRequests(
                "secret-token", "PENDING", 0, 1
        )).thenReturn(new PageView<>(List.of(), 0, 1, 4, 4));
        when(accessService.findAssignments(
                "secret-token", "ACTIVE", 0, 1
        )).thenReturn(new PageView<>(List.of(), 0, 1, 2, 2));
        when(auditService.verifyIntegrity("secret-token"))
                .thenReturn(new AuditIntegrityView(
                        "VALID", 18, null, null,
                        "18", "hash", "2026-11-29T09:00:00Z"
                ));

        graphQlTester.document("""
                        {
                          dashboard {
                            pendingRequests
                            activeAssignments
                            auditIntegrityStatus
                            auditEventsChecked
                          }
                        }
                        """)
                .execute()
                .path("dashboard.pendingRequests").entity(Integer.class)
                .isEqualTo(4)
                .path("dashboard.activeAssignments").entity(Integer.class)
                .isEqualTo(2)
                .path("dashboard.auditIntegrityStatus").entity(String.class)
                .isEqualTo("VALID")
                .path("dashboard.auditEventsChecked").entity(Integer.class)
                .isEqualTo(18);
    }

    @Test
    void exposesPaginatedOwnRequests() {
        when(tokenProvider.currentAccessToken()).thenReturn("secret-token");
        when(accessService.findOwnRequests(
                "secret-token", "PENDING", 0, 20
        )).thenReturn(new PageView<AccessRequestSummaryView>(
                List.of(),
                0,
                20,
                0,
                0
        ));

        graphQlTester.document("""
                        {
                          myAccessRequests(status: "PENDING") {
                            page
                            size
                            totalElements
                          }
                        }
                        """)
                .execute()
                .path("myAccessRequests.page").entity(Integer.class)
                .isEqualTo(0)
                .path("myAccessRequests.size").entity(Integer.class)
                .isEqualTo(20)
                .path("myAccessRequests.totalElements").entity(Integer.class)
                .isEqualTo(0);
    }
}
