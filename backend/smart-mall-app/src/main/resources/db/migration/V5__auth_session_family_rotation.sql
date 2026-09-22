ALTER TABLE sys_auth_session
  DROP INDEX uk_sys_auth_session_family,
  ADD KEY idx_sys_auth_session_family_status_created
    (token_family_id, status, created_at);
