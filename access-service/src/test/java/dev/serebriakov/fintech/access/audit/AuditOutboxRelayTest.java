package dev.serebriakov.fintech.access.audit;

import dev.serebriakov.fintech.events.audit.AuditEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.SendResult;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditOutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-11-28T18:00:00Z");
    private static final UUID WORKER_ID = UUID.fromString(
            "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    );

    @Mock
    private AuditOutboxStore outboxStore;

    @Mock
    private KafkaAuditEventPublisher eventPublisher;

    private AuditOutboxRelay relay;

    @BeforeEach
    void setUp() {
        relay = new AuditOutboxRelay(
                outboxStore,
                eventPublisher,
                properties(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                WORKER_ID
        );
    }

    @Test
    void marksEventPublishedAfterKafkaAcknowledgement() throws Exception {
        OutboxAuditEvent outboxEvent = new OutboxAuditEvent(event(), 1);
        when(outboxStore.claimBatch(
                WORKER_ID,
                NOW,
                NOW.minusSeconds(30),
                25
        )).thenReturn(List.of(outboxEvent));
        when(eventPublisher.publish(outboxEvent.event()))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(outboxStore.markPublished(
                outboxEvent.event().eventId(),
                WORKER_ID,
                NOW
        )).thenReturn(true);

        relay.relayPendingEvents();

        verify(eventPublisher).publish(outboxEvent.event());
        verify(outboxStore).markPublished(
                outboxEvent.event().eventId(),
                WORKER_ID,
                NOW
        );
        verify(outboxStore, never()).reschedule(any(), any(), any(), any());
    }

    @Test
    void reschedulesFailedPublicationWithExponentialBackoff() {
        OutboxAuditEvent outboxEvent = new OutboxAuditEvent(event(), 3);
        when(outboxStore.claimBatch(any(), any(), any(), anyInt()))
                .thenReturn(List.of(outboxEvent));
        CompletableFuture<SendResult<String, AuditEvent>> failed =
                new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("Kafka unavailable"));
        when(eventPublisher.publish(outboxEvent.event())).thenReturn(failed);
        when(outboxStore.reschedule(any(), any(), any(), any())).thenReturn(true);

        relay.relayPendingEvents();

        ArgumentCaptor<Instant> availableAt = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
        verify(outboxStore).reschedule(
                eq(outboxEvent.event().eventId()),
                eq(WORKER_ID),
                availableAt.capture(),
                error.capture()
        );
        assertThat(availableAt.getValue()).isEqualTo(NOW.plusSeconds(4));
        assertThat(error.getValue()).contains("Kafka unavailable");
        verify(outboxStore, never()).markPublished(any(), any(), any());
    }

    @Test
    void movesEventToFailedAfterMaximumAttempts() {
        OutboxAuditEvent outboxEvent = new OutboxAuditEvent(event(), 5);
        when(outboxStore.claimBatch(any(), any(), any(), anyInt()))
                .thenReturn(List.of(outboxEvent));
        CompletableFuture<SendResult<String, AuditEvent>> failed =
                new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("Kafka unavailable"));
        when(eventPublisher.publish(outboxEvent.event())).thenReturn(failed);
        when(outboxStore.markFailed(any(), any(), any())).thenReturn(true);

        relay.relayPendingEvents();

        verify(outboxStore).markFailed(
                eq(outboxEvent.event().eventId()),
                eq(WORKER_ID),
                any(String.class)
        );
        verify(outboxStore, never()).reschedule(any(), any(), any(), any());
    }

    @Test
    void doesNotCallKafkaWhenOutboxIsEmpty() {
        when(outboxStore.claimBatch(any(), any(), any(), anyInt()))
                .thenReturn(List.of());

        relay.relayPendingEvents();

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void deletesPublishedEventsAfterRetentionPeriod() {
        when(outboxStore.deletePublishedBefore(
                NOW.minus(Duration.ofDays(7)),
                500
        )).thenReturn(3);

        relay.cleanupPublishedEvents();

        verify(outboxStore).deletePublishedBefore(
                NOW.minus(Duration.ofDays(7)),
                500
        );
    }

    private static AuditOutboxProperties properties() {
        return new AuditOutboxProperties(
                25,
                Duration.ofSeconds(30),
                Duration.ofSeconds(1),
                5,
                Duration.ofSeconds(1),
                Duration.ofMinutes(5),
                Duration.ofDays(7),
                500
        );
    }

    private static AuditEvent event() {
        return new AuditEvent(
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                1,
                Instant.parse("2026-11-28T17:59:00Z"),
                "correlation-100",
                "access-service",
                "requester-100",
                "ACCESS_REQUEST_CREATED",
                "ACCESS_REQUEST",
                "22222222-2222-2222-2222-222222222222",
                "REQUIRES_APPROVAL"
        );
    }
}
