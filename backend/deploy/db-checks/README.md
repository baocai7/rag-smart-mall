# Database migration checks

Run `preflight.sql` against a disposable MySQL 8.0.36-compatible database before applying a migration. It is read-only and records the evidence needed for DB-02, DB-09, and the conditional price-index decision.

The canonical schema already contains generated-column guards for the active cart, cart items, and default address. Do not add a second `deleted_at`-based unique index for those tables.

Expected migration order:

1. `V1__baseline_schema.sql` creates the 75-table structure only.
2. `V2__reference_seed.sql` loads platform reference data only; it is not the DB-08 business demo dataset.
3. `V3__search_result_snapshot.sql` is safe to deploy before the application starts writing snapshots because the new column is nullable.
4. `db/pending/BLOCKED_P1__allow_after_sale_exchange.sql` is not a Flyway migration. After compatible API/UI code is approved, copy its reviewed SQL into a new forward-only Flyway version and deploy the API before exposing the exchange option.

The current repository has not yet wired Flyway into the Spring Boot module or supplied a MySQL/Testcontainers runtime. Treat the SQL files as the staged migration package until that integration is completed. Do not run them against production by hand.

The future exchange migration is forward-only after any `EXCHANGE` row is written. A rollback is a new
forward migration, never an edit or deletion of an applied migration: first require
`exchange_rows = 0`, then drop and recreate `ck_mall_after_sale_type` without
`EXCHANGE`. If the gate is not zero, keep the expanded constraint and roll the
application back in a compatible mode instead.
