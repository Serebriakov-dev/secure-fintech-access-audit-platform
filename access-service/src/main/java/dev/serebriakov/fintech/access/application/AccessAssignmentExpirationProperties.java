package dev.serebriakov.fintech.access.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.access.assignment-expiration")
public record AccessAssignmentExpirationProperties(int batchSize) {

    public AccessAssignmentExpirationProperties {
        if (batchSize < 1 || batchSize > 1000) {
            throw new IllegalArgumentException(
                    "batch-size must be between 1 and 1000"
            );
        }
    }
}
