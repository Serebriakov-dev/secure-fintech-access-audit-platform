package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessApprovalResult;
import dev.serebriakov.fintech.access.application.AccessApprovalService;
import dev.serebriakov.fintech.access.application.SubmitAccessApprovalCommand;
import dev.serebriakov.fintech.access.security.AuthenticatedActor;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/access-requests/{requestId}/approvals")
public class AccessApprovalController {

    private final AccessApprovalService accessApprovalService;

    public AccessApprovalController(AccessApprovalService accessApprovalService) {
        this.accessApprovalService = accessApprovalService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccessApprovalResponse decide(
            @PathVariable UUID requestId,
            JwtAuthenticationToken authentication,
            @Valid @RequestBody CreateAccessApprovalRequest request
    ) {
        AuthenticatedActor actor = AuthenticatedActor.from(authentication);
        AccessApprovalResult result = accessApprovalService.decide(
                requestId,
                actor.actorId(),
                actor.roles(),
                new SubmitAccessApprovalCommand(
                        request.approvalRole(),
                        request.decision(),
                        request.comment()
                )
        );
        return AccessApprovalResponse.from(result);
    }
}
