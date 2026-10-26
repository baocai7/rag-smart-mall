-- Additive/forward-only. Application rollback leaves this unused table in place.
-- Do not drop committed message history or this recovery ledger during rollback.
CREATE TABLE ai_guide_turn_commit (
  id BIGINT UNSIGNED NOT NULL,
  session_id BIGINT UNSIGNED NOT NULL,
  owner_hash BINARY(32) NOT NULL,
  request_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  request_hash BINARY(32) NOT NULL,
  base_revision CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  snapshot_json JSON NOT NULL,
  user_message_no CHAR(26) NOT NULL,
  assistant_message_no CHAR(26) NOT NULL,
  projection_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  expires_at DATETIME(3) NOT NULL,
  created_at DATETIME(3) NOT NULL,
  projected_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_guide_turn_request (session_id, owner_hash, request_id),
  KEY idx_guide_turn_pending (session_id, owner_hash, projection_status, id),
  CONSTRAINT ck_guide_turn_projection CHECK (projection_status IN ('PENDING','APPLIED','SUPERSEDED')),
  CONSTRAINT fk_guide_turn_session FOREIGN KEY (session_id)
    REFERENCES ai_chat_session(id) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT fk_guide_turn_user_message FOREIGN KEY (user_message_no)
    REFERENCES ai_chat_message(message_no) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT fk_guide_turn_assistant_message FOREIGN KEY (assistant_message_no)
    REFERENCES ai_chat_message(message_no) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='Durable guide turn admission and bounded Redis projection ledger';
