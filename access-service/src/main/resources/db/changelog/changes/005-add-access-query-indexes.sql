--liquibase formatted sql

--changeset serebriakov:005-add-access-query-indexes
CREATE INDEX idx_access_requests_requester_status_created
    ON access_requests (requester_id, status, created_at DESC, request_id DESC);

CREATE INDEX idx_access_requests_requester_created
    ON access_requests (requester_id, created_at DESC, request_id DESC);

CREATE INDEX idx_access_requests_pending_created
    ON access_requests (created_at, request_id)
    WHERE status = 'PENDING';

CREATE INDEX idx_required_approvals_role_request
    ON access_request_policy_required_approvals (approval_role, request_id);

--rollback DROP INDEX idx_required_approvals_role_request;
--rollback DROP INDEX idx_access_requests_pending_created;
--rollback DROP INDEX idx_access_requests_requester_created;
--rollback DROP INDEX idx_access_requests_requester_status_created;
