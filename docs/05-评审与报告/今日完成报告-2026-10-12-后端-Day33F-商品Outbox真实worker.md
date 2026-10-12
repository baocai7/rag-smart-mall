# 今日完成报告（2026-10-12）· 后端 Day33F 商品 Outbox 真实 worker

## 完成内容

- [x] 增加商品索引 worker：领取带 lease token 的商品 Outbox 后，重新读取当前 Catalog 快照，再在事务外执行 Embedding/Elasticsearch 写入。
- [x] 商品当前版本高于事件版本时，按当前事实装配文档；延迟删除不会覆盖重新上架商品，停售商品写入无向量 tombstone。
- [x] 将 Embedding 配额不足、维度不匹配、Embedding 不可用、非法商品文档和 Elasticsearch 不可用映射到明确失败类型，并复用有界重试/dead 规则。
- [x] 只有 ES 写入并 read-back 校验成功后，才在短事务内确认 Outbox、登记 `ops_index_job` 完成并单调回写 `mall_product.search_version`。
- [x] 保持生产代码不输出远端响应体或密钥；测试使用合成向量，不调用百炼，不写开发索引。

## 验证

- 主应用 Maven 回归：**206 项通过**，失败/错误/跳过为 0。
- `ProductOutboxWorkerIT`：**4 项通过**，覆盖正常 upsert、停售 tombstone、延迟删除后重新上架、配额失败不确认且不写向量。
- `ProductOutboxRepositoryIT`：**15 项通过**；`CatalogProductIndexQueryIT`：**5 项通过**；`ProductIndexStoreIT`：**3 项通过**。
- Flyway V1→V10 在隔离 MySQL 8.0.36 上成功；ES 8.15.3 + IK 物理索引 mapping 和 external version 校验通过。
- 测试隔离修正：每个 worker 用例重建物理索引，避免 `delete_by_query` 留下 ES external-version tombstone 影响后续用例。
- `git diff --check` 通过；本地 `backend/deploy/.env` 未被跟踪，未暂存前端生成物和学校文档。

## 当前边界与未完成清单

- [ ] 百炼 `text-embedding-v4` 真实额度仍待用户在控制台处理；当前不能以合成向量关闭 OQ-02，也不能发布正式向量索引。
- [ ] 商品全量重建、BM25/kNN/结构化过滤/RRF 搜索 API 和公开 C 端联调仍未完成。
- [ ] 知识索引调度器、检索命中/citation、Chat/SSE 仍按 Day40–50 计划推进。
