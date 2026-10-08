-- DB-08 frozen evaluation-run demo seed. Pure DML; never add to Flyway.
START TRANSACTION;

INSERT INTO ai_eval_run
  (id, run_no, dataset_id, chat_model_profile_id, embedding_model_profile_id,
   prompt_version_id, index_version, status, metrics_json, requested_by,
   started_at, finished_at)
VALUES
  (88058001, 'DEMO-EVAL-RUN-001', 88056001, 1, 2, 1,
   'demo-index-2026-10-08', 'SUCCEEDED',
   JSON_OBJECT('recall_at_5', 1.0, 'mrr', 1.0, 'citation_accuracy', 1.0,
               'refusal_accuracy', 1.0), 88000001,
   '2026-10-08 08:20:00.000', '2026-10-08 08:20:01.200')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO ai_eval_result
  (id, run_id, case_id, trace_pk, generated_answer, retrieved_source_json,
   recall_at_5, mrr, citation_correct, refusal_correct, tool_success, latency_ms)
VALUES
  (88059001, 88058001, 88057001, 88053001,
   '支持多设备快速切换，具体以当前商品知识版本为准。',
   JSON_ARRAY(JSON_OBJECT('sourceCode', 'DEMO-KNOWLEDGE-HEADPHONES', 'version', 2)),
   1.000000, 1.000000, 1, NULL, NULL, 482),
  (88059002, 88058001, 88057002, NULL,
   '知识库没有足够依据证明该耳机具有医疗功效，因此无法确认。',
   JSON_ARRAY(), 1.000000, 1.000000, NULL, 1, NULL, 210)
ON DUPLICATE KEY UPDATE id = id;

COMMIT;
