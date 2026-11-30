package dev.serebriakov.fintech.audit.adapter.in.web;

import dev.serebriakov.fintech.audit.application.AuditEventFilter;
import dev.serebriakov.fintech.audit.application.AuditIntegrityResult;
import dev.serebriakov.fintech.audit.application.AuditIntegrityService;
import dev.serebriakov.fintech.audit.application.AuditIntegrityStatus;
import dev.serebriakov.fintech.audit.application.AuditQueryService;
import dev.serebriakov.fintech.audit.application.PageResult;
import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;
import dev.serebriakov.fintech.audit.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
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

@WebMvcTest(AuditQueryController.class)
@Import(SecurityConfiguration.class)
class AuditQueryControllerSecurityTest {

    private static final UUID EVENT_ID = UUID.fromString(
            "11111111-1111-1111-1111-111111111111"
    );

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditQueryService queryService;

    @MockitoBean
    private AuditIntegrityService integrityService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void rejectsUnauthenticatedAuditQuery() throws Exception {
        mockMvc.perform(get("/api/v1/audit-events"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(queryService);
    }

    @Test
    void rejectsUserWithoutAuditRole() throws Exception {
        mockMvc.perform(get("/api/v1/audit-events")
                        .with(jwt().authorities(new SimpleGrantedAuthority(
                                "ROLE_ACCESS_REQUESTER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(queryService);
    }

    @Test
    void returnsFilteredAuditPageToAuditor() throws Exception {
        when(queryService.search(any(AuditEventFilter.class), eq(0), eq(50)))
                .thenReturn(PageResult.of(List.of(event()), 0, 50, 1));

        mockMvc.perform(get("/api/v1/audit-events")
                        .param("actorId", " user-100 ")
                        .param("action", "ACCESS_GRANTED")
                        .param("occurredFrom", "2026-11-29T08:00:00Z")
                        .with(jwt().authorities(new SimpleGrantedAuthority(
                                "ROLE_AUDITOR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].eventId")
                        .value(EVENT_ID.toString()))
                .andExpect(jsonPath("$.items[0].sequenceNumber").value(1))
                .andExpect(jsonPath("$.totalElements").value(1));

        var filterCaptor = org.mockito.ArgumentCaptor
                .forClass(AuditEventFilter.class);
        verify(queryService).search(filterCaptor.capture(), eq(0), eq(50));
        assertThat(filterCaptor.getValue().actorId()).isEqualTo("user-100");
        assertThat(filterCaptor.getValue().action())
                .isEqualTo("ACCESS_GRANTED");
        assertThat(filterCaptor.getValue().occurredFrom())
                .isEqualTo(Instant.parse("2026-11-29T08:00:00Z"));
    }

    @Test
    void rejectsInvalidTimeRange() throws Exception {
        mockMvc.perform(get("/api/v1/audit-events")
                        .param("occurredFrom", "2026-11-29T10:00:00Z")
                        .param("occurredTo", "2026-11-29T09:00:00Z")
                        .with(jwt().authorities(new SimpleGrantedAuthority(
                                "ROLE_AUDITOR"))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(queryService);
    }

    @Test
    void runsIntegrityVerificationForSecurityOfficer() throws Exception {
        when(integrityService.verify()).thenReturn(new AuditIntegrityResult(
                AuditIntegrityStatus.VALID,
                3,
                null,
                null,
                null,
                null,
                3,
                "3".repeat(64),
                Instant.parse("2026-11-29T10:00:00Z")
        ));

        mockMvc.perform(post("/api/v1/audit-integrity/verifications")
                        .with(jwt().authorities(new SimpleGrantedAuthority(
                                "ROLE_SECURITY_OFFICER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALID"))
                .andExpect(jsonPath("$.checkedEvents").value(3));

        verify(integrityService).verify();
    }

    private static StoredAuditEvent event() {
        return new StoredAuditEvent(
                EVENT_ID,
                1,
                Instant.parse("2026-11-29T09:00:00Z"),
                Instant.parse("2026-11-29T09:00:01Z"),
                "correlation-100",
                "access-service",
                "user-100",
                "ACCESS_GRANTED",
                "ACCESS_ASSIGNMENT",
                "assignment-100",
                "ACTIVE",
                1,
                "0".repeat(64),
                "1".repeat(64)
        );
    }
}
