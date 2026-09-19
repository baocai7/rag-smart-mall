# 外部模型供应商候选评审

> 调研日期：2026-09-19
> 状态：候选结论，不等同于 OQ-01/OQ-02 最终批准

## 1. 候选结论

| 维度 | 阿里云百炼 | SiliconFlow |
|---|---|---|
| 建议角色 | 首测候选 | 备选/对照 |
| Chat 协议 | 支持 OpenAI-compatible；`qwen-plus` 支持流式、Function Calling、结构化输出 | 官方提供 OpenAI 对话接口、流式输出、Function Calling 和 JSON 模式 |
| Embedding | `text-embedding-v4`；支持 64-2048 自定义维度 | `/v1/embeddings`；Qwen3 Embedding 支持多档维度，含 1024 |
| 区域 | 官方列出北京、新加坡、中国香港等，按模型能力页面选择 | 中国境内平台；具体计算区域/数据路径需在账号合同中确认 |
| 当前公开价格 | `qwen-plus` 在北京区域、输入不超过 128k 时，非思考输入 0.8 元/百万 token、输出 2 元/百万 token；`text-embedding-v4` 文本输入 0.5 元/百万 token | 模型单价随库存和控制台变化，本次不从非官方聚合页抄录，创建 Key 前截图留证 |
| 当前公开限流 | `qwen-plus` 页面列出 RPM 30000/TPM 5000000；`text-embedding-v4` 列出 RPM 1800/TPM 1200000 | 官方接口定义 429/503/504 和 trace header；账号实际限流需用控制台与探针确认 |
| 数据条款 | 需按所选区域和账号协议确认输入输出保留、训练使用和跨境条款 | 官方隐私政策称 API 业务输入输出不长期存储、不用于训练，推理后销毁或不可恢复；日志和内容安全审核仍存在 |
| 主要风险 | 稳定别名可能映射新快照；必须记录实际版本，正式实验优先冻结快照 | 模型库存和价格变化；不同开源模型行为不一致，需固定模型全名和版本 |

价格和限流是 2026-09-19 官方页面快照，仅用于 Day 02 候选筛选。最终论文和预算必须引用探针时有效的控制台/官方页面，不把促销价当长期承诺。

## 2. 推荐首测配置

| 项目 | 候选值 | 冻结状态 |
|---|---|---|
| Provider | Alibaba Cloud Model Studio / DashScope | CANDIDATE |
| Region | 华北 2（北京） | CANDIDATE |
| Chat model | `qwen-plus` | CANDIDATE；Day 03 记录实际版本 |
| Embedding model | `text-embedding-v4` | CANDIDATE |
| Dimension | `1024` | CANDIDATE；以实测返回为准 |
| Monthly hard limit | 100 元 | DEFAULT_ASSUMPTION；待项目负责人确认 |
| Protocol | OpenAI-compatible adapter | 需用探针验证字段、SSE 和错误响应 |

## 3. 必测差异

- 流式响应是否严格使用 `data:` 和 `[DONE]`，usage 位于哪个事件。
- 结构化输出、工具调用与 Spring AI OpenAI adapter 的字段差异。
- `dimensions=1024` 是否被服务端接受且每次返回一致。
- 批量 Embedding 输入数量、单条 token 限制和失败时是否整批失败。
- 401、400、429、503、504 的错误 JSON、trace header 与 `Retry-After`。
- 稳定别名升级是否提前通知；实验阶段是否应切换固定快照。
- Prompt/输出、调用日志、内容安全审核和故障排查数据的保留边界。

## 4. 官方来源

### 阿里云百炼

- `qwen-plus` 模型规格、能力、价格和限流：<https://help.aliyun.com/zh/model-studio/qwen-plus>
- `text-embedding-v4` 规格、64-2048 维、价格和限流：<https://help.aliyun.com/zh/model-studio/text-embedding-v4>
- OpenAI-compatible Embedding 接口：<https://help.aliyun.com/zh/model-studio/embedding-interfaces-compatible-with-openai>

### SiliconFlow

- 平台能力与 OpenAI 协议说明：<https://docs.siliconflow.cn/docs/userguide/introduction>
- Embedding API、模型输入限制和维度：<https://docs.siliconflow.cn/docs/api/embeddings-post>
- Chat Completions API：<https://docs.siliconflow.cn/docs/api/chat-completions-post>
- 隐私政策：<https://docs.siliconflow.cn/docs/legals/privacy-policy>

## 5. 审批边界

本评审批准“优先用百炼做 Day 03 探针”，不批准建立正式 ES mapping，也不关闭 OQ-01/OQ-02。最终关闭需要：100 次实测报告、实际维度、费用估算、数据条款记录和导师确认。
