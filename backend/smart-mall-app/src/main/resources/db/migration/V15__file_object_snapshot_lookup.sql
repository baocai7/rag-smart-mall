-- Order snapshots retain object_key rather than bucket/file_id. Keep the existing
-- cross-bucket minimum-ID lookup semantics while avoiding a per-line PK scan.
-- Application rollback can retain this additive index; removal requires a new migration.
ALTER TABLE sys_file_object
  ADD INDEX idx_sys_file_object_object_deleted (object_key, deleted_at, id),
  ALGORITHM=INPLACE,
  LOCK=NONE;
