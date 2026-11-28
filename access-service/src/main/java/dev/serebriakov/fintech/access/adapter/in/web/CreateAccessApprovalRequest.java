package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.domain.ApprovalDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccessApprovalRequest(
        @NotBlank
        @Pattern(regexp = "MANAGER|APPLICATION_OWNER|SECURITY_OFFICER")
        String approvalRole,

        @NotNull
        ApprovalDecision decision,

        @Size(max = 500)
        String comment
) {
}
