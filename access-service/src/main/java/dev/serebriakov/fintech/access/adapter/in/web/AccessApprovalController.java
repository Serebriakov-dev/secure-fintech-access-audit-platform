package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessApprovalResult;
import dev.serebriakov.fintech.access.application.AccessApprovalService;
import dev.serebriakov.fintech.access.application.SubmitAccessApprovalCommand;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/access-requests/{requestId}/approvals")
public class AccessApprovalController {

    private static final String ROLE_PREFIX = "ROLE_";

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
        AccessApprovalResult result = accessApprovalService.decide(
                requestId,
                authentication.getToken().getSubject(),
                realmRoles(authentication),
                new SubmitAccessApprovalCommand(
                        request.approvalRole(),
                        request.decision(),
                        request.comment()
                )
        );
        return AccessApprovalResponse.from(result);
    }

    private static Set<String> realmRoles(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(ROLE_PREFIX))
                .map(authority -> authority.substring(ROLE_PREFIX.length()))
                .collect(Collectors.toUnmodifiableSet());
    }
}
