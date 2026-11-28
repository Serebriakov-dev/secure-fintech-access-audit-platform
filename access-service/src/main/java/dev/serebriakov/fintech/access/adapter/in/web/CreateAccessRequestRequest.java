package dev.serebriakov.fintech.access.adapter.in.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record CreateAccessRequestRequest(
        @NotBlank
        @Size(max = 128)
        String correlationId,

        @NotBlank
        @Size(max = 255)
        String targetUserId,

        @NotBlank
        @Size(max = 100)
        String targetApplication,

        @NotBlank
        @Size(max = 100)
        String requestedEntitlement,

        @Min(1)
        @Max(365)
        int requestedDurationDays
) {
}
