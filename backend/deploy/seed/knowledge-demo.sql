-- DB-08 knowledge/RAG demo seed. Pure DML; never add this file to Flyway locations.
-- The seed is restricted to local development by its loader.
SET @demo_user_id = 88000001;
SET @demo_bucket = COALESCE(NULLIF(@demo_bucket, ''), 'smart-mall-dev');

START TRANSACTION;

INSERT INTO sys_user
  (id, username, password_hash, nickname, status)
VALUES
  (@demo_user_id, 'demo_customer',
   '$2b$12$C6UzMDM.H6dfI/f/IKcEe.5G3xVhYOiT6lFu8GPyxM9yUk8s4jj6i',
   '演示消费者', 'ACTIVE')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO sys_file_object
  (id, bucket, object_key, original_name, content_type, size_bytes, sha256,
   biz_type, status, created_by)
VALUES
  (88031001, @demo_bucket, 'demo/knowledge/headphones-guide-v1.pdf',
   'headphones-guide-v1.pdf', 'application/pdf', 18240,
   UNHEX(SHA2('demo-knowledge-headphones-v1', 256)), 'KNOWLEDGE', 'ACTIVE', @demo_user_id),
  (88031002, @demo_bucket, 'demo/knowledge/headphones-guide-v2.pdf',
   'headphones-guide-v2.pdf', 'application/pdf', 19680,
   UNHEX(SHA2('demo-knowledge-headphones-v2', 256)), 'KNOWLEDGE', 'ACTIVE', @demo_user_id)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_knowledge_source
  (id, source_code, product_id, source_type, title, description, status, created_by, version)
VALUES
  (88041001, 'DEMO-KNOWLEDGE-HEADPHONES', 88010001, 'PRODUCT_SPEC',
   '智听 Pro 商品知识', '演示商品参数、连接方式和售后说明。', 'ENABLED', @demo_user_id, 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_knowledge_version
  (id, source_id, version_no, file_id, content_hash, status, parser_version,
   page_count, char_count, chunk_count, error_code, error_message,
   published_by, published_at, disabled_at)
VALUES
  (88042001, 88041001, 1, 88031001, UNHEX(SHA2('demo-knowledge-content-v1', 256)),
   'FAILED', 'demo-parser-1.0', 2, 0, 0, 'DEMO_PARSE_ERROR',
   '演示故意保留的解析失败版本。', NULL, NULL, NULL),
  (88042002, 88041001, 2, 88031002, UNHEX(SHA2('demo-knowledge-content-v2', 256)),
   'ACTIVE', 'demo-parser-1.1', 3, 486, 2, NULL, NULL,
   @demo_user_id, '2026-10-08 08:00:00.000', NULL)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_knowledge_chunk
  (id, source_id, knowledge_version_id, chunk_no, es_doc_id, page_from, page_to,
   token_count, content_hash, status, indexed_at)
VALUES
  (88043001, 88041001, 88042002, 1, 'DEMO-KNOWLEDGE-HEADPHONES-V2-CHUNK-001',
   1, 2, 96, UNHEX(SHA2('demo-knowledge-chunk-001', 256)), 'INDEXED',
   '2026-10-08 08:05:00.000'),
  (88043002, 88041001, 88042002, 2, 'DEMO-KNOWLEDGE-HEADPHONES-V2-CHUNK-002',
   3, 3, 72, UNHEX(SHA2('demo-knowledge-chunk-002', 256)), 'INDEXED',
   '2026-10-08 08:05:00.000')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_faq
  (id, faq_code, product_id, title, status, created_by, version)
VALUES
  (88044001, 'DEMO-FAQ-HEADPHONES-001', 88010001,
   '智听 Pro 是否支持多设备切换？', 'ENABLED', @demo_user_id, 0)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_faq_version
  (id, faq_id, version_no, question, answer, status, knowledge_version_id,
   effective_from, effective_to, created_by, approved_by, approved_at)
VALUES
  (88045001, 88044001, 1, '智听 Pro 是否支持多设备切换？',
   '支持多设备快速切换，具体以当前 ACTIVE 商品知识版本为准。', 'ACTIVE',
   88042002, '2026-10-08 08:00:00.000', NULL, @demo_user_id, @demo_user_id,
   '2026-10-08 08:00:00.000')
ON DUPLICATE KEY UPDATE id = id;

COMMIT;
