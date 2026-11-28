package dev.serebriakov.fintech.access.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "app.access.assignment-expiration",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class AccessAssignmentExpirationJob {

    private static final Logger LOGGER = LoggerFactory.getLogger(
            AccessAssignmentExpirationJob.class
    );

    private final AccessAssignmentService assignmentService;

    public AccessAssignmentExpirationJob(
            AccessAssignmentService assignmentService
    ) {
        this.assignmentService = assignmentService;
    }

    @Scheduled(
            fixedDelayString = "${app.access.assignment-expiration.poll-interval:30s}",
            initialDelayString = "${app.access.assignment-expiration.poll-interval:30s}"
    )
    public void expireAssignments() {
        int expired = assignmentService.expireDueAssignments();
        if (expired > 0) {
            LOGGER.info("Expired {} access assignments", expired);
        }
    }
}
