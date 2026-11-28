package dev.serebriakov.fintech.access.adapter.in.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RevokeAccessAssignmentRequest(
        @NotBlank
        @Size(max = 500)
        String reason
) {
}
