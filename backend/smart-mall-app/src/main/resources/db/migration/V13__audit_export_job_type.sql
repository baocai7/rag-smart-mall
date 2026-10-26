ALTER TABLE ops_maintenance_job
  DROP CHECK ck_ops_maintenance_job_type;

ALTER TABLE ops_maintenance_job
  ADD CONSTRAINT ck_ops_maintenance_job_type CHECK
    (job_type IN ('BACKUP', 'RESTORE', 'FULL_REINDEX', 'CACHE_CLEAN', 'AUDIT_EXPORT'));
