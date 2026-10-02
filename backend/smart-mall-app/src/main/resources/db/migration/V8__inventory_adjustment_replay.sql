ALTER TABLE mall_inventory_log
  ADD COLUMN request_hash BINARY(32) NULL AFTER idempotency_key,
  ADD COLUMN before_version INT UNSIGNED NULL AFTER after_reserved,
  ADD COLUMN after_version INT UNSIGNED NULL AFTER before_version,
  ADD CONSTRAINT ck_mall_inventory_log_adjustment_replay CHECK
    (biz_type <> 'ADJUST' OR
     (request_hash IS NOT NULL AND before_version IS NOT NULL AND
      after_version = before_version + 1));
