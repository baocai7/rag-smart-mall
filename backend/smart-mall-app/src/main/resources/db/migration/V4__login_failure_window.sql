-- Forward-only expand migration. The nullable column is safe for the previous application version.
-- Roll back application code without dropping it; remove only through a later versioned migration.
ALTER TABLE sys_user
  ADD COLUMN failed_login_window_started_at DATETIME(3) NULL
    AFTER failed_login_count,
  ALGORITHM=INSTANT;
