-- Additive product-bound history access, no data/permission changes or generation deletion.
-- Roll application code back with execution disabled and retain this index and all task history.
-- INPLACE/LOCK=NONE still requires metadata locks; production-scale timing is not established here.
ALTER TABLE ops_product_index_rebuild
  ADD INDEX idx_product_repair_product_history (namespace,repair_product_id,id),
  ALGORITHM=INPLACE, LOCK=NONE;
