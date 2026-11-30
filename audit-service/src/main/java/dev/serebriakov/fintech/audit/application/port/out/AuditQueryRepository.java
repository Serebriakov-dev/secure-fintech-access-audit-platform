package dev.serebriakov.fintech.audit.application.port.out;

import dev.serebriakov.fintech.audit.application.AuditEventFilter;
import dev.serebriakov.fintech.audit.application.PageResult;
import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditQueryRepository {

    Optional<StoredAuditEvent> findById(UUID eventId);

    PageResult<StoredAuditEvent> search(
            AuditEventFilter filter,
            int page,
            int size
    );

    List<AuditIntegrityEntry> loadIntegrityEntries();

    AuditChainHead loadChainHead();
}
