-- Expand knowledge versions so reviewed FAQ text can use the same indexing pipeline
-- without manufacturing a file-object row. Existing file-backed rows remain valid.
ALTER TABLE ai_knowledge_version
  ADD COLUMN inline_content MEDIUMTEXT NULL AFTER file_id,
  ALGORITHM=INSTANT;

ALTER TABLE ai_knowledge_version
  MODIFY COLUMN file_id BIGINT UNSIGNED NULL,
  ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE ai_knowledge_version
  ADD CONSTRAINT ck_ai_knowledge_version_content_origin CHECK
    ((file_id IS NOT NULL AND inline_content IS NULL) OR
     (file_id IS NULL AND inline_content IS NOT NULL)),
  ALGORITHM=INPLACE, LOCK=NONE;
