--liquibase formatted sql

--changeset serebriakov:003-create-access-request-approvals
CREATE TABLE access_request_approvals
(
    approval_id  UUID PRIMARY KEY,
    request_id   UUID         NOT NULL REFERENCES access_requests (request_id) ON DELETE CASCADE,
    decided_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    approver_id  VARCHAR(255) NOT NULL,
    approval_role VARCHAR(100) NOT NULL
        CHECK (approval_role IN ('MANAGER', 'APPLICATION_OWNER', 'SECURITY_OFFICER')),
    decision     VARCHAR(16)  NOT NULL
        CHECK (decision IN ('APPROVE', 'REJECT')),
    comment      VARCHAR(500),
    CONSTRAINT uq_access_request_approval_role UNIQUE (request_id, approval_role),
    CONSTRAINT uq_access_request_approval_actor UNIQUE (request_id, approver_id)
);

CREATE INDEX idx_access_request_approvals_approver
    ON access_request_approvals (approver_id, decided_at);

--rollback DROP TABLE access_request_approvals;
