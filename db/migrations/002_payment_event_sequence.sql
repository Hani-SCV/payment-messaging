ALTER TABLE payments
    ADD COLUMN event_sequence BIGINT NOT NULL DEFAULT 0 AFTER completed_at;

UPDATE payments p
JOIN (
    SELECT aggregate_id, MAX(aggregate_sequence) AS last_sequence
    FROM outbox_messages
    WHERE aggregate_type = 'PAYMENT'
    GROUP BY aggregate_id
) o ON o.aggregate_id = p.public_id
SET p.event_sequence = o.last_sequence;
