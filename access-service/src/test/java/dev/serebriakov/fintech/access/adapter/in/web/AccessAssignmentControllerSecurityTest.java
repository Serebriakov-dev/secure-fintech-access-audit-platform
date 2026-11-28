package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessAssignmentService;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import dev.serebriakov.fintech.access.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccessAssignmentController.class)
@Import(SecurityConfiguration.class)
class AccessAssignmentControllerSecurityTest {

    private static final UUID ASSIGNMENT_ID = UUID.fromString(
            "22222222-2222-2222-2222-222222222222"
    );

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessAssignmentService assignmentService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void rejectsUnauthenticatedAssignmentQuery() throws Exception {
        mockMvc.perform(get("/api/v1/access-assignments"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(assignmentService);
    }

    @Test
    void returnsVisibleAssignmentsToAuthenticatedUser() throws Exception {
        when(assignmentService.find(
                any(AuthenticatedActor.class),
                eq(AccessAssignmentStatus.ACTIVE),
                eq(0),
                eq(20)
        )).thenReturn(PageResult.of(List.of(activeAssignment()), 0, 20, 1));

        mockMvc.perform(get("/api/v1/access-assignments")
                        .param("status", "ACTIVE")
                        .with(jwt().jwt(token -> token.subject("target-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].assignmentId")
                        .value(ASSIGNMENT_ID.toString()))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"));

        verify(assignmentService).find(
                new AuthenticatedActor("target-100", Set.of("ACCESS_REQUESTER")),
                AccessAssignmentStatus.ACTIVE,
                0,
                20
        );
    }

    @Test
    void rejectsRevocationWithoutAdministrativeRole() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/access-assignments/{assignmentId}/revocations",
                        ASSIGNMENT_ID
                )
                        .with(jwt().jwt(token -> token.subject("target-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"No longer needed"}
                                """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(assignmentService);
    }

    @Test
    void passesAdministratorIdentityToRevocationService() throws Exception {
        AccessAssignment revoked = revokedAssignment();
        when(assignmentService.revoke(
                eq(ASSIGNMENT_ID),
                any(AuthenticatedActor.class),
                eq("Employment ended")
        )).thenReturn(revoked);

        mockMvc.perform(post(
                        "/api/v1/access-assignments/{assignmentId}/revocations",
                        ASSIGNMENT_ID
                )
                        .with(jwt().jwt(token -> token.subject("admin-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Employment ended"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"))
                .andExpect(jsonPath("$.revokedBy").value("admin-100"));

        verify(assignmentService).revoke(
                ASSIGNMENT_ID,
                new AuthenticatedActor("admin-100", Set.of("ACCESS_ADMIN")),
                "Employment ended"
        );
    }

    @Test
    void rejectsBlankRevocationReason() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/access-assignments/{assignmentId}/revocations",
                        ASSIGNMENT_ID
                )
                        .with(jwt().jwt(token -> token.subject("admin-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"  "}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(assignmentService);
    }

    private static AccessAssignment activeAssignment() {
        return new AccessAssignment(
                ASSIGNMENT_ID,
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                "correlation-100",
                "requester-100",
                "target-100",
                "PAYMENTS_CORE",
                "PAYMENT_VIEWER",
                Instant.parse("2026-11-28T20:00:00Z"),
                "POLICY_ENGINE",
                Instant.parse("2026-11-28T20:00:00Z"),
                Instant.parse("2026-12-28T20:00:00Z"),
                AccessAssignmentStatus.ACTIVE,
                null,
                null,
                null
        );
    }

    private static AccessAssignment revokedAssignment() {
        AccessAssignment active = activeAssignment();
        return new AccessAssignment(
                active.assignmentId(),
                active.requestId(),
                active.correlationId(),
                active.requesterId(),
                active.targetUserId(),
                active.targetApplication(),
                active.entitlement(),
                active.grantedAt(),
                active.grantedBy(),
                active.validFrom(),
                active.validUntil(),
                AccessAssignmentStatus.REVOKED,
                Instant.parse("2026-11-28T21:00:00Z"),
                "admin-100",
                "Employment ended"
        );
    }
}
