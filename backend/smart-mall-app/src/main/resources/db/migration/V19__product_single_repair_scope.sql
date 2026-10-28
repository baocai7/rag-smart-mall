-- Forward additive repair provenance. Existing rows remain full rebuilds with NULL scope fields.
-- Retain fields, FK and history on application rollback; never drop generations automatically.
ALTER TABLE ops_product_index_rebuild
  ADD COLUMN repair_product_id BIGINT UNSIGNED NULL AFTER contract_hash,
  ADD COLUMN repair_source_job_id BIGINT UNSIGNED NULL AFTER repair_product_id,
  ALGORITHM=INSTANT;
ALTER TABLE ops_product_index_rebuild
  ADD CONSTRAINT fk_product_repair_source FOREIGN KEY (repair_source_job_id)
    REFERENCES ops_product_index_rebuild(id) ON DELETE RESTRICT,
  ADD CONSTRAINT ck_product_repair_scope CHECK (
    (repair_product_id IS NULL AND repair_source_job_id IS NULL) OR
    (repair_product_id IS NOT NULL AND repair_product_id>0 AND repair_source_job_id IS NOT NULL AND repair_source_job_id<>id));
ALTER TABLE ops_product_index_rebuild
  ADD INDEX idx_product_rebuild_history (namespace,id), ALGORITHM=INPLACE, LOCK=NONE;
