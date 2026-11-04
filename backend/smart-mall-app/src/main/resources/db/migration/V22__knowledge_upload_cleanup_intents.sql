-- Additive explicit owned knowledge-upload cleanup intent; this migration deletes no data or objects.
-- Application rollback: disable these routes and let in-flight calls stop; retain this table and all history.
CREATE TABLE ops_knowledge_upload_cleanup (
 id BIGINT UNSIGNED NOT NULL,
 file_id BIGINT UNSIGNED NOT NULL,
 owner_user_id BIGINT UNSIGNED NOT NULL,
 file_fingerprint CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
 delete_attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
 lease_token CHAR(36) NULL,
 lease_until DATETIME(3) NULL,
 outcome VARCHAR(32) NULL,
 error_code VARCHAR(64) NULL,
 created_at DATETIME(3) NOT NULL,
 updated_at DATETIME(3) NOT NULL,
 finished_at DATETIME(3) NULL,
 PRIMARY KEY(id),
 UNIQUE KEY uk_knowledge_upload_cleanup_file(file_id),
 KEY idx_knowledge_upload_cleanup_owner(owner_user_id,id),
 CONSTRAINT fk_knowledge_upload_cleanup_file FOREIGN KEY(file_id) REFERENCES sys_file_object(id) ON DELETE RESTRICT,
 CONSTRAINT fk_knowledge_upload_cleanup_owner FOREIGN KEY(owner_user_id) REFERENCES sys_user(id) ON DELETE RESTRICT,
 CONSTRAINT ck_knowledge_upload_cleanup_status CHECK(status IN ('PENDING','RUNNING','REVIEW_REQUIRED','COMPLETED')),
 CONSTRAINT ck_knowledge_upload_cleanup_attempts CHECK(delete_attempt_count<=3),
 CONSTRAINT ck_knowledge_upload_cleanup_lease CHECK(
   (status='RUNNING' AND lease_token IS NOT NULL AND lease_until IS NOT NULL) OR
   (status<>'RUNNING' AND lease_token IS NULL AND lease_until IS NULL)),
 CONSTRAINT ck_knowledge_upload_cleanup_outcome CHECK(
   (status='COMPLETED' AND finished_at IS NOT NULL AND outcome IS NOT NULL AND outcome IN ('DELETE_CONFIRMED','ABSENT_CONFIRMED') AND error_code IS NULL) OR
   (status<>'COMPLETED' AND finished_at IS NULL AND outcome IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE sys_file_object
 ADD INDEX idx_file_owned_upload_state(created_by,biz_type,bucket,status,id),
 ALGORITHM=INPLACE, LOCK=NONE;
