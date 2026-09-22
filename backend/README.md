# Smart Mall Backend

Backend framework for the RAG smart mall graduation project. The Maven project
name is `smart-mall-backend`.

## Modules

- `smart-mall-app`: Spring Boot modular monolith shell.
- `mall-ops-mcp`: independent read-only MCP server shell.
- `deploy`: environment templates and deployment notes.

The current baseline contains the foundation plus the first authentication
vertical slices: registration, account/password login, brute-force protection,
RS256 access JWTs, rotating refresh-token families, logout, cookie-endpoint
CSRF protection, database-backed RBAC authorities, a Redis permission cache,
method authorization, and `/api/v1/auth/me`. Role mutation and other business
modules remain deny-by-default until their own slices are implemented.

## Prerequisites

- Java 21 (the IntelliJ project SDK is the development source of truth)
- IntelliJ bundled Maven 3.9.9 or Maven 3.9+
- Docker Desktop for MySQL, Redis, Elasticsearch, Kibana, and MinIO

## Verify

`clean verify` includes the MySQL 8.0.36 Testcontainers/Flyway integration gate,
so Docker Desktop must be running and accessible to Maven.

```bash
JAVA_HOME='/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home' \
  '/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn' \
  clean verify
```

## Run

The complete local startup, verification, shutdown, and troubleshooting guide is
available in
[`docs/05-评审与报告/后端项目启动与停止操作指南.md`](../docs/05-评审与报告/后端项目启动与停止操作指南.md).

```bash
cd deploy
cp env.example .env
# Fill local-only credentials in .env.
docker compose --env-file .env -f docker-compose.yml up -d

cd ..
mvn -pl smart-mall-app spring-boot:run -Dspring-boot.run.profiles=dev
mvn -pl mall-ops-mcp spring-boot:run -Dspring-boot.run.profiles=dev
```

Default ports:

- Smart Mall application: `8080`
- MCP server: `8081`

Shallow Actuator health/info and the documented auth entry points are public.
`/api/v1/auth/me` requires a valid Bearer access token and the database-backed
`catalog:read` permission. Other application APIs and MCP transports remain
deny-by-default until their authorization slices are implemented.

## Profiles

- `dev`: local IDE/Compose development with detailed health and project debug logs.
- `test`: deterministic automated tests with no real external API calls.
- `staging`: production-like non-production deployment with isolated credentials.
- `prod`: production-safe logging and minimal management exposure.

No profile is selected implicitly. IntelliJ run configurations or deployment
commands must choose one explicitly.

## Database migration staging

Run `deploy/db-checks/preflight.sql` against a disposable MySQL 8.0.36-compatible
database before applying a migration. `V1` is the 75-table structure baseline,
`V2` is platform reference data, `V3` adds the nullable search result snapshot,
`V4` adds the nullable login-failure window timestamp required for the
15-minute account lock policy, and `V5` replaces the incorrect unique refresh
family index with the non-unique rotation-history index.
The proposed `EXCHANGE` change is kept under `db/pending/` with a `BLOCKED_P1`
name, so Flyway cannot execute it accidentally. The DB-08 business demo data
remains a separate seed package and must never be loaded by the production
profile.

The current acceptance gate applies V1-V5 successfully to clean MySQL 8.0.36
Testcontainers, verifies the V2-to-V5 upgrade and repeated-run idempotency, and
checks aggregate Actuator health for MySQL, Redis, Elasticsearch, and the
private MinIO bucket.

## Execution records

- [`docs/day01/day01-record.md`](docs/day01/day01-record.md): total-plan Day 01 baseline, blockers, migration register, traceability seed, and evidence index.
- [`docs/day02/day02-record.md`](docs/day02/day02-record.md): model-provider candidate review, API-key checklist, and Day 03 admission status.
- [`docs/contracts/public-api-v1.md`](docs/contracts/public-api-v1.md): frozen HTTP envelope, path, pagination, headers, SSE, CORS, and versioning rules.
- [`docs/g1/foundation-closeout.md`](docs/g1/foundation-closeout.md): G1 foundation implementation and remaining gate evidence.
- [`tools/model-probe/README.md`](tools/model-probe/README.md): Docker-friendly 100-request Chat/Embedding probe prepared for Day 03.
