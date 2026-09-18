# P3 Product Spec

## 1. Requirement convention

每条需求包含：`risk_class`（GREEN/AMBER/RED）、`money_path`、`analytics_touch`、Owner、Status、Verification 和 `Trace: requirement-id -> scenario-id -> slice-id`。P0 需求必须覆盖成功和失败场景；P1 需求允许在 P0 稳定后交付。完整属性登记见 `requirements-register.md`，端到端追踪见 `traceability-matrix.md`。

## 2. P0 requirements

| ID | Requirement | Classification | Trace |
|---|---|---|---|
| AUTH-01 | 用户可注册、登录、退出和刷新会话；用户名/手机号唯一，密码使用 BCrypt，接口返回统一错误码。 | RED / false / true | AUTH-01 -> SC-AUTH-01,SC-AUTH-02 -> S1 |
| CAT-01 | 游客和用户可浏览已发布分类、品牌、商品、SKU 和详情；下架商品不得通过公开接口读取。 | AMBER / false / true | CAT-01 -> SC-CAT-01,SC-CAT-02 -> S2 |
| SEARCH-01 | 支持关键词、分类、品牌、价格区间、可售状态、分页和排序；无结果时返回纠错或分类建议。 | AMBER / false / true | SEARCH-01 -> SC-SEARCH-01,SC-SEARCH-02 -> S3 |
| CART-01 | 用户可加入、修改、删除和勾选购物车；服务端重新校验 SKU 状态、价格和库存。 | RED / true / true | CART-01 -> SC-CART-01,SC-CART-02 -> S4 |
| ORDER-01 | 用户可预览结算、提交订单、模拟支付并查看订单；金额由服务端重算，建单支持幂等。 | RED / true / true | ORDER-01 -> SC-ORDER-01,SC-ORDER-02,SC-ORDER-03 -> S5 |
| FUL-01 | 运营可处理待履约订单、库存预占/释放/扣减、发货和物流 Mock；库存不得为负。 | RED / true / true | FUL-01 -> SC-FUL-01,SC-FUL-02 -> S6 |
| KB-01 | 运营可上传 PDF/DOCX/HTML/TXT，系统解析、切分、向量化、写入 ES，并展示任务状态和失败原因。 | RED / false / true | KB-01 -> SC-KB-01,SC-KB-02 -> S7 |
| RAG-01 | 用户可进行商品知识问答、比较和选购咨询；回答只能使用 ACTIVE 证据，返回引用和 traceId。 | RED / false / true | RAG-01 -> SC-RAG-01,SC-RAG-02,SC-RAG-03 -> S8 |
| RAG-02 | AI 接口通过 SSE 返回检索状态、文本片段、引用、工具摘要和完成状态；外部模型失败时给出可理解降级。 | RED / false / true | RAG-02 -> SC-SSE-01,SC-SSE-02 -> S8 |
| OPS-01 | 管理员可维护后台账号、角色、系统开关、模型配置和任务状态，并记录审计。 | RED / false / true | OPS-01 -> SC-OPS-01,SC-OPS-02 -> S9 |

## 3. P1 requirements

| ID | Requirement | Classification | Trace |
|---|---|---|---|
| MCP-01 | 提供商品实时信息、本人订单状态、配送估算三个只读工具；调用前校验 Schema、角色和 ownerId，结果带 timestamp。 | RED / true / true | MCP-01 -> SC-MCP-01,SC-MCP-02 -> S10 |
| REC-01 | AI 导购从用户文本提取品类、预算、场景、规格和排除条件，最多追问 5 轮，再通过向量召回 + RAG 输出 Top-3 推荐。 | AMBER / true / true | REC-01 -> SC-REC-01,SC-REC-02 -> S11 |
| REC-02 | 首页猜你喜欢按最近行为查询 ItemCF 相似商品，过滤已购/下架商品，冷启动时用 ES 向量补齐。 | AMBER / true / true | REC-02 -> SC-REC-03 -> S11 |
| CS-01 | 客服可查看咨询队列、人工接管、维护 FAQ、标注质量问题并运行黄金集评测。 | AMBER / false / true | CS-01 -> SC-CS-01,SC-CS-02 -> S12 |
| KNOW-02 | 知识源支持 draft/active/retired 版本、回滚和索引重建；旧引用仍可追溯。 | AMBER / false / true | KNOW-02 -> SC-KNOW-01 -> S7 |

## 4. User stories and job stories

- US-01 消费者：当我不了解商品差异时，我希望用自然语言描述预算和场景，以便得到带来源的候选商品。
- US-02 消费者：当我询问“现在是否有货”时，我希望看到实时查询时间，以便知道答案是否新鲜。
- US-03 消费者：当我结算时，我希望系统重新计算金额和库存，以便避免前端数据造成错误订单。
- US-04 商品运营：当我发布新说明书时，我希望看到解析和索引进度，以便确认 AI 已经使用新知识。
- US-05 客服：当 AI 回答不准确时，我希望接管会话并标注问题类型，以便形成 FAQ 和评测闭环。
- US-06 项目评审者：当我复现系统时，我希望从登录到订单再到 RAG 问答都可重复，以便验证毕业设计成果。

## 5. Business rules

1. 只有 `ON_SALE` 且存在可售 SKU 的商品可出现在前台和商品索引。
2. 结算金额、库存和订单归属永远以后端查询为准；前端金额、库存和 userId 不可信。
3. 订单建单、库存预占、订单项快照、地址快照和状态日志必须在同一事务内完成。
4. 只有知识版本 `ACTIVE` 且索引任务校验通过的分片可参与 RAG。
5. 外部 Chat/Embedding API 的密钥不得进入数据库、日志或前端；模型超时必须可降级。
6. MCP 默认只读；工具输入和输出必须通过 JSON Schema，订单查询必须校验当前用户归属。
7. AI 无证据时必须拒答、澄清或转人工，不能输出无引用的确定性动态事实。
8. 高风险操作（全量索引、权限变更、Prompt/MCP 发布）需要确认文本并写审计。

## 6. Acceptance scenario index

完整场景、前置条件、动作、期望结果见 `spec.md`。本文件只维护需求到场景到切片的追踪关系，避免在多个文件重复定义验收逻辑。
