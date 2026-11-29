package dev.serebriakov.fintech.audit.application;

import dev.serebriakov.fintech.audit.application.port.out.AuditChainHead;
import dev.serebriakov.fintech.audit.application.port.out.AuditIntegrityEntry;
import dev.serebriakov.fintech.audit.application.port.out.AuditQueryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
public class AuditIntegrityService {

    static final String GENESIS_HASH = "0".repeat(64);

    private final AuditQueryRepository repository;
    private final Clock clock;

    public AuditIntegrityService(AuditQueryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AuditIntegrityResult verify() {
        List<AuditIntegrityEntry> entries = repository.loadIntegrityEntries();
        AuditChainHead chainHead = repository.loadChainHead();

        long expectedSequence = 1;
        long checkedEvents = 0;
        String expectedPreviousHash = GENESIS_HASH;

        for (AuditIntegrityEntry entry : entries) {
            if (entry.sequenceNumber() != expectedSequence) {
                return broken(
                        checkedEvents,
                        entry.sequenceNumber(),
                        "SEQUENCE_GAP",
                        Long.toString(expectedSequence),
                        Long.toString(entry.sequenceNumber()),
                        chainHead
                );
            }
            if (!expectedPreviousHash.equals(entry.previousHash())) {
                return broken(
                        checkedEvents + 1,
                        entry.sequenceNumber(),
                        "PREVIOUS_HASH_MISMATCH",
                        expectedPreviousHash,
                        entry.previousHash(),
                        chainHead
                );
            }
            if (!entry.calculatedHash().equals(entry.eventHash())) {
                return broken(
                        checkedEvents + 1,
                        entry.sequenceNumber(),
                        "EVENT_HASH_MISMATCH",
                        entry.calculatedHash(),
                        entry.eventHash(),
                        chainHead
                );
            }

            checkedEvents++;
            expectedSequence++;
            expectedPreviousHash = entry.eventHash();
        }

        long lastSequence = expectedSequence - 1;
        if (chainHead.lastSequence() != lastSequence) {
            return broken(
                    checkedEvents,
                    lastSequence,
                    "CHAIN_HEAD_SEQUENCE_MISMATCH",
                    Long.toString(lastSequence),
                    Long.toString(chainHead.lastSequence()),
                    chainHead
            );
        }
        if (!expectedPreviousHash.equals(chainHead.lastHash())) {
            return broken(
                    checkedEvents,
                    lastSequence,
                    "CHAIN_HEAD_HASH_MISMATCH",
                    expectedPreviousHash,
                    chainHead.lastHash(),
                    chainHead
            );
        }

        return new AuditIntegrityResult(
                AuditIntegrityStatus.VALID,
                checkedEvents,
                null,
                null,
                null,
                null,
                chainHead.lastSequence(),
                chainHead.lastHash(),
                clock.instant()
        );
    }

    private AuditIntegrityResult broken(
            long checkedEvents,
            long brokenSequence,
            String reason,
            String expectedValue,
            String storedValue,
            AuditChainHead chainHead
    ) {
        return new AuditIntegrityResult(
                AuditIntegrityStatus.BROKEN,
                checkedEvents,
                brokenSequence,
                reason,
                expectedValue,
                storedValue,
                chainHead.lastSequence(),
                chainHead.lastHash(),
                clock.instant()
        );
    }
}
