package dev.serebriakov.fintech.audit.application;

import dev.serebriakov.fintech.audit.application.port.out.AuditChainHead;
import dev.serebriakov.fintech.audit.application.port.out.AuditIntegrityEntry;
import dev.serebriakov.fintech.audit.application.port.out.AuditQueryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditIntegrityServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");
    private static final String HASH_ONE = "1".repeat(64);
    private static final String HASH_TWO = "2".repeat(64);

    @Mock
    private AuditQueryRepository repository;

    private AuditIntegrityService service;

    @BeforeEach
    void setUp() {
        service = new AuditIntegrityService(
                repository,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void verifiesValidChainAndHead() {
        when(repository.loadIntegrityEntries()).thenReturn(List.of(
                new AuditIntegrityEntry(
                        1,
                        AuditIntegrityService.GENESIS_HASH,
                        HASH_ONE,
                        HASH_ONE
                ),
                new AuditIntegrityEntry(2, HASH_ONE, HASH_TWO, HASH_TWO)
        ));
        when(repository.loadChainHead())
                .thenReturn(new AuditChainHead(2, HASH_TWO));

        AuditIntegrityResult result = service.verify();

        assertThat(result.status()).isEqualTo(AuditIntegrityStatus.VALID);
        assertThat(result.checkedEvents()).isEqualTo(2);
        assertThat(result.firstBrokenSequence()).isNull();
        assertThat(result.verifiedAt()).isEqualTo(NOW);
    }

    @Test
    void detectsChangedEventPayload() {
        when(repository.loadIntegrityEntries()).thenReturn(List.of(
                new AuditIntegrityEntry(
                        1,
                        AuditIntegrityService.GENESIS_HASH,
                        HASH_ONE,
                        HASH_TWO
                )
        ));
        when(repository.loadChainHead())
                .thenReturn(new AuditChainHead(1, HASH_ONE));

        AuditIntegrityResult result = service.verify();

        assertThat(result.status()).isEqualTo(AuditIntegrityStatus.BROKEN);
        assertThat(result.firstBrokenSequence()).isEqualTo(1);
        assertThat(result.failureReason()).isEqualTo("EVENT_HASH_MISMATCH");
        assertThat(result.expectedValue()).isEqualTo(HASH_TWO);
        assertThat(result.storedValue()).isEqualTo(HASH_ONE);
    }

    @Test
    void detectsBrokenPreviousHashLink() {
        when(repository.loadIntegrityEntries()).thenReturn(List.of(
                new AuditIntegrityEntry(
                        1,
                        AuditIntegrityService.GENESIS_HASH,
                        HASH_ONE,
                        HASH_ONE
                ),
                new AuditIntegrityEntry(
                        2,
                        AuditIntegrityService.GENESIS_HASH,
                        HASH_TWO,
                        HASH_TWO
                )
        ));
        when(repository.loadChainHead())
                .thenReturn(new AuditChainHead(2, HASH_TWO));

        AuditIntegrityResult result = service.verify();

        assertThat(result.status()).isEqualTo(AuditIntegrityStatus.BROKEN);
        assertThat(result.firstBrokenSequence()).isEqualTo(2);
        assertThat(result.failureReason())
                .isEqualTo("PREVIOUS_HASH_MISMATCH");
    }

    @Test
    void detectsChainHeadMismatch() {
        when(repository.loadIntegrityEntries()).thenReturn(List.of(
                new AuditIntegrityEntry(
                        1,
                        AuditIntegrityService.GENESIS_HASH,
                        HASH_ONE,
                        HASH_ONE
                )
        ));
        when(repository.loadChainHead())
                .thenReturn(new AuditChainHead(1, HASH_TWO));

        AuditIntegrityResult result = service.verify();

        assertThat(result.status()).isEqualTo(AuditIntegrityStatus.BROKEN);
        assertThat(result.failureReason()).isEqualTo("CHAIN_HEAD_HASH_MISMATCH");
    }
}
