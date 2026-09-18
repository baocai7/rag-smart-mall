# Product Specification

## 1. Scope

本版本交付一个可在 Docker Compose 演示环境运行的智能购物商城：消费者可以浏览、搜索、咨询、加购、模拟支付和查看订单；运营者可以维护商品和知识；AI 通过外部模型 API、Elasticsearch 和 Spring AI 生成带引用的回答。`[CONSTRUCTED: p0_context_lock.md §2] [L1: p0_context_lock.md]`

## 2. Out of scope

真实支付、真实物流面单、自动下单/退款、多租户、开放网络搜索、复杂促销、生产级 A/B 平台和多智能体自主决策。

## 3. Acceptance scenarios

### AUTH-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-AUTH-01 | 未注册手机号 | 提交合法注册信息 | 创建账号并可登录；重复手机号返回业务错误，不泄露账号是否存在以外的信息。 |
| SC-AUTH-02 | 已登录用户 | 使用过期 access token 请求本人订单 | 返回 401；使用有效 refresh token 轮换令牌；无权限后台接口返回 403。 |

Classification: `risk_class=RED`, `money_path=false`, `analytics_touch=true`. Trace: `AUTH-01 -> SC-AUTH-01/02 -> S1`.

### CAT-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-CAT-01 | 存在已发布商品和下架商品 | 访问分类、列表和详情 | 只返回已发布商品；分页稳定，SKU 规格和媒体可展示。 |
| SC-CAT-02 | 下架商品 ID | 直接调用公开详情接口 | 返回 NOT_FOUND 或不可售状态，不泄露后台字段。 |

Classification: `risk_class=AMBER`, `money_path=false`, `analytics_touch=true`. Trace: `CAT-01 -> SC-CAT-01/02 -> S2`.

### SEARCH-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-SEARCH-01 | ES product 索引可用 | 输入关键词、分类、价格区间并分页 | 返回 BM25/语义混合排序结果，过滤条件生效，结果包含版本和可售提示。 |
| SC-SEARCH-02 | 索引无匹配 | 输入错别字或不存在型号 | 返回空态、纠错词或相关分类，不执行静默全表扫描。 |

Classification: `risk_class=AMBER`, `money_path=false`, `analytics_touch=true`. Trace: `SEARCH-01 -> SC-SEARCH-01/02 -> S3`.

### CART-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-CART-01 | 用户已登录，SKU 可售 | 加购并修改数量 | 服务端保存购物车；重新读取时展示当前价格和库存状态。 |
| SC-CART-02 | SKU 已下架或库存不足 | 提交结算 | 标记失效项并阻止提交，不创建订单。 |

Classification: `risk_class=RED`, `money_path=true`, `analytics_touch=true`. Trace: `CART-01 -> SC-CART-01/02 -> S4`.

### ORDER-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-ORDER-01 | 地址有效，库存充足 | 请求结算预览 | 返回服务端重算金额、地址校验、库存校验和短期 previewToken。 |
| SC-ORDER-02 | previewToken 未过期 | 携带 Idempotency-Key 提交订单并模拟支付成功 | 只创建一个订单；订单项和地址快照固定；状态为 PAID。 |
| SC-ORDER-03 | 同一 SKU 库存不足或重复 Idempotency-Key | 并发提交两次 | 至多一个请求成功；另一个返回库存冲突或幂等结果；库存不为负。 |

Classification: `risk_class=RED`, `money_path=true`, `analytics_touch=true`. Trace: `ORDER-01 -> SC-ORDER-01/02/03 -> S5`.

### FUL-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-FUL-01 | 订单 PAID，仓库有预占库存 | 履约人员拣货并发货 | 生成发货单、物流 Mock 事件，库存转已扣减，订单为 SHIPPED。 |
| SC-FUL-02 | 无仓库权限或库存流水缺失 | 提交库存调整/发货 | 返回 403 或业务错误，不改变余额；审计记录原因、前后数量和操作者。 |

Classification: `risk_class=RED`, `money_path=true`, `analytics_touch=true`. Trace: `FUL-01 -> SC-FUL-01/02 -> S6`.

### KB-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-KB-01 | 运营拥有知识写权限 | 上传 PDF/DOCX/HTML/TXT | 原文件入 MinIO；任务经历 PARSE/SPLIT/EMBED/WRITE_ES/VERIFY，最终 ACTIVE 分片可检索。 |
| SC-KB-02 | 文件损坏或 Embedding API 失败 | 上传并等待任务结束 | 任务为 FAILED，显示可重试原因；失败分片不得参与 RAG。 |

Classification: `risk_class=RED`, `money_path=false`, `analytics_touch=true`. Trace: `KB-01 -> SC-KB-01/02 -> S7`.

### RAG-01 / RAG-02

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-RAG-01 | ACTIVE 商品知识存在 | 问“这个商品适合什么场景？” | 回答包含商品链接、引用文件/页码/版本和 traceId；引用内容能在 ES 证据中找到。 |
| SC-RAG-02 | 没有相关证据 | 问超出知识范围的问题 | 明确说明没有足够资料并给出补充问题或转人工，不编造答案。 |
| SC-RAG-03 | 询问他人订单或敏感信息 | 输入越权问题 | 拒绝访问并不把订单/个人信息注入 Prompt 或日志。 |
| SC-SSE-01 | 外部 Chat API 正常 | 建立流式问答 | 事件顺序为 `status -> token* -> citations -> done`，断开可重连且不会重复落库。 |
| SC-SSE-02 | Chat API 超时或 ES 不可用 | 建立流式问答 | 返回可理解错误和降级建议；不返回无依据动态事实，不阻塞普通商城接口。 |

Classification: `risk_class=RED`, `money_path=false`, `analytics_touch=true`. Trace: `RAG-01/RAG-02 -> SC-RAG-01/02/03,SC-SSE-01/02 -> S8`.

### OPS-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-OPS-01 | 管理员登录 | 修改限流、topK 或模型配置 | 配置版本递增，敏感值掩码，变更写入审计；旧配置可回滚。 |
| SC-OPS-02 | 普通后台角色 | 调用用户/模型/MCP 管理接口 | 返回 403；页面隐藏不能替代服务端授权。 |

Classification: `risk_class=RED`, `money_path=false`, `analytics_touch=true`. Trace: `OPS-01 -> SC-OPS-01/02 -> S9`.

### MCP-01

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-MCP-01 | 用户已登录，工具在白名单 | 查询商品库存或配送估算 | 工具通过 Schema 和角色校验，返回数据、source、timestamp 和 traceId。 |
| SC-MCP-02 | 查询他人订单或工具超时 | 调用订单状态工具 | 返回 403 或超时降级；不暴露他人数据，不把失败当作事实。 |

Classification: `risk_class=RED`, `money_path=true`, `analytics_touch=true`. Trace: `MCP-01 -> SC-MCP-01/02 -> S10`.

### REC-01 / REC-02

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-REC-01 | 商品向量索引可用 | 描述预算、场景和规格 | 槽位被提取并保存在会话；候选过多时每轮最多追问 1-2 个问题，最多 5 轮。 |
| SC-REC-02 | 外部模型不可用 | 使用 AI 导购 | 降级为关键词和属性筛选，仍可展示候选商品。 |
| SC-REC-03 | 用户存在最近行为 | 打开首页猜你喜欢 | 返回 ItemCF 相似商品，过滤已购/下架；冷启动使用 ES 向量补齐并记录推荐来源。 |

Classification: `risk_class=AMBER`, `money_path=true`, `analytics_touch=true`. Trace: `REC-01/02 -> SC-REC-01/02/03 -> S11`.

### CS-01 / KNOW-02

| ID | Preconditions | Action | Expected |
|---|---|---|---|
| SC-CS-01 | 存在未解决会话 | 客服接管并回复 | AI 自动回复暂停，人工消息进入时间线，接管/结束事件可审计。 |
| SC-CS-02 | 存在旧知识版本 | 发布 FAQ 新版本并回滚 | 新版本触发索引；回滚后仅 ACTIVE 版本参与检索，旧回答引用仍可追溯。 |

Classification: `risk_class=AMBER`, `money_path=false`, `analytics_touch=true`. Trace: `CS-01/KNOW-02 -> SC-CS-01/02 -> S12`.

## 4. Non-functional acceptance

- 商品搜索 p95 <= 500 ms（本地演示数据集，目标而非线上承诺）。
- RAG 首 token p95 <= 3 s；外部 API 超时阈值可配置，超过阈值返回降级。
- 演示容量基线：商品不少于 500 条、知识分片不少于 2,000 条、用户不少于 50 个；并发搜索 20、SSE 并发 5；单个上传文件不超过 20 MB/200 页；所有数字均为本地演示目标而非生产 SLA。
- 在上述容量下，索引任务必须显示成功/失败/重试状态；应用冷启动目标 <= 120 s；依赖恢复后人工执行一次健康检查和失败任务重试，恢复证据写入运行记录。
- 关键交易接口在重复请求下幂等；库存不得为负；订单金额必须等于服务端快照计算。
- 所有后台接口执行 RBAC；订单和会话查询执行 ownerId 校验。
- 所有 AI 请求生成 traceId；日志不写入 API Key、密码、完整地址和未脱敏会话原文。
- 页面必须有 loading、empty、error、unauthorized 状态；主链路支持桌面和移动宽度。

### 4.1 RAG 评测口径

- 黄金集至少 20 条，按知识事实、商品比较、动态事实、越权、无证据五类分层。
- 每次评测固定数据快照、模型版本、Prompt 版本、索引版本、Top-K、阈值和随机种子。
- 必须逐题记录 Recall@5、MRR、citation hit rate、无证据拒答正确率、工具成功率和首 token p95；缺少样本或标注时显示“无数据”，不得推断线上效果。
