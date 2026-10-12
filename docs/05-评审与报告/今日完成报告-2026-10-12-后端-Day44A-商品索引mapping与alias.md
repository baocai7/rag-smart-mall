# 今日完成报告（2026-10-12）· 后端 Day44A 商品索引 mapping 与 alias

## 完成范围

完成 `BE-SEARCH-001` 的可独立验收切片：为商品搜索读模型增加版本化 Elasticsearch mapping、IK analyzer、向量维度门禁和 `product_read` alias 发布边界。实现只创建可重建的 ES 读模型，不修改 MySQL/Flyway，不把 ES 当作价格、库存或订单事实源。

## 实现内容

- 新增 `ProductSearchIndexProperties`，配置 `PRODUCT_INDEX_VERSION`、`MODEL_EMBEDDING_DIMENSIONS` 和 `PRODUCT_INDEX_ANALYZER`。
- 新增 `ProductSearchIndexProvisioner`：
  - 物理索引命名为 `{prefix}_product_v{version}`，读取别名为 `{prefix}_product_read`；
  - 未锁定 Embedding 维度时在创建索引前拒绝；
  - `dynamic=strict`，商品标题/副标题/卖点/描述使用 IK，属性和 SKU 摘要使用 nested，价格使用 scaled_float，向量使用 cosine/HNSW；
  - 发现现有 mapping 不兼容时拒绝复用，不自动修改或删除索引；
  - alias 切换只允许同一商品索引命名空间，并保持 provisioning 与发布分离。
- 默认知识索引 analyzer 改为 `ik_smart`，与已验证的 ES IK 镜像保持一致。

## 验证

- `ProductSearchIndexContractTests`、`ProductSearchIndexProvisionerTests` 通过。
- `ProductSearchIndexProvisionerIT` 通过：在一次性 `smart-mall-elasticsearch:8.15.3-ik` 容器中创建 mapping，读取 `ik_smart` 中文分词结果，验证 2 维测试向量 mapping 和 `product_read` alias。
- `git diff --check` 和敏感信息扫描通过；测试容器由 Testcontainers 自动清理，未触碰现有 ES 数据卷。

## 当前剩余工作

- [ ] 商品 ProductIndexAssembler、Outbox worker 和版本防旧事件 upsert。
- [ ] BM25/kNN、结构化过滤和 RRF 接入 `/api/v1/search`；ES 故障返回 503，不回退 MySQL 全表扫描。
- [ ] `ai_retrieval_hit`、citation 快照、Chat/SSE 和 C 端联调。
- [ ] 用户在本机 `backend/deploy/.env` 配置百炼 Key 后，执行真实 `text-embedding-v4` smoke/100 次探针并冻结实测维度；当前 1024 仍来自文档候选配置。

## 提交边界

本切片不修改已发布 Flyway，不删除或重建 Docker 数据卷，不提交 `.env`、Key、前端并行文件或用户文档改动。
