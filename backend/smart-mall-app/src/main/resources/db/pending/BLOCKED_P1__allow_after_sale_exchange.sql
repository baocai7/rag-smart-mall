-- BLOCKED_P1: this migration is intentionally outside Flyway's default path.
-- Enable it only after compatible application and UI support is approved.
-- Do not shrink this CHECK while EXCHANGE rows exist.
ALTER TABLE mall_after_sale
  DROP CHECK ck_mall_after_sale_type,
  ADD CONSTRAINT ck_mall_after_sale_type CHECK
    (type IN ('RETURN_REFUND', 'REFUND_ONLY', 'EXCHANGE'));
