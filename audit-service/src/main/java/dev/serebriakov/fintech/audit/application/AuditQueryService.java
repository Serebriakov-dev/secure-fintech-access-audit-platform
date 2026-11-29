package dev.serebriakov.fintech.audit.application;

import dev.serebriakov.fintech.audit.application.port.out.AuditQueryRepository;
import dev.serebriakov.fintech.audit.domain.StoredAuditEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AuditQueryService {

    private final AuditQueryRepository repository;

    public AuditQueryService(AuditQueryRepository repository) {
        this.repository = repository;
    }

    public StoredAuditEvent get(UUID eventId) {
        return repository.findById(eventId)
                .orElseThrow(() -> new AuditEventNotFoundException(eventId));
    }

    public PageResult<StoredAuditEvent> search(
            AuditEventFilter filter,
            int page,
            int size
    ) {
        return repository.search(filter, page, size);
    }
}
