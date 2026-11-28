package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessAssignmentService;
import dev.serebriakov.fintech.access.application.PageResult;
import dev.serebriakov.fintech.access.domain.AccessAssignment;
import dev.serebriakov.fintech.access.domain.AccessAssignmentStatus;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/access-assignments")
public class AccessAssignmentController {

    private final AccessAssignmentService assignmentService;

    public AccessAssignmentController(
            AccessAssignmentService assignmentService
    ) {
        this.assignmentService = assignmentService;
    }

    @GetMapping
    public PageResponse<AccessAssignmentResponse> find(
            JwtAuthenticationToken authentication,
            @RequestParam(required = false) AccessAssignmentStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20")
            @Min(1) @Max(100) int size
    ) {
        PageResult<AccessAssignment> result = assignmentService.find(
                AuthenticatedActor.from(authentication),
                status,
                page,
                size
        );
        return PageResponse.from(result, AccessAssignmentResponse::from);
    }

    @GetMapping("/{assignmentId}")
    public AccessAssignmentResponse get(
            @PathVariable UUID assignmentId,
            JwtAuthenticationToken authentication
    ) {
        return AccessAssignmentResponse.from(assignmentService.get(
                assignmentId,
                AuthenticatedActor.from(authentication)
        ));
    }

    @PostMapping("/{assignmentId}/revocations")
    public AccessAssignmentResponse revoke(
            @PathVariable UUID assignmentId,
            JwtAuthenticationToken authentication,
            @Valid @RequestBody RevokeAccessAssignmentRequest request
    ) {
        return AccessAssignmentResponse.from(assignmentService.revoke(
                assignmentId,
                AuthenticatedActor.from(authentication),
                request.reason()
        ));
    }
}
