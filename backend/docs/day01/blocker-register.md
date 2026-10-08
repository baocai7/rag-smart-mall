# Day 01 阻断台账

> 更新日期：2026-09-19

| ID | 问题 | 负责人 | 截止/Gate | 状态 | 关闭证据或下一动作 |
|---|---|---|---|---|---|
| D01-B01 | IDE JDK/Maven 工具链不统一 | 后端负责人 | Day 01 | CLOSED | JBR 21.0.9 + Maven 3.9.9 实测；共享运行配置已提交 |
| D01-B02 | 系统 PATH 无 Maven | 后端负责人 | Day 01 | CLOSED_WITH_DECISION | 使用 IntelliJ 捆绑 Maven；CLI 命令显式给出绝对路径，暂不重复安装 |
| D01-B03 | Git 无基线提交 | 项目负责人 | Day 02 | CLOSED | 私有仓库 `baocai7/rag-smart-mall`；`main` 已推送并可回滚 |
| D01-B04 | 换货迁移可能随默认 Flyway 执行 | 数据库负责人 | Day 05 | CLOSED | 文件位于 `db/pending/BLOCKED_P1__allow_after_sale_exchange.sql` |
| D01-B05 | OQ-01/OQ-02 未关闭 | 学生提出、导师确认 | Day 05 / G1 | IN_PROGRESS | Day 02 候选评审和探针工具已准备；需创建测试 Key、执行 Day 03 探针并确认模型/维度 |
| D01-B06 | 关键依赖与配置未接通 | 后端负责人 | Day 06 | CLOSED | MyBatis-Plus、Flyway、Redis、ES、MinIO、Resilience4j、OpenAPI、Testcontainers 已接入并构建通过 |
| D01-B07 | 缺项目级可复现 Compose | 后端负责人 | Day 07 | CLOSED | `deploy/docker-compose.yml`；项目专用容器、网络、卷和健康检查已验证 |
| D01-B08 | Flyway 未运行验证 | 数据库负责人 | Day 09 | CLOSED | MySQL 8.0.36 空库执行 V1-V3，75 张表，重复启动无新增迁移 |
| D01-B09 | DB-08 演示数据缺失 | 数据库负责人 | Day 09 / G1 | IN_PROGRESS | 目录子集和交易/履约子集已完成：独立 dev-only DML、12 SPU/25 SKU/库存/媒体/Outbox、购物车/地址、六种订单状态、支付/预占/发货/物流均有重复执行测试；仍需知识、会话、引用和黄金集子集，完成前不得关闭 DB-08 |
| D01-B10 | 公共 API/SSE 契约未正式冻结 | 前后端负责人 | Day 05/10 / G1 | IN_PROGRESS | 已有响应、错误、分页和 trace 基础；仍需 OpenAPI、枚举、幂等和 SSE 契约漂移检查 |

## 状态规则

- `CLOSED`：有可复查工程或命令证据。
- `CLOSED_WITH_DECISION`：通过明确且可持续的工程决策关闭，不代表安装了额外工具。
- `IN_PROGRESS`：已产出输入，但未达到关闭证据。
- `OPEN`：尚未开始或没有有效证据。

阻断未到截止日不等于 Day 01 失败；缺少负责人、截止日或关闭证据才会阻止 Day 01 通过。
