package dev.serebriakov.fintech.access.application;

import java.util.UUID;

public final class AccessAssignmentNotFoundException extends RuntimeException {

    public AccessAssignmentNotFoundException(UUID assignmentId) {
        super("Access assignment %s was not found".formatted(assignmentId));
    }
}
