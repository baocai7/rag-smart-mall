-- Expand-only schema migration. Existing events remain claimable with NULL leases.
-- Rollback: disable the product dispatcher and retain these columns; repair forward.
ALTER TABLE ops_outbox_event
  ADD COLUMN lease_owner VARCHAR(128) NULL,
  ADD COLUMN lease_token CHAR(36) NULL,
  ADD COLUMN lease_until DATETIME(3) NULL,
  ADD COLUMN heartbeat_at DATETIME(3) NULL,
  ALGORITHM=INSTANT;

ALTER TABLE ops_outbox_event
  ADD KEY idx_ops_outbox_product_claim
    (aggregate_type, status, next_attempt_at, lease_until, id),
  ALGORITHM=INPLACE, LOCK=NONE;
