--liquibase formatted sql

--changeset serebriakov:002-add-policy-decisions
ALTER TABLE access_requests
    ADD COLUMN target_user_id VARCHAR(255),
    ADD COLUMN target_application VARCHAR(100),
    ADD COLUMN requested_entitlement VARCHAR(100),
    ADD COLUMN requested_duration_days INTEGER,
    ADD COLUMN policy_decision VARCHAR(32),
    ADD COLUMN policy_risk_level VARCHAR(32),
    ADD COLUMN policy_version VARCHAR(64),
    ADD COLUMN policy_maximum_duration_days INTEGER;

UPDATE access_requests
SET target_user_id = resource_id,
    target_application = resource_type,
    requested_entitlement = requested_action,
    requested_duration_days = 30;

ALTER TABLE access_requests
    ALTER COLUMN target_user_id SET NOT NULL,
    ALTER COLUMN target_application SET NOT NULL,
    ALTER COLUMN requested_entitlement SET NOT NULL,
    ALTER COLUMN requested_duration_days SET NOT NULL,
    ADD CONSTRAINT chk_access_request_duration
        CHECK (requested_duration_days BETWEEN 1 AND 365),
    ADD CONSTRAINT chk_access_request_policy_decision
        CHECK (policy_decision IN ('ALLOW', 'DENY', 'REQUIRES_APPROVAL')),
    ADD CONSTRAINT chk_access_request_policy_risk
        CHECK (policy_risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL'));

DROP INDEX idx_access_requests_resource;

ALTER TABLE access_requests
    DROP COLUMN requested_action,
    DROP COLUMN resource_type,
    DROP COLUMN resource_id;

CREATE INDEX idx_access_requests_target
    ON access_requests (target_user_id, target_application, requested_entitlement);

CREATE TABLE access_request_policy_reason_codes
(
    request_id      UUID         NOT NULL REFERENCES access_requests (request_id) ON DELETE CASCADE,
    sequence_number INTEGER      NOT NULL,
    reason_code     VARCHAR(100) NOT NULL,
    PRIMARY KEY (request_id, sequence_number)
);

CREATE TABLE access_request_policy_matched_rules
(
    request_id      UUID         NOT NULL REFERENCES access_requests (request_id) ON DELETE CASCADE,
    sequence_number INTEGER      NOT NULL,
    rule_id         VARCHAR(100) NOT NULL,
    PRIMARY KEY (request_id, sequence_number)
);

CREATE TABLE access_request_policy_required_approvals
(
    request_id      UUID         NOT NULL REFERENCES access_requests (request_id) ON DELETE CASCADE,
    sequence_number INTEGER      NOT NULL,
    approval_role   VARCHAR(100) NOT NULL,
    PRIMARY KEY (request_id, sequence_number)
);

--rollback DROP TABLE access_request_policy_required_approvals;
--rollback DROP TABLE access_request_policy_matched_rules;
--rollback DROP TABLE access_request_policy_reason_codes;
--rollback DROP INDEX idx_access_requests_target;
--rollback ALTER TABLE access_requests ADD COLUMN requested_action VARCHAR(100), ADD COLUMN resource_type VARCHAR(100), ADD COLUMN resource_id VARCHAR(255);
--rollback UPDATE access_requests SET requested_action = requested_entitlement, resource_type = target_application, resource_id = target_user_id;
--rollback ALTER TABLE access_requests ALTER COLUMN requested_action SET NOT NULL, ALTER COLUMN resource_type SET NOT NULL, ALTER COLUMN resource_id SET NOT NULL;
--rollback CREATE INDEX idx_access_requests_resource ON access_requests (resource_type, resource_id);
--rollback ALTER TABLE access_requests DROP CONSTRAINT chk_access_request_duration, DROP CONSTRAINT chk_access_request_policy_decision, DROP CONSTRAINT chk_access_request_policy_risk;
--rollback ALTER TABLE access_requests DROP COLUMN target_user_id, DROP COLUMN target_application, DROP COLUMN requested_entitlement, DROP COLUMN requested_duration_days, DROP COLUMN policy_decision, DROP COLUMN policy_risk_level, DROP COLUMN policy_version, DROP COLUMN policy_maximum_duration_days;
