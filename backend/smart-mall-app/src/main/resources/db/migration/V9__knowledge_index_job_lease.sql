ALTER TABLE ops_index_job
  ADD COLUMN lease_owner VARCHAR(128) NULL AFTER finished_at,
  ADD COLUMN lease_until DATETIME(3) NULL AFTER lease_owner,
  ADD COLUMN heartbeat_at DATETIME(3) NULL AFTER lease_until,
  ADD KEY idx_ops_index_job_claim (status, next_retry_at, lease_until, id);
