package dev.serebriakov.fintech.access.application;

import java.util.UUID;

public class AccessRequestNotFoundException extends RuntimeException {

    public AccessRequestNotFoundException(UUID requestId) {
        super("Access request %s was not found".formatted(requestId));
    }
}
