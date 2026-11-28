package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessRequestDetails;

import java.util.List;

public record AccessRequestDetailsResponse(
        AccessRequestResponse request,
        List<ApprovalHistoryItemResponse> approvals
) {
    static AccessRequestDetailsResponse from(AccessRequestDetails details) {
        return new AccessRequestDetailsResponse(
                AccessRequestResponse.from(details.request()),
                details.approvals().stream()
                        .map(ApprovalHistoryItemResponse::from)
                        .toList()
        );
    }
}
