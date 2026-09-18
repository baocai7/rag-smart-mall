# 《智能购物商城设计与实现》PRD 多视角评审报告

## 1. 评审结论

**Reviewer verdict：REVISE**

当前 PRD 的产品覆盖面已经达到“可进入需求冻结讨论”的水平，但还不宜直接作为最终开发基线或导师终稿。主要阻塞项不是功能数量，而是部分需求尚未形成可执行的约束：外部模型与 Embedding 参数未冻结，P0/P1 的边界存在表达漂移，推荐行为数据的隐私和生命周期不完整，RAG 质量指标缺少数据集规模与判定方法，非功能指标缺少并发、容量、可用性和错误预算定义。

本报告从七个视角独立检查：产品负责人、需求工程师、系统架构师、AI/RAG 评审者、安全与隐私评审者、测试与验收评审者、毕业设计导师/答辩评审者。问题按 `P0`（阻塞开发或验收）、`P1`（重要但可在冻结前修订）、`P2`（增强项）标记。`P0` 问题关闭前，建议 Gate 1 结论保持 `REVISE`。

`[CONSTRUCTED: multi-perspective review of PRD and handoff artifacts] [L1: PRD.md]`

## 2. 评审范围与证据

| Item | Value |
|---|---|
| Review target | `PRD.md` v1.0，约 957 行 |
| Cross-checked | `spec.md`、`p3_product_spec.md`、`data-model.md`、`contracts/`、`slices.json`、`design-gate.json` |
| Product context | Spring AI + Elasticsearch + RAG 智能购物商城毕业设计 |
| Model boundary | 外部 Chat API + 外部 Embedding API，不使用 Ollama |
| Review standard | 完整性、一致性、可验证性、可实现性、安全性、论文可答辩性 |
| Missing evidence | 真实用户行为、线上漏斗、最终模型供应商、Embedding 模型、API 限额和 SLA |

现有项目文档是本周期内部来源，默认使用 `[L2]`；当前会话中关于“不使用 Ollama、改用 API”的要求是 `[L0]`，覆盖旧文档中的 Ollama 表述。`[FOUND: p1_research_base.md F-08-F-09] [L1: p1_research_base.md]`

## 3. Gate brief

状态：**AMBER/REVISE**。PRD 已经完整描述商城、RAG、推荐、MCP、后台和验收主线，足以指导下一轮需求澄清；但在进入实现冻结前，必须先关闭模型参数、北极星指标和推荐数据合规三个决策。最高风险是把“外部 API 可配置”误读成“任何 API 都能直接替换”：不同模型的上下文窗口、Embedding 维度、结构化输出能力和限流策略会直接改变 ES mapping、Prompt、评测结果和预算。第二个风险是推荐行为表和会话数据只描述了采集，没有明确同意、保留期限、删除/匿名化和数据导出边界。第三个风险是 RAG 的质量目标虽然列出 Recall@5、引用命中率和拒答正确率，但缺少黄金集规模、标注者、统计口径和最低样本数，答辩时容易把演示结果说成普遍结论。建议先完成 P0 修订，再让 P1 推荐、MCP 和客服能力按切片推进。`[CONSTRUCTED: findings across review perspectives] [L1: PRD.md]`

## 4. Claim manifest

| Claim | Tag | Source | Depends on |
|---|---|---|---|
| PRD 覆盖 11 个模块、8 类参与者和完整功能矩阵 | FOUND | `[L1: PRD.md:81,172,634]` | Completeness assessment |
| 当前模型边界是不使用 Ollama、使用外部 API | FOUND | `[L0: current conversation]` | Architecture review |
| 最终 Chat API、Embedding 供应商和维度未冻结 | NEEDS-CONFIRMATION | `[L1: PRD.md:624-631]` | P0 finding R-01 |
| 订单、库存、RAG 引用和 MCP ownerId 已定义核心不变量 | FOUND | `[L1: PRD.md:258-304,537-568]` | Transaction/security assessment |
| 推荐行为存在采集与 ItemCF 计算路径 | FOUND | `[L1: PRD.md:424-453]` | Recommendation assessment |
| 线上转化效果尚无证据 | NEEDS-CONFIRMATION | `[L1: PRD.md:465-476,624-631]` | Thesis claims |

## 5. P0 findings: must revise before freeze

### R-01 外部模型契约未冻结

**视角**：系统架构 + AI/RAG。  
**位置**：[PRD.md:63-79](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:63)、[PRD.md:624-631](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:624)。

PRD 规定使用外部 Chat API 和 Embedding API，但没有冻结供应商兼容协议、模型名、上下文窗口、Embedding 维度、批量上限、超时、重试、预算和数据区域。Embedding 维度还被多个地方暂定为 1024；这会直接决定 ES mapping 和索引能否重建。

**影响**：不能完成模型配置、索引 mapping、Prompt 结构化输出和性能预算；开发者可能选择互不兼容的 API。

**必须修改**：增加“模型供应商配置契约”表，至少包含 `provider`、`baseUrl`、`chatModel`、`embeddingModel`、`dimension`、`contextWindow`、`timeoutMs`、`retryPolicy`、`monthlyBudget`、`region`；将 1024 改为“锁定值”或“未决值”，二选一，不允许同时作为 mapping 约束又作为待确认项。

**验收**：给出一份脱敏配置示例；在同一套配置下完成 20 条黄金问题和一次全量知识索引；模型切换时明确是否需要重建索引。

### R-02 P0/P1 范围在推荐和 MCP 上存在决策漂移

**视角**：产品负责人 + 需求工程。  
**位置**：[PRD.md:35-50](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:35)、[PRD.md:397-465](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:397)。

第 1 章将 MCP 和混合推荐列为 P1，但第 13 章又把推荐相关能力放在“论文/答辩增强”，而 RAG 的示例流程已经把自然语言选购作为核心体验。读者无法判断 AI 导购是否是首期必须通过的验收项。

**影响**：排期、论文题目和答辩演示主线可能不一致；开发延期时没有明确砍项顺序。

**必须修改**：新增一张“首期验收包”表，明确 `P0-Core`（商城 + RAG 知识问答）、`P1-Required`（AI 导购或 MCP 中的哪一个）和 `P1-Optional`（ItemCF、客服报表等）。每个模块只能有一个交付状态。

**验收**：删除或改写所有“P1 但又属于必须演示”的模糊表述；`plan.md`、`slices.json`、`spec.md` 和 Word 版使用同一优先级。

### R-03 RAG 质量指标不可复现

**视角**：AI/RAG + 毕业设计评审。  
**位置**：[PRD.md:465-477](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:465)、[PRD.md:600-618](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:600)。

PRD 提出 Recall@5、MRR、引用命中率、无证据拒答正确率和首 token 延迟，但没有定义黄金问题集规模、问题类型分层、期望来源标注规则、人工评分者数量、分母、置信区间和失败样本处理。

**影响**：同一结果无法被其他人复现；答辩时难以区分检索失败、生成失败和工具失败。

**必须修改**：为每个指标增加 `dataset_id`、样本数、分层（知识/比较/动态/越权/无证据）、计算公式、通过阈值、评测版本和评测者；区分检索指标、生成指标、工具指标和交易不变量。

**验收**：提供至少一份固定黄金集清单和一条逐题结果样例；同一模型/Prompt/索引版本重复运行结果可对照。

### R-04 推荐行为数据缺少隐私和生命周期要求

**视角**：安全与隐私 + 产品数据治理。  
**位置**：[PRD.md:424-453](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:424)、[PRD.md:537-568](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:537)。

PRD 规定记录用户/设备哈希、商品 ID、会话 ID、行为来源和时间，但没有规定匿名设备哈希的生成方式、轮换、保留期限、用户撤回同意后的处理、注销后的重算影响以及谁可以导出行为数据。

**影响**：个性化推荐无法证明数据最小化；注销和隐私请求可能与 ItemCF 历史结果冲突。

**必须修改**：新增行为数据治理表，写明采集目的、同意入口、字段分类、保留期限、删除/匿名化规则、访问角色和导出限制；规定推荐行为不得保存完整会话原文。

**验收**：用户关闭个性化推荐后不再产生个性化行为；注销后关联标识不可回溯到用户；管理员导出不包含原始聊天和联系方式。

### R-05 交易和支付接口预留不足以支持后续替换

**视角**：交易架构 + 测试。  
**位置**：[PRD.md:276-290](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:276)、[contracts/checkout-order.md](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/contracts/checkout-order.md)。

文档说明本期使用模拟支付并预留真实支付抽象，但没有定义支付状态、回调签名、重复回调、金额单位、超时关闭和退款状态之间的完整契约。

**影响**：模拟支付可能与订单状态机耦合过深，后续不能无破坏替换；测试无法覆盖重复回调和金额篡改。

**必须修改**：补充 `PaymentIntent`、`PaymentAttempt`、`PaymentCallback` 的字段和状态机，明确金额使用最小货币单位、回调幂等键和状态推进条件；把真实支付明确为接口兼容性验证，不承诺接入。

**验收**：同一回调重复 10 次只产生一次状态推进；客户端修改金额或订单归属时均失败。

## 6. P1 findings: revise before Gate 2

### R-06 需求编号和模块归属有漂移

**视角**：需求工程。  
**位置**：[PRD.md:174-188](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:174)、[PRD.md:764](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:764)、[data-model.md:1-7](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/data-model.md:1)。

模块总览将 M11 定义为“文件与底座”，但推荐矩阵标题写成“M11 推荐子域”；推荐切片又叫 S11。需求本身可以理解，但模块所有权不唯一。

**必须修改**：为推荐单独定义 `M12`，或明确推荐是 M07 的子域；同步更新 PRD、p3、data-model、slices 和接口契约。

### R-07 搜索与 RAG 查询理解责任重复

**视角**：系统架构 + AI/RAG。  
**位置**：[PRD.md:325-335](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:325)、[PRD.md:745-763](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:745)。

M03 负责实体和意图抽取，M07 又负责意图识别和商品编号提取，但没有说明共享 DTO、调用顺序和失败时的唯一责任方。

**必须修改**：定义 `QueryPlan` 作为唯一中间契约，明确 M03 负责搜索计划，M07 负责对话路由；重复识别时以一个结果为准，不允许两次模型调用产生冲突过滤条件。

### R-08 引用和拒答的判定规则仍然偏文字化

**视角**：AI/RAG + 测试。  
**位置**：[PRD.md:373-380](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:373)、[contracts/assistant-chat.md](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/contracts/assistant-chat.md)。

“有证据”“证据不足”“引用缺 locator”没有明确相似度阈值、最少证据条数、冲突证据处理、引用片段最大长度和人工复核规则。

**必须修改**：增加 evidence policy：最低检索分数、至少 N 条独立分片、冲突版本处理、引用长度、拒答模板和人工升级条件。

### R-09 MCP 结果的新鲜度和缓存失效没有统一口径

**视角**：架构 + 产品体验。  
**位置**：[PRD.md:453-463](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:453)、[data-model.md:44-49](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/data-model.md:44)。

文档同时出现“结果带 timestamp”和动态缓存 5-60 秒，但没有定义不同工具的 freshness budget，也没有说明缓存命中时如何展示时间。

**必须修改**：为价格、库存、订单、配送分别定义最大可接受陈旧时间、缓存 TTL、超时动作和前端文案；订单状态默认不得使用长于会话的缓存。

### R-10 后台权限矩阵没有细化到操作级

**视角**：安全 + 需求工程。  
**位置**：[PRD.md:98-109](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:98)、[PRD.md:495-503](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:495)。

角色级矩阵能够说明大方向，但没有列出“查看、创建、审核、发布、回滚、重建索引、导出、接管”等动作级权限，也没有说明客服和商品运营同时拥有多个角色时的权限合并规则。

**必须修改**：增加 `permission_code -> action -> resource -> scope -> audit_required` 表；明确 deny 优先、角色并集和仓库数据范围。

### R-11 上传文件安全要求不足

**视角**：安全与运维。  
**位置**：[PRD.md:238-246](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:238)、[PRD.md:346-358](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:346)。

已有 MIME、大小和 hash 校验，但没有恶意文件扫描、压缩炸弹、PDF 外部链接、宏文档、解析资源上限和对象访问策略。

**必须修改**：定义上传大小、页数、解析时间和内存上限；禁止宏执行和外链抓取；MinIO 对象使用私有桶和短期签名地址。

### R-12 非功能需求缺少容量和可用性基线

**视角**：架构 + 测试。  
**位置**：[PRD.md:505-535](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:505)。

已有 p95 延迟目标，但缺少并发用户数、商品数量、知识文档数量、单文档大小、索引吞吐、SSE 并发、数据库连接池、错误率和恢复时间目标。

**必须修改**：增加毕业设计演示容量基线，例如商品/用户/知识分片数量、并发请求、最大文件、允许错误率、启动时间、恢复动作；所有数字标明“演示目标”而非生产 SLA。

### R-13 SSE 断线恢复缺少可执行协议

**视角**：前端/后端接口 + 测试。  
**位置**：[PRD.md:382-395](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:382)、[contracts/assistant-chat.md](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/contracts/assistant-chat.md)。

文档要求可重连和递增 seq，但没有定义 `Last-Event-ID`、重放窗口、服务端是否缓存 token、客户端重复拼接规则和流关闭原因。

**必须修改**：补充 SSE reconnect contract，明确事件 ID、重放 TTL、最大重试次数和不可恢复时的 UI 状态。

### R-14 论文创新点缺少对照实验控制变量

**视角**：毕业设计导师/答辩评审。  
**位置**：[PRD.md:52-61](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:52)、[PRD.md:465-477](/Users/ahs/Documents/毕设/prd-handoff-智能购物商城-v1/PRD.md:465)。

PRD 列出了 BM25、向量、Hybrid、ItemCF 和 AI 导购，但没有规定商品集合、查询集、模型版本、topK、过滤条件和随机性控制，无法证明改进来自检索策略而不是数据或模型变化。

**必须修改**：增加实验协议：固定数据快照、固定模型/Prompt/索引版本、时间切分、K 值、随机种子、重复次数和统计表模板；AI 生成质量与检索质量分开评估。

## 7. P2 findings: improve after core freeze

| ID | Perspective | Finding | Recommended change |
|---|---|---|---|
| R-15 | Product | 用户价值链没有明确收藏/对比与推荐点击后的回流页面 | 明确 C04/C11 的对比入口、回跳和行为事件 |
| R-16 | UX | 拒答、降级、工具失败的文案和视觉状态未形成统一词典 | 增加状态码到前端状态组件映射 |
| R-17 | Operations | 任务重试没有最大次数、死信和人工关闭规则 | 增加 retry/dead-letter/close 状态 |
| R-18 | Data | 商品价格展示与成交价格的字段命名仍可能混用 | 明确 `displayPrice`、`salePrice`、`priceSnapshot` 的来源 |
| R-19 | Thesis | 缺少“系统实现”和“算法实验”两条叙事线的章节映射 | 增加需求 ID 到论文章节、截图和实验表的索引 |
| R-20 | Maintainability | Word 文档由 Markdown 转换生成，但未定义交付版本和变更规则 | 在文档首页写源文件、生成脚本和版本号 |

## 8. Cross-document consistency checks

| Check | Result | Evidence |
|---|---|---|
| PRD 与 `spec.md` 核心交易/RAG 场景 | PASS with gaps | `PRD.md:258-304` vs `spec.md:20-133` |
| PRD 与 `slices.json` 依赖关系 | PASS with naming drift | 推荐模块归属需要统一 |
| PRD 与 `data-model.md` 数据所有权 | PASS with privacy gap | 推荐行为生命周期未定义 |
| PRD 与 contracts endpoint | PASS for five core contracts | 管理后台完整 endpoint 仍为摘要 |
| 当前 API 模型边界 | PASS | PRD 明确不使用 Ollama |
| Gate readiness | REVISE | `design-gate.json.approved=false`，OQ-01/OQ-03 未关闭 |

## 9. Recommended revision order

1. 关闭 R-01：冻结模型/Embedding 配置和维度策略。
2. 关闭 R-02：冻结首期 P0/P1 验收包，统一所有文件的优先级。
3. 关闭 R-03：冻结黄金集和指标计算口径。
4. 关闭 R-04：补齐行为数据隐私、保留和注销规则。
5. 关闭 R-05、R-07、R-08、R-09：锁定交易、查询计划、证据和动态缓存契约。
6. 在 Gate 2 前关闭 R-06、R-10、R-11、R-12、R-13、R-14。
7. 最后处理 R-15 至 R-20 的体验和论文材料增强项。

## 10. Gate 1 decision package

### Decisions needed

| Decision | Options | Recommendation | Need-by |
|---|---|---|---|
| 模型 API | A. 单一 OpenAI-compatible provider；B. 多 provider 抽象 | A，先保证复现，保留 adapter | S1 开始前 |
| Embedding 维度 | A. 固定 1024；B. 跟随模型动态 mapping | A，若变更则新索引版本 | S7 开始前 |
| 首期智能功能 | A. RAG 必须、MCP/推荐 P1；B. AI 导购也纳入 P0 | A，避免 P0 范围失控 | Gate 1 |
| 推荐数据 | A. 明示同意 + 可关闭；B. 只做离线数据不采集线上行为 | A，保留闭环演示 | S11 开始前 |
| 指标 | A. 有效智能购物闭环率；B. 只用引用命中率作为 NSM | A，但需导师确认定义 | Gate 1 |

### Five confirmation questions

1. 最终 Chat API 和 Embedding API 是否采用单一 OpenAI-compatible provider？
2. Embedding 是否正式冻结为 1024 维？如果不是，目标维度是什么？
3. AI 导购和 ItemCF 是否属于 P1 必须验收项，还是论文增强项？
4. 是否同意在前台增加“个性化推荐开关”和行为数据说明？
5. 导师是否认可固定黄金集、引用命中率和拒答正确率的评测方案？

## 11. Final reviewer note

当前结论是 **REVISE**，不是否定项目方案。PRD 的方向、技术边界和业务闭环成立；需要修订的是把“合理设计”进一步变成“在同一配置、同一数据、同一权限和同一验收口径下可复现的要求”。完成 P0 findings 后，可以重新打开 Gate 1；在此之前不建议把 `design-gate.json` 改为 `approved=true`。
