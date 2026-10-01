ALTER TABLE ops_outbox_event
  DROP CHECK ck_ops_outbox_aggregate_type,
  DROP CHECK ck_ops_outbox_event_type;

ALTER TABLE ops_outbox_event
  ADD CONSTRAINT ck_ops_outbox_aggregate_type CHECK
    (aggregate_type IN ('PRODUCT', 'KNOWLEDGE', 'ORDER')),
  ADD CONSTRAINT ck_ops_outbox_event_type CHECK
    (event_type IN ('PRODUCT_UPSERT', 'PRODUCT_DELETE',
                    'KNOWLEDGE_PUBLISHED', 'KNOWLEDGE_DISABLED',
                    'ORDER_CREATED'));
