# 今日完成报告（2026-10-19）· 后端 BE-RAG-017 citation 主编排接线

## 当前结论

BE-RAG-017 已完成并通过测试。成功 RAG 回答现在会从已选证据生成经过元数据校验的引用快照，在同一 trace/hit 事务边界写入 `ai_message_citation`，并在持久化成功后发送 `CITATION` SSE 事件。来源元数据不可用或不匹配时 fail-closed，不伪造标题。

## 已完成改动

- 新增 `RagKnowledgeSourceMetadataPort` 和 JDBC 批量适配器，只读取 `ENABLED` 来源及 `ACTIVE` 版本的真实标题和版本号，使用参数绑定的版本 ID 查询。
- 扩展检索候选携带 `sourceTitle/sourceVersion`；适配器校验来源 ID 与元数据一致，并拒绝缺失的活动来源元数据。
- `RagChatOrchestrationService` 为已选候选生成连续 `CitationSnapshot`，与 trace/hit 一起调用 `RagTracePersistenceService.persist`，随后按统一 SSE 序号发送引用；引用允许没有页码或商品号的知识证据。
- 扩展编排、适配器和 SSE 测试，覆盖引用持久化、来源元数据缺失、引用事件顺序和可选定位字段。

## 验证

| 检查 | 结果 |
|---|---|
| citation/adapter/orchestration/SSE 定向测试 | 15/15 通过 |
| 主模块 `mvn -o -pl smart-mall-app test` | 359/359 通过，0 失败、0 错误、0 跳过 |
| `git diff --check` | 通过 |
| 安全复核 | 通过；无密钥/密码/凭证，来源查询参数绑定，引用只保存短快照，不保存原始 query 或模型响应元数据 |
| Flyway/Docker/并发前端改动复核 | 未修改迁移、Docker 数据或前端文件；工作区其他改动未纳入本切片 |

## 未完成清单

1. Redis-backed SSE 重放与心跳。
2. 完整知识发布/停用一致性、正式 ES alias/mapping 验收。
3. 真实 Chat/SSE HTTP、provider、Embedding、ES 与 C 端联调；百炼额度仍是外部阻断。
4. 游客反馈与删除后匿名指标等后续边界。
