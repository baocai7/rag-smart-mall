# 外部模型供应商契约（v1.1）

## 1. 范围

首期采用一个外部 Chat API 和一个外部 Embedding API，优先使用 OpenAI-compatible 协议；系统保留 adapter，但不承诺多供应商并行运行。API Key 只能来自环境变量或密钥文件指针。

## 2. 配置登记

| 字段 | 要求 | 状态 |
|---|---|---|
| provider/baseUrl | 供应商名称、端点和协议版本 | OQ-01，项目负责人确认 |
| chatModel | 模型名称、上下文窗口、结构化输出能力 | OQ-01，项目负责人确认 |
| embeddingModel | 模型名称、版本和语言支持 | OQ-02，项目负责人确认 |
| dimension | 向量维度；当前建议 1024 | OQ-02，首次建索引前锁定 |
| timeoutMs | Chat、Embedding 分别配置 | 建议 3000/5000，实测后确认 |
| retryPolicy | 最大重试、退避、可重试错误 | 最多 2 次，不重试鉴权/参数错误 |
| rateLimit/budget | 每分钟请求、每日 token、预算上限 | OQ-01，项目负责人确认 |
| region/dataRetention | 数据区域和供应商保留政策 | OQ-01，安全负责人确认 |

## 3. 运行规则

### 2026-10-12 供应商选择补记

用户已选择百炼 `text-embedding-v4`；当前兼容地址为 `https://dashscope.aliyuncs.com/compatible-mode/v1`，候选维度为 1024。
Key 只从本机 `backend/deploy/.env` 的 `MODEL_EMBEDDING_API_KEY` 读取。用户已配置 Key；2026-10-12 真实单条和四条批量 smoke 均返回 `400 AllocationQuota.FreeTierOnly`，未取得向量。联通请求已执行，但维度实测、模型档案激活和 OQ-02 关闭均未完成。用户需确认同区域 Key、免费额度和调用策略；系统不得自动关闭“仅使用免费额度”或充值。
本文不登记密钥；不得把候选维度或隔离容器中的合成测试向量当作 provider 验收证据。Chat 供应商/模型不由 Embedding 选择自动确定。

1. Chat API 超时或限流时，P0 RAG 进入 `DEGRADED`/`REFUSED`，不能编造事实；AI 导购可降级为筛选表单。
2. Embedding 返回维度与 `dimension` 不一致时，任务立即 `FAILED`，不得写入当前索引。
3. 更换 Embedding 模型或维度必须创建新索引版本，完成数量/hash 校验后再切换 alias。
4. 每次 AI 请求 trace 记录 provider、model、modelVersion、promptVersion、indexVersion、耗时和终态，不记录 API Key、完整地址或未脱敏敏感信息。
5. 供应商切换必须提交 `CR`，评估 Prompt、上下文、评测结果、成本和排期影响。
6. Embedding 的 `AllocationQuota.FreeTierOnly` / `insufficient_quota` 转为明确的 `MODEL_QUOTA_EXHAUSTED` 类型异常，不自动重试，不保留原始 provider 正文；未接入 API/任务终态前，不宣称前端错误链路已完成。

## 4. 关闭证据

- 脱敏配置示例。
- 20 条黄金问题在同一配置下的运行记录。
- 一次全量知识索引和维度校验记录。
- 供应商/Embedding 变更时的新索引迁移演练。
