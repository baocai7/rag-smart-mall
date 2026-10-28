-- Forward additive extension of V17; existing jobs have an unverified NULL contract.
-- They cannot be executed under a silently substituted current model contract.
ALTER TABLE ops_product_index_rebuild
  ADD COLUMN contract_hash BINARY(32) NULL AFTER embedding_dimensions,
  ADD COLUMN next_attempt_at DATETIME(3) NULL AFTER heartbeat_at,
  ADD COLUMN published_by BIGINT UNSIGNED NULL AFTER requested_by,
  ADD COLUMN publish_requested_at DATETIME(3) NULL AFTER published_by,
  ADD COLUMN publish_attempts INT UNSIGNED NOT NULL DEFAULT 0 AFTER publish_requested_at,
  ALGORITHM=INSTANT;
ALTER TABLE ops_product_index_rebuild
  ADD CONSTRAINT fk_product_rebuild_publisher FOREIGN KEY (published_by) REFERENCES sys_user(id) ON DELETE RESTRICT;
-- Automatic destructive rollback is unsupported: retain columns/history and use a forward repair.
