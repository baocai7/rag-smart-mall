-- Expand-only online index for bounded recovery scans. No row data is rewritten.
-- Rollback: disable the recovery scheduler and retain the compatible index; repair forward.
ALTER TABLE ai_chat_message
  ADD KEY idx_ai_chat_message_recovery (sender_type, status, created_at, id),
  ALGORITHM=INPLACE, LOCK=NONE;
