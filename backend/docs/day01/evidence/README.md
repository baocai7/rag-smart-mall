# Day 01 证据索引

> 采集日期：2026-09-19
> 本目录只记录已脱敏结果，不保存 `.env`、API Key、完整 PII 或数据库口令。

## 工具链

```text
Java: OpenJDK/JBR 21.0.9
Maven: Apache Maven 3.9.9, runtime JBR 21.0.9
Docker: 29.3.1
Docker Compose: v5.1.1
Git branch: main
```

## 数据库迁移

```text
V1 CREATE TABLE count: 75
Default Flyway path: V1, V2, V3
P1 exchange draft: db/pending/BLOCKED_P1__allow_after_sale_exchange.sql
Empty database verification: PASS on MySQL 8.0.36
Reference seed: 67 dictionary types / 279 dictionary items
```

迁移文件校验和见 `../migration-release-register.md`。

## 构建与运行

```text
Maven reactor: 3/3 SUCCESS
Tests: 13 passed, 0 failure, 0 error
ArchUnit rules: 4 passed
smart-mall-app: 200 UP
mall-ops-mcp: 200 UP
MySQL / Redis / Elasticsearch / MinIO: UP
Codegen: 38 tables verified; 38 PO + 38 Mapper + 38 XML; no Controller/Service/Domain
```

完整执行结果见：

- `docs/05-评审与报告/后端工程搭建Day01执行报告.md`
- `docs/05-评审与报告/项目搭建日志-2026-09-17至2026-09-18.md`
- `docs/05-评审与报告/今日完成报告-2026-09-18.md`

## 证据边界

本索引不声称 JWT、RBAC、商品、订单、RAG 或 MCP 业务已完成。失败证据不得通过删库、删卷或改写迁移历史掩盖。
