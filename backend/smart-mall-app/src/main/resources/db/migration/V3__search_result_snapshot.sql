-- P1-C: preserve the ranked search result set for reproducible experiments.
-- The column is nullable so existing search rows remain valid during rollout.
ALTER TABLE mall_search_log
  ADD COLUMN result_snapshot_json JSON NULL
  COMMENT 'Top-N search result snapshot for replay and evaluation'
  AFTER filters_json;
