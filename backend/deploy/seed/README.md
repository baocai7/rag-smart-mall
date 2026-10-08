# DB-08 demo seed

The canonical schema seed (`V2__reference_seed.sql`) contains platform dictionaries, users, roles, permissions, configuration, model placeholders, prompts, and MCP tool definitions. It intentionally does not claim to be the business demo dataset.

The DB-08 demo seed still has to be created as a separate, non-production DML package. It must be idempotent and cover:

- 12 SPUs with multiple SKUs, media, three sellable SKUs, one disabled SKU, and one out-of-stock inventory row;
- cart and address examples;
- six order states, mock payment outcomes, inventory reservations, shipments, and events;
- one knowledge source with three versions, including one FAILED version and one ACTIVE version;
- AI sessions, ordered messages, citations, traces, retrieval hits, and the initial evaluation set.

Do not put this data into `V1` or `V2`, and do not enable it from the production profile. Fixed IDs and business numbers must be documented with the seed so UI evidence can be traced back to MySQL.

## Catalog slice

`catalog-demo.sql` is the first DB-08 slice. It provides:

- 12 fixed SPUs covering `DRAFT`, `PENDING_REVIEW`, `ON_SALE`, and `OFF_SALE`;
- 25 SKUs, including one disabled SKU and one enabled but out-of-stock SKU;
- 12 main-image associations backed by nine repository-owned JPEG assets;
- one enabled demo warehouse and one inventory row per SKU;
- fixed `PRODUCT_UPSERT`/`PRODUCT_DELETE` Outbox events for current published states.

The SQL is pure DML, uses the `DEMO-` business-number namespace, and can be run repeatedly without
increasing row counts. It is deliberately outside `db/migration`, so no Spring profile loads it
automatically. This slice does not claim to provide cart, order, knowledge, chat, or evaluation data.

Load it only into a local development database whose Compose infrastructure is already running:

Prerequisites are Docker Compose v2 and `jq`. The loader reads the fully resolved Compose JSON instead
of sourcing `deploy/.env`, so values such as `ES_JAVA_OPTS` cannot be interpreted as shell commands.

```bash
cd backend
SMART_MALL_ENVIRONMENT=dev \
DEMO_SEED_CONFIRM=smart_mall \
./deploy/seed/load-catalog-demo.sh
```

The confirmation value must exactly equal `MYSQL_DATABASE` from `deploy/.env`. The loader rejects
`staging`, `prod`, and database names containing either word. It uploads the existing
`mall-ui-prototype/assets/products/*.jpg` files to the private MinIO bucket before committing the
matching metadata rows. It never deletes objects, rows, containers, volumes, or databases.

Fixed ranges:

| Data | Range / key |
|---|---|
| Categories | `88001001` to `88001032` |
| Brands | `88002001` to `88002011` |
| Attributes | `88003001` to `88003002` |
| Products | `88010001` to `88010012`, product numbers `DEMO-SPU-1001` to `DEMO-SPU-1012` |
| SKUs | `88020001` to `88020025`, codes prefixed `DEMO-` |
| File metadata | `88030001` to `88030009`, object keys under `demo/catalog/` |
| Product media | `88040001` to `88040012` |
| Warehouse | `88050001`, code `DEMO-WH-SH` |
| Inventory | `88060001` to `88060025` |
| Outbox | `88070001` to `88070010` |

`CatalogDemoSeedIT` applies Flyway V1-V5 to a clean MySQL 8.0.36 container, executes this SQL twice,
asserts stable counts and state coverage, and verifies that stored file sizes and SHA-256 values still
match the repository assets.

## Transaction and fulfillment slice

`transaction-demo.sql` extends the local DB-08 fixture with one synthetic customer, an encrypted demo
address, an active cart, six core order states (`PENDING_PAYMENT`, `PAID`, `PICKING`, `SHIPPED`,
`COMPLETED`, `CANCELLED`), `INIT`/`SUCCESS`/`CANCELLED` mock payment attempts, one reservation
ledger row, two shipments, and visible plus internal shipment events. It uses fixed `DEMO-` numbers
and is idempotent. The address ciphertext contains only synthetic demo values and is compatible with
the repository's test fixture key; environments that use another PII key should treat this seed as
database-level evidence and create real addresses through the address API.

Run it after the catalog slice, only against a local development database:

```bash
cd backend
SMART_MALL_ENVIRONMENT=dev \
DEMO_SEED_CONFIRM=smart_mall \
./deploy/seed/load-transaction-demo.sh
```

The loader has the same explicit database confirmation and production-like name refusal as the catalog
loader. It never deletes rows, objects, containers, volumes, or databases.

Fixed transaction ranges:

| Data | Range / key |
|---|---|
| Demo customer | `88000001`, username `demo_customer` |
| Address | `880010001` |
| Cart/items | `880020001` / `880020011`-`880020012` |
| Orders/items | `880030001`-`880030006` / `880050001`-`880050006` |
| Status logs | `880060001`-`880060006` |
| Payments | `880070001`-`880070006` |
| Inventory reservation | `880080001` |
| Shipments/events | `880090001`-`880090002` / `880100001`-`880100006` |

`TransactionDemoSeedIT` applies all Flyway migrations to a clean MySQL 8.0.36 container, loads the
catalog and transaction slices twice, and asserts stable counts, six-state coverage, payment outcomes,
shipment coverage, and that no migration runs on the second pass.
