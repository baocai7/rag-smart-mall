**RAG 智能购物商城 · 面试核心图解与复习提纲**

整理日期：2026-11-11。依据当前核心源码与已归档测试记录整理，优先帮助理解项目主线，不保证覆盖固定比例的面试问题。

复习顺序建议为：下单正确性 → 导购状态 → RAG → 双路检索 → Outbox，最后补性能与权限。每次先看图，用自己的话解释，再回答图后的追问。

**先记组件各自负责什么**

| 组件 | 在项目里主要负责什么 |
| --- | --- |
| Java / Spring Boot 后端 | 接收请求、执行业务规则、调用各个依赖 |
| MySQL | 商品、订单、库存、知识版本、消息、Outbox 等业务记录 |
| Redis | 已确认的导购状态、待确认提案、权限缓存、短期 SSE 事件等 |
| Elasticsearch（ES） | 商品搜索索引、知识分块的文本与向量索引 |
| MinIO | 原始说明书等文件 |
| 向量模型 | 把商品文本、文档分块或用户查询转换成向量 |
| 生成模型 | 提取选品条件、选择追问主题，或根据资料组织回答 |

后端读取 Redis 后带条件查询 ES。向量模型返回向量，ES 保存索引，两者职责不同。

---

**1．下单正确性：事务、库存与幂等**

**图一：一次建单里面发生什么**

```mermaid
flowchart TB
    A["前端提交建单请求<br/>幂等键、预览凭证、地址、备注"] --> B["后端鉴权、查重、校验预览"]
    B --> C
    subgraph C["同一个 MySQL 建单事务"]
        D["校验用户与地址<br/>批量读取并复核 SKU"] --> E["插入订单主表"]
        E --> F["锁定库存行<br/>检查并预占库存"]
        F --> G["写明细、地址快照、状态与库存流水<br/>写订单 Outbox、清理已选购物车行"]
    end
    C -->|"全部成功"| H["提交事务<br/>提交后清理 Redis 结算预览"]
    C -->|"异常向外抛出"| I["回滚本次建单<br/>撤销订单和已预占库存等修改"]
```

当前使用 `TransactionTemplate`，传播行为为 `REQUIRES_NEW`，隔离级别为 `READ_COMMITTED`，事务超时设为 10 秒。Redis 预览通过 `afterCommit()` 清理，清理失败不会撤销已经提交的订单。

**图二：两个重复请求怎么返回同一单**

```mermaid
flowchart TB
    A["两次请求<br/>同一用户、同一幂等键"] --> B{"已有订单？"}
    B -->|"有"| F["比较请求摘要"]
    B -->|"没有"| C["尝试事务建单"]
    C -->|"插入并提交成功"| D["返回新订单"]
    C -->|"唯一键冲突"| E["本次事务先回滚<br/>外层捕获 DuplicateKeyException<br/>按用户 ID 和幂等键查回订单"]
    E --> F
    F -->|"内容一致"| G["返回原订单和原订单号"]
    F -->|"内容不同"| H["返回请求冲突"]
```

数据库有 `(user_id, idempotency_key)` 联合唯一索引。请求摘要来自地址 ID、预览凭证和规范化备注。Redis 辅助锁减少竞争，唯一索引负责最终兜底。

库存采用预占：`可用库存 = 实物库存 − 已预占库存`。预占前使用 `SELECT ... FOR UPDATE` 锁定库存行，更新时还要求可用数量足够。不够就回滚。

**记忆句**：唯一约束防重复，行锁和条件更新防超卖，事务保证多表一起成功，冲突后回滚再查原订单。

**优先练的追问**

- 为什么先查订单还不够？两个请求可能同时查不到，最终要靠唯一约束。
- 冲突后谁返回原订单？Java 在建单事务外捕获异常，再查单并核对摘要。
- 用户没收到成功响应怎么办？沿用原幂等键和原请求内容重试。
- 同键换商品怎么办？新商品对应新预览凭证，请求摘要不同，返回冲突。

**实现边界**：当前前端刷新页面会生成新幂等键。价格会与预览复核，但价格读取没有锁住 SKU 价格行，复核到提交之间仍有并发改价窗口。

---

**2．AI 导购：提取条件、确认状态、多轮推进**

```mermaid
flowchart TB
    A["用户输入<br/>想买通勤耳机"] --> B["生成模型提取结构化条件<br/>条件附带原文 quote"]
    B --> C["后端检查 JSON 和原文依据<br/>检查风险表达、映射真实目录"]
    C -->|"通过"| D["Redis 保存待确认提案<br/>前端展示条件"]
    C -->|"不通过"| X["返回回退决策<br/>本次条件不生效"]
    D --> E["用户确认<br/>校验提案和当前状态版本"]
    E --> F["Redis Lua 原子更新<br/>已确认偏好、状态版本"]
    F --> G["后端读取已确认条件<br/>ES 向量召回商品<br/>MySQL 复核当前商品条件"]
    G --> H{"是否还需要追问？"}
    H -->|"需要，尚有轮次"| I["围绕缺失条件或候选范围追问"]
    I --> A
    H -->|"条件与候选合适"| J["展示最多 3 个候选商品"]
    H -->|"仍需追问但达到上限"| K["普通搜索回退<br/>保留已确认条件"]
```

Redis 状态按会话 ID 和会话归属隔离，保存偏好、轮次和版本。默认 TTL 为 30 分钟，并受会话剩余有效期限制。当前提案也有单独的有效期。

增量模式下，用户说“预算上限改成 300 元”，后端合并新上限，保留未提及的已确认条件。合并后的提案仍需确认。两个页面并发确认时，Lua 只允许基于当前版本的更新生效。

没有候选会尝试追问调整条件，达到轮次上限才停止追问。提取、映射或追问服务异常也可能提前回退。提案预览接口只返回回退决策，本身不执行普通搜索。

**记忆句**：模型提案，后端校验，用户确认，Redis 记状态，后端按规则推进导购。

**优先练的追问**

- 为什么模型返回条件后还要确认？原文匹配不能完全证明理解正确。
- 多个用户会不会串？按会话和归属隔离，读写前校验访问权限。
- 为什么需要状态版本？防止旧页面覆盖刚确认的新偏好。
- Redis 过期怎么办？拒绝继续使用旧版本，重新读取并建立确认状态。

**实现边界**：当前原文校验偏保守，不能证明一般语义理解正确。一些否定或模糊表达会直接回退。导购候选数是最多 100 个召回窗口内复核后的数量。

---

**3．RAG：先准备资料，再检索和生成**

**图一：文档上传入库**

```mermaid
flowchart TB
    A["管理员上传说明书"] --> B["MinIO 存原文件<br/>MySQL 登记来源、版本与索引任务"]
    B --> C["PDFBox 按页解析 PDF<br/>Tika 提取其他支持格式的文字"]
    C --> D["清理文字、按页内长度分块<br/>相邻块保留部分重叠"]
    D --> E["向量模型批量转换分块文本"]
    E --> F["ES 保存文字、向量、来源、版本、页码<br/>MySQL 保存分块登记信息"]
    F --> G["索引验证完成<br/>发布知识版本后可用于问答"]
```

当前分块按字符长度近似估算 token，每块目标约 3200 字符，重叠约 480 字符，并非 tokenizer 精确计数。PDF 保留真实页码，其他格式页码可以为空。

**图二：用户提问**

```mermaid
flowchart TB
    A["用户问<br/>这款耳机怎么开降噪？"] --> B["查有效知识版本<br/>限定商品与资料范围"]
    B --> C["关键词和向量两路找分块"]
    C --> D["RRF 融合排名<br/>选取限定证据窗口"]
    D --> E["相似度与证据规则筛选"]
    E -->|"有合格证据"| F["回查来源、版本与分块登记<br/>检查内容信息和商品归属"]
    F -->|"通过"| G["问题和证据交给生成模型"]
    F -->|"不通过"| X["中止生成，返回错误"]
    G --> H["SSE 输出回答<br/>保存回答与引用快照"]
    E -->|"不足"| I["请用户补充<br/>或说明缺少可靠资料"]
```

引用快照保存来源标题、知识版本、分块、商品、页码和原文片段，关联到助手消息。引用片段由后端从解析后的原文截取，当前默认最多 500 字符。

**记忆句**：原文件存 MinIO，文本向量存 ES，MySQL 管有效版本，证据通过后才生成回答。

**优先练的追问**

- 为什么分块和重叠？兼顾内容完整性、检索针对性和处理开销。
- 为什么还要查版本？ES 可能残留旧资料，相关不等于当前有效。
- 怎样避免串商品资料？限定商品范围并复核归属；导购专属摘录要求商品 ID 完全一致。
- 模型中途报错怎么办？标记助手消息失败，连接仍开着时发送终止 ERROR。

**实现边界**：普通问答可以使用未绑定商品的通用资料。默认相似度阈值 0.72 尚未证明最优，不能理解为答案正确率。

---

**4．双路检索：并发、共享预算、RRF**

```mermaid
flowchart TB
    A["后端设置共同截止时间<br/>提交两个线程池任务"] --> B["关键词任务<br/>ES BM25 查询"]
    A --> C["语义任务<br/>问题向量化 → ES 向量查询"]
    B --> D["Future 获取结果<br/>每次只等截止前剩余时间"]
    C --> D
    D --> E["按分块 ID 累加排名贡献<br/>RRF 降序排序"]
    E --> F["继续做证据筛选"]
```

项目使用自定义有界线程池和 `Future`。两路先提交，再获取结果。默认检索预算 4 秒，关键词若在第 3 秒完成，另一条路最多再等剩余约 1 秒。

RRF 由项目类实现：用 Map 按分块 ID 累加贡献，每一路贡献为 `1 / (60 + rank)`，排名从 1 开始。最终按总分降序，同分按 ID 排序。原始分数不直接相加。

**记忆句**：线程池同时做，Future 拿结果，共同截止防追加等待，RRF 按排名融合。

**优先练的追问**

- 为什么两路？关键词匹配明确术语，向量补充不同说法下的语义召回。
- 为什么不加原始分数？BM25 与向量分数尺度不同。
- 一路失败还能返回吗？Embedding 阶段失败可保留关键词结果，ES 检索失败返回不可用。

**实现边界**：商品搜索可返回关键词降级结果。RAG 默认要求语义证据分数达到门槛，纯关键词分块得分为 0，通常无法继续生成。取消 Future 只是尝试中断，不能保证上游立即停止。

---

**5．Outbox：可靠待办、租约和版本保护**

```mermaid
flowchart TB
    A["管理员修改商品"] --> B["同一 MySQL 事务<br/>更新商品与版本＋插入 Outbox 待办"]
    B -->|"提交成功"| C["定时扫描可处理事件"]
    C --> D["短事务领取<br/>行锁并跳过已锁记录<br/>登记处理者、领取凭证、租约"]
    D --> E["提交领取事务，释放行锁<br/>读取商品最新状态"]
    E --> F["带商品 ID 和版本写 ES<br/>处理期间定期心跳续租"]
    F -->|"成功或核实为重复写入"| G["检查领取资格<br/>事务内确认事件与任务完成"]
    F -->|"可重试失败"| H["记录次数与下次执行时间"]
    H --> C
    F -->|"不可重试或预算用尽"| I["终止失败<br/>查询任务详情、诊断并修复"]
```

**宕机和乱序怎么理解**

```mermaid
flowchart TB
    A["后台宕机"] --> B{"宕机发生在哪一步？"}
    B -->|"领取前"| C["待办仍在 MySQL<br/>恢复后扫描领取"]
    B -->|"领取后，未完成"| D["心跳停止，租约过期<br/>按重试规则重新领取"]
    B -->|"ES 成功，状态未确认"| E["可能重复执行<br/>固定商品 ID＋外部版本保护"]
    E --> F["版本相同且内容一致<br/>识别重放，再确认完成"]
    E --> G["ES 已有更高版本<br/>识别旧写入，保留新数据"]
```

领取时使用短事务和 `FOR UPDATE SKIP LOCKED`。租约延长的是处理权有效期，行锁在领取事务提交时已释放。当前租约 60 秒，默认心跳间隔 20 秒。

写 ES 时使用商品 ID 和严格外部版本。数据库版本加 1 后作为 ES 外部版本，以兼容数据库版本从 0 起步。版本冲突后读取 ES 核验，同版本不同内容报错。

**记忆句**：事务记待办，租约管处理权，读取当前状态，ES 版本防旧覆盖，失败有限重试。

**优先练的追问**

- 为什么直接双写有风险？MySQL 本地事务不能同时提交 ES。
- 为什么续租？任务仍在处理时，延长处理权，避免被提前接管。
- 旧下架事件晚到怎么办？重读当前状态，并由 ES 拦住低版本覆盖。
- 为什么没用 MQ？当前减少中间件复杂度；未来 MQ 可负责传递，Outbox 继续保存可靠待发送记录。

**实现边界**：当前自动重试上限在代码中固定为 3 次，任务记录保存上限和次数。超过上限需排查修复。Outbox 允许重复执行和短暂不一致，不能承诺瞬间同步或永不失败。

---

**6．补充：性能与测试怎么讲**

```mermaid
flowchart LR
    A["一次建单有 100 条明细"] --> B["优化前<br/>循环读取 SKU，100 次读取"]
    A --> C["优化后<br/>收集 SKU ID，最多 500 个一批"]
    C --> D["批量查回价格与状态<br/>按 SKU ID 建 Map"]
    D --> E["原明细按自己的 SKU ID 取值校验"]
```

正常购物车同 SKU 合并数量，读取方法去重是防御处理。性能优化重点是批量减少数据库往返。整条建单仍有库存加锁和多表写入。

| 项目 | 记住的事实 |
| --- | --- |
| 数据 | 本机 Docker，1 万商品、3 万 SKU 合成数据 |
| 测量 | 每场景预热 5 次，再顺序测量 30 次 |
| 结果 | 100 条明细建单 HTTP P95，约 300ms 降到 99ms |
| 真实部分 | 应用 HTTP、JWT 校验、MySQL、Redis、业务读写 |
| 辅助部分 | Repository spy 计数但仍执行真实操作，用户和商品为合成数据 |
| P95 | 耗时排序后的第 95 百分位，30 个样本用 nearest-rank 取第 29 个 |
| 并发证据 | 8 个同键请求验证幂等，不代表高并发吞吐能力 |

**记忆句**：用读取次数发现问题，用同场景前后测量验证改善，讲清本机测试边界。

---

**7．补充：认证和权限怎么讲**

```mermaid
flowchart TB
    A["用户请求携带访问令牌"] --> B["验签并识别身份"]
    B --> C["读取角色权限<br/>Redis 缓存＋MySQL 权限数据"]
    C --> D["接口与方法级权限检查<br/>敏感业务还会复核当前权限"]
    D -->|"允许"| E["执行业务"]
    D -->|"拒绝"| F["返回认证或权限错误"]
```

先能解释身份认证、角色、权限的区别，再准备刷新令牌轮换和重放处理。安全配置默认拒绝未放行的入口。Redis 缓存用于减少读取，不代替所有敏感操作里的当前权限校验。

**记忆句**：令牌证明身份，角色关联权限，后端检查能不能执行这次操作。

---

**练习时固定回答顺序**

```text
正常流程是什么
    ↓
在哪一步可能出错
    ↓
数据库约束、事务或 Java 怎么处理
    ↓
用什么实际测试验证，还有什么边界
```

“理解实现”“亲自编写”“借助 AI 生成”分别按实际经历说明。测试记录中的验证，不自动等于自己亲手执行过的步骤。说不清的细节先对照源码补齐。

**源码导航**

路径以仓库根目录为基准。点击可直接打开对应文件。

| 主题 | 入口 |
| --- | --- |
| 下单事务、幂等、批量校验 | [OrderCreateService](../../backend/smart-mall-app/src/main/java/com/example/smartmall/trade/application/OrderCreateService.java) |
| 库存加锁与条件更新 | [JdbcOrderRepository](../../backend/smart-mall-app/src/main/java/com/example/smartmall/trade/infrastructure/JdbcOrderRepository.java) |
| 导购状态隔离与 Lua | [RedisGuideStateStore](../../backend/smart-mall-app/src/main/java/com/example/smartmall/rag/infrastructure/RedisGuideStateStore.java) |
| 导购追问与展示决策 | [GuideTurnPlanningService](../../backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideTurnPlanningService.java) |
| JSON 和原文校验 | [GuideSlotProposalParser](../../backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/GuideSlotProposalParser.java) |
| RAG 编排与错误收尾 | [RagChatOrchestrationService](../../backend/smart-mall-app/src/main/java/com/example/smartmall/rag/application/RagChatOrchestrationService.java) |
| 证据有效性复核 | [RagKnowledgeRetrievalAdapter](../../backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/RagKnowledgeRetrievalAdapter.java) |
| 双路并发与超时 | [KnowledgeHybridSearchService](../../backend/smart-mall-app/src/main/java/com/example/smartmall/search/application/KnowledgeHybridSearchService.java) |
| RRF | [HybridSearchRanker](../../backend/smart-mall-app/src/main/java/com/example/smartmall/search/domain/HybridSearchRanker.java) |
| Outbox 领取、重试、完成 | [JdbcProductOutboxRepository](../../backend/smart-mall-app/src/main/java/com/example/smartmall/search/infrastructure/JdbcProductOutboxRepository.java) |
| ES 外部版本与重放核验 | [ElasticsearchProductIndexStore](../../backend/smart-mall-app/src/main/java/com/example/smartmall/search/infrastructure/ElasticsearchProductIndexStore.java) |
| 性能测量口径 | [Day64 测试说明](../../backend/docs/day64/README.md) |

Mermaid 图适合在支持 Mermaid 的 Markdown 预览器中查看；普通文本编辑器会显示图的源码。
