-- Additive schema only. Runtime admission initializes namespace state lazily.
-- Rollback policy: keep these tables on application rollback; never discard rebuild history/indices.
CREATE TABLE ops_product_index_rebuild (
  id BIGINT UNSIGNED NOT NULL,
  job_no VARCHAR(32) NOT NULL,
  namespace VARCHAR(63) NOT NULL,
  requested_by BIGINT UNSIGNED NOT NULL,
  idempotency_key BINARY(16) NOT NULL,
  request_hash BINARY(32) NOT NULL,
  source_generation INT UNSIGNED NOT NULL,
  target_generation INT UNSIGNED NOT NULL,
  embedding_dimensions INT UNSIGNED NOT NULL,
  max_products INT UNSIGNED NOT NULL,
  max_embedding_calls INT UNSIGNED NOT NULL,
  processed_count INT UNSIGNED NOT NULL DEFAULT 0,
  embedding_call_count INT UNSIGNED NOT NULL DEFAULT 0,
  scan_after_id BIGINT UNSIGNED NOT NULL DEFAULT 0,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  active_namespace VARCHAR(63) GENERATED ALWAYS AS
    (CASE WHEN status IN ('PENDING','BUILDING','READY','PUBLISHING') THEN namespace ELSE NULL END) STORED,
  lease_owner VARCHAR(128) NULL,
  lease_token CHAR(36) NULL,
  lease_until DATETIME(3) NULL,
  heartbeat_at DATETIME(3) NULL,
  error_code VARCHAR(64) NULL,
  started_at DATETIME(3) NULL,
  finished_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_product_rebuild_no (job_no),
  UNIQUE KEY uk_product_rebuild_request (requested_by,idempotency_key),
  UNIQUE KEY uk_product_rebuild_generation (namespace,target_generation),
  UNIQUE KEY uk_product_rebuild_active (active_namespace),
  KEY idx_product_rebuild_queue (status,lease_until,id),
  CONSTRAINT fk_product_rebuild_actor FOREIGN KEY (requested_by) REFERENCES sys_user(id) ON DELETE RESTRICT,
  CONSTRAINT ck_product_rebuild_status CHECK (status IN ('PENDING','BUILDING','READY','PUBLISHING','PUBLISHED','FAILED','CANCELLED')),
  CONSTRAINT ck_product_rebuild_generation CHECK (source_generation>0 AND target_generation>source_generation AND embedding_dimensions>0),
  CONSTRAINT ck_product_rebuild_limits CHECK (max_products>0 AND max_embedding_calls>0 AND processed_count<=max_products AND embedding_call_count<=max_embedding_calls),
  CONSTRAINT ck_product_rebuild_time CHECK (finished_at IS NULL OR started_at IS NULL OR finished_at>=started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ops_product_index_state (
  namespace VARCHAR(63) NOT NULL,
  active_generation INT UNSIGNED NOT NULL,
  last_allocated_generation INT UNSIGNED NOT NULL,
  embedding_dimensions INT UNSIGNED NOT NULL,
  building_job_id BIGINT UNSIGNED NULL,
  revision BIGINT UNSIGNED NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (namespace),
  UNIQUE KEY uk_product_state_building (building_job_id),
  CONSTRAINT fk_product_state_building FOREIGN KEY (building_job_id) REFERENCES ops_product_index_rebuild(id) ON DELETE RESTRICT,
  CONSTRAINT ck_product_state_generations CHECK (active_generation>0 AND last_allocated_generation>=active_generation AND embedding_dimensions>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ops_product_index_rebuild_item (
  job_id BIGINT UNSIGNED NOT NULL,
  product_id BIGINT UNSIGNED NOT NULL,
  projected_version BIGINT UNSIGNED NOT NULL,
  acknowledged TINYINT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (job_id,product_id),
  KEY idx_product_rebuild_ack (job_id,acknowledged,product_id),
  CONSTRAINT fk_product_rebuild_item_job FOREIGN KEY (job_id) REFERENCES ops_product_index_rebuild(id) ON DELETE RESTRICT,
  CONSTRAINT ck_product_rebuild_item CHECK (product_id>0 AND acknowledged IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
