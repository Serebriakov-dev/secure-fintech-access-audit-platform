package dev.serebriakov.fintech.access.application;

public final class AccessAssignmentForbiddenException extends RuntimeException {

    public AccessAssignmentForbiddenException(String message) {
        super(message);
    }
}
