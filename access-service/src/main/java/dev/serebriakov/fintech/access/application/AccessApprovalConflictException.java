package dev.serebriakov.fintech.access.application;

public class AccessApprovalConflictException extends RuntimeException {

    public AccessApprovalConflictException(String message) {
        super(message);
    }
}
