package dev.serebriakov.fintech.audit;

import dev.serebriakov.fintech.audit.application.AuditEventFilter;
import dev.serebriakov.fintech.audit.application.AuditIntegrityResult;
import dev.serebriakov.fintech.audit.application.AuditIntegrityService;
import dev.serebriakov.fintech.audit.application.AuditIntegrityStatus;
import dev.serebriakov.fintech.audit.application.AuditQueryService;
import dev.serebriakov.fintech.audit.application.PageResult;
import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;
import dev.serebriakov.fintech.audit.ingestion.AuditEventIngestionService;
import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@Import(TestcontainersConfiguration.class)
class AuditQueryIntegrationTest {

    private static final UUID FIRST_EVENT_ID = UUID.fromString(
            "71111111-1111-1111-1111-111111111111"
    );
    private static final UUID SECOND_EVENT_ID = UUID.fromString(
            "72222222-2222-2222-2222-222222222222"
    );

    @Autowired
    private AuditEventIngestionService ingestionService;

    @Autowired
    private AuditQueryService queryService;

    @Autowired
    private AuditIntegrityService integrityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void searchesStoredEventsAndExposesIntegrityMetadata() {
        ingestionService.ingest(event(
                FIRST_EVENT_ID,
                Instant.parse("2026-11-29T08:00:00Z"),
                "ACCESS_GRANTED",
                "ACTIVE"
        ));
        ingestionService.ingest(event(
                SECOND_EVENT_ID,
                Instant.parse("2026-11-29T09:00:00Z"),
                "ACCESS_REVOKED",
                "REVOKED"
        ));

        PageResult<StoredAuditEvent> result = queryService.search(
                new AuditEventFilter(
                        "correlation-query-900",
                        "access-service",
                        "audited-user-900",
                        null,
                        "ACCESS_ASSIGNMENT",
                        "assignment-900",
                        null,
                        Instant.parse("2026-11-29T07:00:00Z"),
                        Instant.parse("2026-11-29T09:15:00Z")
                ),
                0,
                20
        );

        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.items()).extracting(StoredAuditEvent::eventId)
                .containsExactly(SECOND_EVENT_ID, FIRST_EVENT_ID);
        assertThat(result.items()).allSatisfy(event -> {
            assertThat(event.sequenceNumber()).isPositive();
            assertThat(event.previousHash()).hasSize(64);
            assertThat(event.eventHash()).hasSize(64);
        });
        assertThat(queryService.get(FIRST_EVENT_ID).action())
                .isEqualTo("ACCESS_GRANTED");
    }

    @Test
    void verifiesCompleteHashChain() {
        ingestionService.ingest(event(
                UUID.fromString("73333333-3333-3333-3333-333333333333"),
                Instant.parse("2026-11-29T09:30:00Z"),
                "ACCESS_EXPIRED",
                "EXPIRED"
        ));

        AuditIntegrityResult result = integrityService.verify();

        assertThat(result.status()).isEqualTo(AuditIntegrityStatus.VALID);
        assertThat(result.checkedEvents()).isPositive();
        assertThat(result.chainHeadSequence()).isEqualTo(result.checkedEvents());
        assertThat(result.chainHeadHash()).hasSize(64);
    }

    @Test
    void detectsPayloadTamperingEvenWhenDatabaseGuardIsBypassed() {
        UUID eventId = UUID.fromString(
                "74444444-4444-4444-4444-444444444444"
        );
        ingestionService.ingest(event(
                eventId,
                Instant.parse("2026-11-29T09:45:00Z"),
                "ACCESS_GRANTED",
                "ACTIVE"
        ));

        disableMutationGuard();
        try {
            jdbcTemplate.update(
                    "UPDATE audit_events SET outcome = ? WHERE event_id = ?",
                    "ALTERED",
                    eventId
            );

            AuditIntegrityResult result = integrityService.verify();

            assertThat(result.status()).isEqualTo(AuditIntegrityStatus.BROKEN);
            assertThat(result.failureReason()).isEqualTo("EVENT_HASH_MISMATCH");
        } finally {
            jdbcTemplate.update(
                    "UPDATE audit_events SET outcome = ? WHERE event_id = ?",
                    "ACTIVE",
                    eventId
            );
            enableMutationGuard();
        }

        assertThat(integrityService.verify().status())
                .isEqualTo(AuditIntegrityStatus.VALID);
    }

    @Test
    void serializesConcurrentAppendsWithoutForkingChain() {
        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            CompletableFuture<?>[] writes = IntStream.range(0, 8)
                    .mapToObj(index -> CompletableFuture.runAsync(
                            () -> ingestionService.ingest(new AuditEvent(
                                    UUID.fromString(
                                            "75%06d-5555-5555-5555-555555555555"
                                                    .formatted(index)
                                    ),
                                    1,
                                    Instant.parse("2026-11-29T10:00:00Z")
                                            .plusSeconds(index),
                                    "correlation-concurrent-900",
                                    "access-service",
                                    "concurrent-user-900",
                                    "ACCESS_GRANTED",
                                    "ACCESS_ASSIGNMENT",
                                    "assignment-" + index,
                                    "ACTIVE"
                            )),
                            executor
                    ))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(writes).join();
        }

        PageResult<StoredAuditEvent> result = queryService.search(
                new AuditEventFilter(
                        "correlation-concurrent-900",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                ),
                0,
                20
        );
        assertThat(result.totalElements()).isEqualTo(8);
        assertThat(integrityService.verify().status())
                .isEqualTo(AuditIntegrityStatus.VALID);
    }

    private void disableMutationGuard() {
        jdbcTemplate.execute(
                "ALTER TABLE audit_events "
                        + "DISABLE TRIGGER audit_events_no_update_or_delete"
        );
    }

    private void enableMutationGuard() {
        jdbcTemplate.execute(
                "ALTER TABLE audit_events "
                        + "ENABLE TRIGGER audit_events_no_update_or_delete"
        );
    }

    private static AuditEvent event(
            UUID eventId,
            Instant occurredAt,
            String action,
            String outcome
    ) {
        return new AuditEvent(
                eventId,
                1,
                occurredAt,
                "correlation-query-900",
                "access-service",
                "audited-user-900",
                action,
                "ACCESS_ASSIGNMENT",
                "assignment-900",
                outcome
        );
    }
}
