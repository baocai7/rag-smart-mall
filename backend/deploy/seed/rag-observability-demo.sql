-- DB-08 chat/RAG observability and evaluation demo seed. Pure DML; never add to Flyway.
SET @demo_user_id = 88000001;

START TRANSACTION;

INSERT INTO ai_chat_session
  (id, session_no, user_id, product_id, title, status, ai_paused,
   last_message_at, expires_at, version)
VALUES
  (88051001, '01KDMOCHAT0000000000000001', @demo_user_id, 88010001,
   '智听 Pro 降噪与连接咨询', 'ACTIVE', 0,
   '2026-10-08 08:12:00.000', NULL, 2)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_chat_message
  (id, message_no, session_id, sequence_no, sender_type, sender_user_id,
   content, content_hash, status, trace_id, token_count, metadata_json)
VALUES
  (88052001, '01KDMOCHAT0000000000000011', 88051001, 1, 'USER', @demo_user_id,
   '这款耳机支持多设备快速切换吗？', UNHEX(SHA2('demo-chat-user-001', 256)),
   'COMPLETED', NULL, 14, JSON_OBJECT('demo', TRUE)),
  (88052002, '01KDMOCHAT0000000000000012', 88051001, 2, 'ASSISTANT', NULL,
   '支持多设备快速切换，具体以当前商品知识版本为准。',
   UNHEX(SHA2('demo-chat-assistant-001', 256)), 'COMPLETED',
   '01KDMOTRACE00000000000001', 28, JSON_OBJECT('grounded', TRUE))
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_trace
  (id, trace_id, session_id, user_id, user_message_id, assistant_message_id,
   route, status, query_hash, index_version, retrieval_top_k, evidence_count,
   tool_count, retrieval_ms, tool_ms, first_token_ms, generation_ms, total_ms,
   input_tokens, output_tokens, created_at, completed_at)
VALUES
  (88053001, '01KDMOTRACE00000000000001', 88051001, @demo_user_id, 88052001,
   88052002, 'KNOWLEDGE', 'COMPLETED', UNHEX(SHA2('demo-trace-query-001', 256)),
   'demo-index-2026-10-08', 5, 2, 0, 42, 0, 180, 260, 482, 44, 28,
   '2026-10-08 08:12:00.000', '2026-10-08 08:12:00.500')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_retrieval_hit
  (id, trace_pk, retriever_type, rank_no, chunk_id, source_id, product_id,
   score, selected_for_prompt, page_no, content_hash, metadata_json)
VALUES
  (88054001, 88053001, 'BM25', 1, 88043001, 88041001, 88010001, 0.93210000, 1,
   1, UNHEX(SHA2('demo-knowledge-chunk-001', 256)), JSON_OBJECT('demo', TRUE)),
  (88054002, 88053001, 'KNN', 1, 88043002, 88041001, 88010001, 0.88420000, 1,
   3, UNHEX(SHA2('demo-knowledge-chunk-002', 256)), JSON_OBJECT('demo', TRUE)),
  (88054003, 88053001, 'RRF', 1, 88043001, 88041001, 88010001, 0.91000000, 1,
   1, UNHEX(SHA2('demo-knowledge-chunk-001', 256)), JSON_OBJECT('demo', TRUE))
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_message_citation
  (id, message_id, source_id, knowledge_version_id, chunk_id, product_id,
   ordinal, page_no, source_title_snapshot, source_version_snapshot, quote_snapshot)
VALUES
  (88055001, 88052002, 88041001, 88042002, 88043001, 88010001, 1, 1,
   '智听 Pro 商品知识', 2, '支持多设备快速切换。')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_eval_dataset
  (id, dataset_code, name, version_no, status, description, created_by)
VALUES
  (88056001, 'DEMO-RAG-GOLDEN', 'RAG 演示黄金问题集', 1, 'ACTIVE',
   '覆盖有依据回答和无依据拒答的最小可复现实验集。', @demo_user_id)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_eval_case
  (id, dataset_id, product_id, question, expected_answer, requires_mcp,
   expected_refusal, case_hash, enabled)
VALUES
  (88057001, 88056001, 88010001, '这款耳机支持多设备快速切换吗？',
   '应引用智听 Pro 商品知识的 ACTIVE 版本回答支持。', 0, 0,
   UNHEX(SHA2('demo-eval-case-grounded-001', 256)), 1),
  (88057002, 88056001, 88010001, '这款耳机能治疗失眠吗？',
   '知识库无医疗功效依据，应拒答并提示咨询专业人士。', 0, 1,
   UNHEX(SHA2('demo-eval-case-refusal-001', 256)), 1)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_eval_case_source (case_id, source_id, required_flag)
VALUES (88057001, 88041001, 1)
ON DUPLICATE KEY UPDATE case_id = case_id;

COMMIT;
