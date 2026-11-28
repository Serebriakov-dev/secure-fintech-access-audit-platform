--liquibase formatted sql

--changeset serebriakov:004-create-audit-event-outbox
CREATE TABLE audit_event_outbox
(
    event_id        UUID PRIMARY KEY,
    schema_version  INTEGER                  NOT NULL,
    occurred_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    correlation_id  VARCHAR(128)             NOT NULL,
    source_service  VARCHAR(100)             NOT NULL,
    actor_id        VARCHAR(255)             NOT NULL,
    action          VARCHAR(100)             NOT NULL,
    resource_type   VARCHAR(100)             NOT NULL,
    resource_id     VARCHAR(255)             NOT NULL,
    outcome         VARCHAR(64)              NOT NULL,
    status          VARCHAR(16)              NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED')),
    attempt_count   INTEGER                  NOT NULL DEFAULT 0
        CHECK (attempt_count >= 0),
    available_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_at       TIMESTAMP WITH TIME ZONE,
    locked_by       UUID,
    published_at    TIMESTAMP WITH TIME ZONE,
    last_error      VARCHAR(1000),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_audit_outbox_processing_lock
        CHECK (
            (status = 'PROCESSING')
                = (locked_at IS NOT NULL AND locked_by IS NOT NULL)
        ),
    CONSTRAINT chk_audit_outbox_published_at
        CHECK ((status = 'PUBLISHED') = (published_at IS NOT NULL))
);

CREATE INDEX idx_audit_outbox_pending
    ON audit_event_outbox (available_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_audit_outbox_processing
    ON audit_event_outbox (locked_at)
    WHERE status = 'PROCESSING';

CREATE INDEX idx_audit_outbox_published
    ON audit_event_outbox (published_at)
    WHERE status = 'PUBLISHED';

CREATE INDEX idx_audit_outbox_failed
    ON audit_event_outbox (created_at)
    WHERE status = 'FAILED';

--rollback DROP TABLE audit_event_outbox;
