# 今日完成报告（2026-10-19）· 后端 BE-RAG-015 ACTIVE Prompt 版本读取

## 当前结论

BE-RAG-015 已完成并通过测试。RAG 主编排现在从数据库读取 `SHOPPING_RAG` 模板的 `ACTIVE` 版本；数据库没有可用版本时直接失败并沿用既有脱敏依赖错误，不使用未经审核的生产回退模板。

## 已完成改动

- 新增 `RagPromptVersionRepository` 领域端口和 `JdbcRagPromptVersionRepository`，使用参数化 SQL 只读取 `ENABLED` 模板与 `ACTIVE` 版本。
- 新增 `RagPromptVersionService`，固定读取 `SHOPPING_RAG`，缺失版本 fail-closed。
- `RagPromptAssembler` 支持数据库模板，只替换 `question`、`context`、`toolResults`、`constraints` 四个已定义变量；未知变量拒绝，用户输入和检索证据仍保持数据分区。
- 主编排生产构造注入 ACTIVE Prompt provider；单元测试保留显式固定 provider 以隔离数据库。

## 验证

| 检查 | 结果 |
|---|---|
| Prompt、JDBC repository、主编排定向测试 | 14/14 通过 |
| 主模块 `mvn -o -pl smart-mall-app test` | 356/356 通过，0 失败、0 错误、0 跳过 |
| `git diff --check` | 通过 |
| 安全复核 | 通过；无密钥/密码/凭证，SQL 使用参数绑定，模板未知变量拒绝，未修改 Flyway、Docker、认证或前端 |

## 未完成清单

1. trace/hit/citation 与主编排的完整接线。
2. Redis 重放/心跳与真实 HTTP/SSE 取消、超时、故障注入验收。
3. 真实 provider/Embedding/ES 与 C 端联调；百炼额度仍是外部阻断。
