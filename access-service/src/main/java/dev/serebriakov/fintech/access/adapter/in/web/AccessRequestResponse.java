package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.domain.AccessRequest;
import dev.serebriakov.fintech.access.domain.AccessRequestStatus;
import dev.serebriakov.fintech.access.domain.PolicyDecision;

import java.time.Instant;
import java.util.UUID;

public record AccessRequestResponse(
        UUID requestId,
        Instant createdAt,
        String correlationId,
        String requesterId,
        String targetUserId,
        String targetApplication,
        String requestedEntitlement,
        int requestedDurationDays,
        AccessRequestStatus status,
        PolicyDecision policyDecision
) {
    static AccessRequestResponse from(AccessRequest request) {
        return new AccessRequestResponse(
                request.requestId(), request.createdAt(),
                request.correlationId(), request.requesterId(),
                request.targetUserId(), request.targetApplication(),
                request.requestedEntitlement(), request.requestedDurationDays(),
                request.status(), request.policyDecision()
        );
    }
}
