package dev.serebriakov.fintech.audit.adapter.in.web;

import dev.serebriakov.fintech.audit.application.AuditEventFilter;
import dev.serebriakov.fintech.audit.application.AuditIntegrityService;
import dev.serebriakov.fintech.audit.application.AuditQueryService;
import dev.serebriakov.fintech.audit.application.PageResult;
import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@Validated
@RestController
public class AuditQueryController {

    private final AuditQueryService queryService;
    private final AuditIntegrityService integrityService;

    public AuditQueryController(
            AuditQueryService queryService,
            AuditIntegrityService integrityService
    ) {
        this.queryService = queryService;
        this.integrityService = integrityService;
    }

    @GetMapping("/api/v1/audit-events")
    public PageResponse<AuditEventResponse> search(
            @RequestParam(required = false) @Size(max = 128)
            String correlationId,
            @RequestParam(required = false) @Size(max = 100)
            String sourceService,
            @RequestParam(required = false) @Size(max = 255)
            String actorId,
            @RequestParam(required = false) @Size(max = 100)
            String action,
            @RequestParam(required = false) @Size(max = 100)
            String resourceType,
            @RequestParam(required = false) @Size(max = 255)
            String resourceId,
            @RequestParam(required = false) @Size(max = 50)
            String outcome,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant occurredFrom,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            Instant occurredTo,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50")
            @Min(1) @Max(200) int size
    ) {
        AuditEventFilter filter = new AuditEventFilter(
                normalize(correlationId),
                normalize(sourceService),
                normalize(actorId),
                normalize(action),
                normalize(resourceType),
                normalize(resourceId),
                normalize(outcome),
                occurredFrom,
                occurredTo
        );
        PageResult<StoredAuditEvent> result = queryService.search(
                filter,
                page,
                size
        );
        return PageResponse.from(result, AuditEventResponse::from);
    }

    @GetMapping("/api/v1/audit-events/{eventId}")
    public AuditEventResponse get(@PathVariable UUID eventId) {
        return AuditEventResponse.from(queryService.get(eventId));
    }

    @PostMapping("/api/v1/audit-integrity/verifications")
    public AuditIntegrityResponse verifyIntegrity() {
        return AuditIntegrityResponse.from(integrityService.verify());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
