--liquibase formatted sql

--changeset serebriakov:006-create-access-assignments
CREATE TABLE access_assignments
(
    assignment_id      UUID PRIMARY KEY,
    request_id         UUID                     NOT NULL
        REFERENCES access_requests (request_id),
    correlation_id     VARCHAR(128)             NOT NULL,
    requester_id       VARCHAR(255)             NOT NULL,
    target_user_id     VARCHAR(255)             NOT NULL,
    target_application VARCHAR(100)             NOT NULL,
    entitlement        VARCHAR(100)             NOT NULL,
    granted_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    granted_by         VARCHAR(255)             NOT NULL,
    valid_from         TIMESTAMP WITH TIME ZONE NOT NULL,
    valid_until        TIMESTAMP WITH TIME ZONE NOT NULL,
    status             VARCHAR(16)              NOT NULL
        CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED')),
    revoked_at         TIMESTAMP WITH TIME ZONE,
    revoked_by         VARCHAR(255),
    revocation_reason  VARCHAR(500),
    CONSTRAINT uq_access_assignment_request UNIQUE (request_id),
    CONSTRAINT chk_access_assignment_validity
        CHECK (valid_until > valid_from),
    CONSTRAINT chk_access_assignment_revocation
        CHECK (
            (status = 'REVOKED'
                AND revoked_at IS NOT NULL
                AND revoked_by IS NOT NULL
                AND revocation_reason IS NOT NULL)
            OR
            (status <> 'REVOKED'
                AND revoked_at IS NULL
                AND revoked_by IS NULL
                AND revocation_reason IS NULL)
        )
);

CREATE INDEX idx_access_assignments_target_status
    ON access_assignments
        (target_user_id, status, valid_until, assignment_id);

CREATE INDEX idx_access_assignments_requester_status
    ON access_assignments
        (requester_id, status, granted_at DESC, assignment_id DESC);

CREATE INDEX idx_access_assignments_active_expiration
    ON access_assignments (valid_until, assignment_id)
    WHERE status = 'ACTIVE';

--rollback DROP TABLE access_assignments;
