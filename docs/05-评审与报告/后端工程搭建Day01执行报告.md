# 后端工程搭建 Day 01 执行报告

> 执行日期：2026-09-17  
> 工程：`backend/smart-mall-backend`  
> 结论：**工程底座 PASS；运行时基础设施接入仍为 NOT STARTED。**

## 1. 已完成

| 项目 | 结果 | 证据 |
|---|---|---|
| IntelliJ 项目 | PASS | 项目名 `smart-mall-backend`；Project SDK 为 Microsoft OpenJDK 21.0.12；Maven Importer/Runner 使用项目 SDK |
| Maven | PASS | IntelliJ 捆绑 Maven 3.9.9；父工程 Enforcer 通过 |
| 工程模块 | PASS | 父工程只聚合 `smart-mall-app`、`mall-ops-mcp`；codegen 保持独立 |
| 环境配置 | PASS | `dev/test/staging/prod` 已建立，`local` 已移除，无隐式激活 profile |
| 迁移隔离 | PASS | 仅 V1-V3 位于 `db/migration`；换货脚本位于 `db/pending/BLOCKED_P1...` |
| 架构边界 | PASS | 业务域四层骨架；Spring Web/Security/Trace 适配归入 `bootstrap`；4 条 ArchUnit 规则通过 |
| 安全底座 | PASS | 主应用和 MCP 默认拒绝；仅 health/info 公开；MCP `/sse` 当前返回 403 |
| 协议底座 | PASS | 统一成功/错误/分页结构、traceId、HTTP 状态映射、CurrentPrincipal 边界 |
| 构建测试 | PASS | `clean verify` 构建 3/3 SUCCESS；共 13 个测试，0 failure，0 error |
| 真实启动 | PASS | `dev` profile 下主应用 8080、MCP 8081 均启动并返回 `200 UP` |

## 2. 冒烟结果

| 请求 | 预期 | 实际 |
|---|---|---|
| `GET http://127.0.0.1:8080/actuator/health` | 公开健康检查 | `200`，`status=UP`，含 `X-Trace-Id` |
| `GET http://127.0.0.1:8080/api/framework-placeholder` | 未认证拒绝 | `401`，`code=ERR-004`，含 traceId |
| `GET http://127.0.0.1:8081/actuator/health` | 公开健康检查 | `200`，`status=UP`，含 `X-Trace-Id` |
| `GET http://127.0.0.1:8081/sse` | MCP 鉴权完成前拒绝 | `403`，含 `X-Trace-Id` |

## 3. 尚未完成

以下内容没有被本次“工程搭建完成”覆盖：

- MySQL、Redis 现有容器的启动、版本/健康检查和项目专用账号/命名空间。
- 新建 Elasticsearch 8.15.3、匹配 Kibana 和独立数据卷。
- MinIO 版本确认、容器、桶和初始化策略。
- MyBatis-Plus、Connector/J、Flyway、Redis、ES、MinIO、Resilience4j、OpenAPI 的运行时接入。
- V1-V3 在 MySQL 8 空库上的 Flyway/Testcontainers 验证和 DB-08 演示数据。
- JWT、RBAC、owner/data-scope、登录接口和所有商城/RAG/MCP 业务能力。

## 4. 下一步 Gate

下一步应先完成“本地运行时基础设施”而不是直接写业务：确认是否复用现有 MySQL/Redis；新建 ES 8.15.3 独立容器；确定 MinIO 版本；补项目级 Compose 和健康检查。获得基础设施实测结果后，再统一引入 MyBatis-Plus、MySQL Driver、Flyway 和 Testcontainers，并以空库迁移通过作为进入认证模块的 Gate。
