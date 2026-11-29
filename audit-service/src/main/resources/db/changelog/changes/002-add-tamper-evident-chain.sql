--liquibase formatted sql

--changeset serebriakov:004-add-pgcrypto
CREATE EXTENSION IF NOT EXISTS pgcrypto;

--changeset serebriakov:005-create-audit-hash-function splitStatements:false
CREATE FUNCTION calculate_audit_event_hash(
    p_sequence_number BIGINT,
    p_previous_hash TEXT,
    p_event_id UUID,
    p_schema_version INTEGER,
    p_occurred_at TIMESTAMP WITH TIME ZONE,
    p_received_at TIMESTAMP WITH TIME ZONE,
    p_correlation_id VARCHAR,
    p_source_service VARCHAR,
    p_actor_id VARCHAR,
    p_action VARCHAR,
    p_resource_type VARCHAR,
    p_resource_id VARCHAR,
    p_outcome VARCHAR
)
    RETURNS CHAR(64)
    LANGUAGE sql
    IMMUTABLE
    PARALLEL SAFE
AS $$
SELECT encode(
    digest(
        convert_to(
            jsonb_build_array(
                p_sequence_number,
                p_previous_hash,
                p_event_id,
                p_schema_version,
                floor(extract(epoch FROM p_occurred_at) * 1000000)::BIGINT,
                floor(extract(epoch FROM p_received_at) * 1000000)::BIGINT,
                p_correlation_id,
                p_source_service,
                p_actor_id,
                p_action,
                p_resource_type,
                p_resource_id,
                p_outcome
            )::TEXT,
            'UTF8'
        ),
        'sha256'
    ),
    'hex'
)::CHAR(64);
$$;

--rollback DROP FUNCTION calculate_audit_event_hash(BIGINT, TEXT, UUID, INTEGER, TIMESTAMP WITH TIME ZONE, TIMESTAMP WITH TIME ZONE, VARCHAR, VARCHAR, VARCHAR, VARCHAR, VARCHAR, VARCHAR, VARCHAR);

--changeset serebriakov:006-add-audit-chain-columns
ALTER TABLE audit_events
    ADD COLUMN sequence_number BIGINT,
    ADD COLUMN previous_hash CHAR(64),
    ADD COLUMN event_hash CHAR(64);

--rollback ALTER TABLE audit_events DROP COLUMN event_hash, DROP COLUMN previous_hash, DROP COLUMN sequence_number;

--changeset serebriakov:007-backfill-audit-chain splitStatements:false
DO $$
DECLARE
    current_event RECORD;
    current_sequence BIGINT := 0;
    current_previous_hash TEXT := repeat('0', 64);
    current_hash CHAR(64);
BEGIN
    EXECUTE 'ALTER TABLE audit_events '
        || 'DISABLE TRIGGER audit_events_no_update_or_delete';

    FOR current_event IN
        SELECT *
        FROM audit_events
        ORDER BY occurred_at, received_at, event_id
    LOOP
        current_sequence := current_sequence + 1;
        current_hash := calculate_audit_event_hash(
            current_sequence,
            current_previous_hash,
            current_event.event_id,
            current_event.schema_version,
            current_event.occurred_at,
            current_event.received_at,
            current_event.correlation_id,
            current_event.source_service,
            current_event.actor_id,
            current_event.action,
            current_event.resource_type,
            current_event.resource_id,
            current_event.outcome
        );

        UPDATE audit_events
        SET sequence_number = current_sequence,
            previous_hash = current_previous_hash,
            event_hash = current_hash
        WHERE event_id = current_event.event_id;

        current_previous_hash := current_hash;
    END LOOP;

    EXECUTE 'ALTER TABLE audit_events '
        || 'ENABLE TRIGGER audit_events_no_update_or_delete';
END;
$$;

--changeset serebriakov:008-enforce-audit-chain
ALTER TABLE audit_events
    ALTER COLUMN sequence_number SET NOT NULL,
    ALTER COLUMN previous_hash SET NOT NULL,
    ALTER COLUMN event_hash SET NOT NULL,
    ADD CONSTRAINT uq_audit_events_sequence UNIQUE (sequence_number),
    ADD CONSTRAINT chk_audit_events_sequence_positive
        CHECK (sequence_number > 0),
    ADD CONSTRAINT chk_audit_events_previous_hash_length
        CHECK (length(previous_hash) = 64),
    ADD CONSTRAINT chk_audit_events_hash_length
        CHECK (length(event_hash) = 64);

CREATE TABLE audit_chain_state
(
    chain_id      SMALLINT PRIMARY KEY CHECK (chain_id = 1),
    last_sequence BIGINT   NOT NULL CHECK (last_sequence >= 0),
    last_hash     CHAR(64) NOT NULL CHECK (length(last_hash) = 64)
);

INSERT INTO audit_chain_state (chain_id, last_sequence, last_hash)
SELECT
    1,
    COALESCE(MAX(sequence_number), 0),
    COALESCE(
        (SELECT event_hash
         FROM audit_events
         ORDER BY sequence_number DESC
         LIMIT 1),
        repeat('0', 64)
    )
FROM audit_events;

CREATE INDEX idx_audit_events_actor_occurred
    ON audit_events (actor_id, occurred_at DESC, sequence_number DESC);

CREATE INDEX idx_audit_events_action_occurred
    ON audit_events (action, occurred_at DESC, sequence_number DESC);

CREATE INDEX idx_audit_events_resource_occurred
    ON audit_events
        (resource_type, resource_id, occurred_at DESC, sequence_number DESC);

CREATE INDEX idx_audit_events_outcome_occurred
    ON audit_events (outcome, occurred_at DESC, sequence_number DESC);

--rollback DROP INDEX idx_audit_events_outcome_occurred;
--rollback DROP INDEX idx_audit_events_resource_occurred;
--rollback DROP INDEX idx_audit_events_action_occurred;
--rollback DROP INDEX idx_audit_events_actor_occurred;
--rollback DROP TABLE audit_chain_state;
--rollback ALTER TABLE audit_events DROP CONSTRAINT chk_audit_events_hash_length, DROP CONSTRAINT chk_audit_events_previous_hash_length, DROP CONSTRAINT chk_audit_events_sequence_positive, DROP CONSTRAINT uq_audit_events_sequence;
--rollback ALTER TABLE audit_events ALTER COLUMN event_hash DROP NOT NULL, ALTER COLUMN previous_hash DROP NOT NULL, ALTER COLUMN sequence_number DROP NOT NULL;
