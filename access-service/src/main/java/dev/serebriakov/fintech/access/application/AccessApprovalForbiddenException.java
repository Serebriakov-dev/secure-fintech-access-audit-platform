package dev.serebriakov.fintech.access.application;

public class AccessApprovalForbiddenException extends RuntimeException {

    public AccessApprovalForbiddenException(String message) {
        super(message);
    }
}
