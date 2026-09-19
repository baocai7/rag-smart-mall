# 后端工程搭建 Day 01 执行报告

> 执行日期：2026-09-17，基础设施复验：2026-09-18
> 工程：`backend/smart-mall-backend`  
> 结论：**工程底座与本地运行时基础设施 PASS；业务功能开发尚未开始。**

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
| Docker 基础设施 | PASS | 独立 `smart-mall-*` 容器；MySQL 8.0.36、Redis 7.2.14、ES/Kibana 8.15.3、MinIO；未修改旧容器和旧卷 |
| 数据库迁移 | PASS | 全新 MySQL 空库执行 Flyway V1-V3；75 张业务表；V3 `result_snapshot_json` 存在 |
| 对象存储 | PASS | `smart-mall-dev` 桶已创建，匿名访问为 private |
| 聚合健康 | PASS | 主应用 Actuator 显示 DB、Redis、Elasticsearch、MinIO 全部 UP |
| 独立代码生成器 | PASS | 不进入父工程 reactor；连接 MySQL 8.0.36 校验 38 张 P0 表，生成 38 PO + 38 Mapper + 38 XML；不生成 Controller/Service/Domain |

## 2. 冒烟结果

| 请求 | 预期 | 实际 |
|---|---|---|
| `GET http://127.0.0.1:8080/actuator/health` | 公开健康检查 | `200`，`status=UP`，含 `X-Trace-Id` |
| `GET http://127.0.0.1:8080/api/framework-placeholder` | 未认证拒绝 | `401`，`code=ERR-004`，含 traceId |
| `GET http://127.0.0.1:8081/actuator/health` | 公开健康检查 | `200`，`status=UP`，含 `X-Trace-Id` |
| `GET http://127.0.0.1:8081/sse` | MCP 鉴权完成前拒绝 | `403`，含 `X-Trace-Id` |
| `GET http://127.0.0.1:8080/actuator/health`（基础设施接入后） | 聚合依赖健康 | `200 UP`；DB、Redis、Elasticsearch、MinIO 均为 UP |

## 3. 2026-09-18 基础设施补充结果

- 新建项目专用 Docker 网络、命名卷与容器，不复用旧 `mysql`、`my-redis`、`es`、`kibana`。
- 接入 MyBatis-Plus、Connector/J、Flyway、Redis、Elasticsearch、MinIO、Resilience4j、OpenAPI 与 Testcontainers 依赖。
- 修正 MySQL 8.0.36 对生成列、CHECK 与外键 referential action 组合的兼容约束，并同步设计文档和独立 schema。
- 关闭 Flyway `${...}` 占位符替换，保证模型运行时配置以文本形式保存，不把密钥写入迁移。
- 修正 MCP JSON Schema 的价格正则转义，V2 种子数据成功落库：67 个字典类型、279 个字典项。
- 修正 codegen 旧库名、旧支付三表和输出目录冲突；runtime/codegen 的 Connector/J 统一为 9.1.0，并补齐独立运行所需依赖。

## 4. 尚未完成

以下内容不属于本次“第一天搭架构”完成范围：

- JWT、RBAC、owner/data-scope、登录接口和所有商城/RAG/MCP 业务能力。
- Testcontainers 的真实容器集成测试用例与 DB-08 业务演示数据。
- staging/prod 的真实密钥、部署平台和备份恢复演练。

## 5. 下一步 Gate

本地基础设施和空库迁移 Gate 已通过。下一阶段按计划进入认证垂直切片：JWT 密钥策略、登录/刷新/登出、RBAC、owner/data-scope、审计和对应集成测试；认证 Gate 通过后再开发商品与交易业务。
