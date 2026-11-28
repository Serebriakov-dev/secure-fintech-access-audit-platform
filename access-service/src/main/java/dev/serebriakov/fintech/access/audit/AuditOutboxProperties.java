package dev.serebriakov.fintech.access.audit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("app.audit.outbox")
public record AuditOutboxProperties(
        int batchSize,
        Duration lockTimeout,
        Duration sendTimeout,
        int maxAttempts,
        Duration initialRetryDelay,
        Duration maxRetryDelay,
        Duration retention,
        int cleanupBatchSize
) {
    public AuditOutboxProperties {
        requirePositive(batchSize, "batch-size");
        requirePositive(lockTimeout, "lock-timeout");
        requirePositive(sendTimeout, "send-timeout");
        requirePositive(maxAttempts, "max-attempts");
        requirePositive(initialRetryDelay, "initial-retry-delay");
        requirePositive(maxRetryDelay, "max-retry-delay");
        requirePositive(retention, "retention");
        requirePositive(cleanupBatchSize, "cleanup-batch-size");

        if (initialRetryDelay.compareTo(maxRetryDelay) > 0) {
            throw new IllegalArgumentException(
                    "initial-retry-delay must not exceed max-retry-delay"
            );
        }

        Duration minimumLockTimeout;
        try {
            minimumLockTimeout = sendTimeout.multipliedBy(batchSize);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    "batch-size and send-timeout produce an invalid lock duration",
                    exception
            );
        }
        if (lockTimeout.compareTo(minimumLockTimeout) < 0) {
            throw new IllegalArgumentException(
                    "lock-timeout must cover batch-size multiplied by send-timeout"
            );
        }
    }

    private static void requirePositive(int value, String property) {
        if (value < 1) {
            throw new IllegalArgumentException(property + " must be positive");
        }
    }

    private static void requirePositive(Duration value, String property) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(property + " must be positive");
        }
    }
}
