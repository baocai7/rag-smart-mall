# 今日完成报告（2026-10-11）· 后端 Day40 Embedding 适配器与 ES 索引契约

项目：RAG 智能购物商城
工程：`backend/smart-mall-app`

## 一、本次完成内容

- 新增 OpenAI-compatible Embedding 适配器：支持模型名、API 地址、API Key、批大小、超时和有限重试配置；API Key 只从环境变量读取，不写入日志或仓库。
- 新增向量维度契约和有限值校验：provider 返回数量不一致、维度不一致、非数字或非有限向量都会拒绝，禁止写入后续索引。
- 新增版本化 `knowledge_chunk` 索引契约：`{prefix}_knowledge_chunk_v{version}`，读别名为 `{prefix}_knowledge_active`；mapping 使用 `dense_vector`、HNSW、cosine，并保存来源、版本、页码和 hash 元数据。
- 新增索引 provisioner：物理索引创建与 alias 切换通过 Elasticsearch 原子 alias 操作完成，维度未锁定时拒绝 provision。
- 开发环境默认使用 ES 内置 `standard` analyzer；可通过 `KNOWLEDGE_INDEX_ANALYZER=ik_smart` 切换，但未安装 IK 时会由 ES 明确拒绝，不伪造成功。

## 二、配置入口

```text
MODEL_EMBEDDING_BASE_URL
MODEL_EMBEDDING_API_KEY
MODEL_EMBEDDING_NAME=text-embedding-v4
MODEL_EMBEDDING_DIMENSIONS=1024
MODEL_EMBEDDING_TIMEOUT=5s
MODEL_EMBEDDING_MAX_BATCH_SIZE=32
MODEL_EMBEDDING_MAX_RETRIES=2
KNOWLEDGE_INDEX_VERSION=1
KNOWLEDGE_INDEX_ANALYZER=standard
```

真实 Key 不进入 Git。当前数据库种子中的 `configured-embedding-model` 仍是禁用占位档案；在完成 provider 探针和维度实测前，不得直接启用它。

## 三、验证

- `EmbeddingContractTests`：3/3 通过。
- `KnowledgeSearchIndexContractTests`：3/3 通过。
- `SmartMallApplicationTests`：6/6 通过。
- Java 21 下 Maven 编译通过。
- Docker 只读核验：MySQL 8.0.36、Redis 7.2.14、Elasticsearch 8.15.3、MinIO 均运行；ES 集群为 `green`。
- ES 当前未安装 IK 插件；`ik_smart` 分析请求返回 `failed to find global analyzer [ik_smart]`，因此当前开发配置保持 `standard`。

## 四、尚未完成与边界

- 尚未使用真实 API Key 执行 provider 探针和 100 条样本验证；因此不能把外部模型可用性宣称为已验收。
- 尚未执行真实知识文件的 Embedding→bulk 写入→数量/hash 核验流水线；本切片只提供适配器和索引契约，未登记 `ai_knowledge_chunk` 为 `INDEXED`。
- `ik_smart` 仍需安装与 ES 8.15.3 匹配的插件，或由项目负责人确认继续使用 `standard` 作为中文开发检索方案。
- 未修改已发布 Flyway、未删除 Docker 数据卷、未写入密钥。
