# 今日完成报告（2026-10-12）· 后端 Day33E 商品索引确认与 search_version 回写

## 完成内容

- [x] 新增 Catalog 应用层 `ProductSearchVersionService` 与 JDBC 端口，只有商品当前 `version >= appliedVersion` 时才允许确认。
- [x] `search_version` 使用 `GREATEST` 单调写入，不改变商品业务 `version` 或 `updated_at`。
- [x] `ProductOutboxCompletionService` 在短事务内校验 lease token、确认 Catalog 版本、完成 `ops_outbox_event=PUBLISHED` 和 `ops_index_job=SUCCEEDED/DONE`；任一步失败整体回滚。
- [x] `STALE` ES 结果可以结束当前事件，但不虚构 Catalog 已确认版本；旧 claim、过期 token、降级后的 worker 均不能确认。
- [x] 成功确认接口只接受已验证的 `WriteOutcome` 和不小于事件版本的 appliedVersion；远程 Embedding/ES 调用仍由后续 worker 在事务外执行。

## 验证

- 主应用单元/架构回归：**202 项通过**，失败/错误/跳过为 0。
- 隔离 MySQL 8.0.36 `integration.ProductOutboxRepositoryIT`：**15 项通过**，失败/错误/跳过为 0。
- 覆盖成功确认、`search_version` 不倒退、STALE 不回写、旧租约拒绝、确认事务回滚和 V9→V10 Flyway 升级。
- 首次架构测试发现集成夹具直接从 `search` 测试包装配 `catalog.infrastructure`，已将测试移至 `integration` 包；生产依赖方向保持 `search.application → catalog.application`，未放宽 ArchUnit。
- `git diff --check` 通过；未暂存用户前端/文档文件，本地 `backend/deploy/.env` 未被跟踪。

## 当前边界

这一步完成了“ES 已写入并 read-back 后如何安全确认”的数据库和应用边界，还没有接入真正的商品 worker 调度、Embedding provider 或公开搜索 API。百炼 `text-embedding-v4` 目前仍因 `AllocationQuota.FreeTierOnly` 未取得向量，1024 仍是候选维度，不能宣称正式商品索引已发布。

## 下一步

- [ ] 将商品快照装配、Embedding、版本化 ES upsert/delete/read-back 接入租约 worker。
- [ ] 增加 worker 失败分类到 `ProductIndexFailure`，接入本轮已完成的 retry/dead/confirm 边界。
- [ ] 完成商品全量重建和 BM25/kNN/RRF API，再进行 C 端联调。
