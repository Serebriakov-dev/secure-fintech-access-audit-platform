package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessApprovalResult;
import dev.serebriakov.fintech.access.application.AccessApprovalService;
import dev.serebriakov.fintech.access.application.AccessApprovalConflictException;
import dev.serebriakov.fintech.access.application.SubmitAccessApprovalCommand;
import dev.serebriakov.fintech.access.domain.AccessApproval;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.ApprovalDecision;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AccessApprovalController.class)
@Import(SecurityConfiguration.class)
class AccessApprovalControllerSecurityTest {

    private static final UUID REQUEST_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );

    private static final String REQUEST_BODY = """
            {
              "approvalRole": "MANAGER",
              "decision": "APPROVE",
              "comment": "Business need confirmed"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessApprovalService accessApprovalService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void rejectsUnauthenticatedApproval() throws Exception {
        mockMvc.perform(post(endpoint())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accessApprovalService);
    }

    @Test
    void rejectsUserWithoutApprovalRole() throws Exception {
        mockMvc.perform(post(endpoint())
                        .with(jwt().jwt(token -> token.subject("requester-100"))
                                .authorities(new SimpleGrantedAuthority(
                                        "ROLE_ACCESS_REQUESTER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accessApprovalService);
    }

    @Test
    void passesAuthenticatedApproverAndRealmRoleToService() throws Exception {
        when(accessApprovalService.decide(any(), any(), any(), any()))
                .thenReturn(result());

        mockMvc.perform(post(endpoint())
                        .with(jwt().jwt(token -> token.subject("manager-100"))
                                .authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approverId").value("manager-100"))
                .andExpect(jsonPath("$.approvalRole").value("MANAGER"))
                .andExpect(jsonPath("$.requestStatus").value("PENDING"))
                .andExpect(jsonPath("$.remainingApprovalRoles[0]")
                        .value("APPLICATION_OWNER"));

        var commandCaptor = org.mockito.ArgumentCaptor
                .forClass(SubmitAccessApprovalCommand.class);
        verify(accessApprovalService).decide(
                org.mockito.ArgumentMatchers.eq(REQUEST_ID),
                org.mockito.ArgumentMatchers.eq("manager-100"),
                org.mockito.ArgumentMatchers.argThat(roles -> roles.contains("MANAGER")),
                commandCaptor.capture()
        );
        assertThat(commandCaptor.getValue().decision())
                .isEqualTo(ApprovalDecision.APPROVE);
    }

    @Test
    void returnsConflictForRepeatedDecision() throws Exception {
        when(accessApprovalService.decide(any(), any(), any(), any()))
                .thenThrow(new AccessApprovalConflictException("Already approved"));

        mockMvc.perform(post(endpoint())
                        .with(jwt().jwt(token -> token.subject("manager-100"))
                                .authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Approval cannot be recorded"));
    }

    private static String endpoint() {
        return "/api/v1/access-requests/%s/approvals".formatted(REQUEST_ID);
    }

    private static AccessApprovalResult result() {
        AccessApproval approval = new AccessApproval(
                UUID.fromString("22222222-2222-2222-2222-222222222222"),
                REQUEST_ID,
                Instant.parse("2026-11-28T14:00:00Z"),
                "manager-100",
                "MANAGER",
                ApprovalDecision.APPROVE,
                "Business need confirmed"
        );
        return new AccessApprovalResult(
                approval,
                AccessRequestStatus.PENDING,
                Set.of("APPLICATION_OWNER")
        );
    }
}
