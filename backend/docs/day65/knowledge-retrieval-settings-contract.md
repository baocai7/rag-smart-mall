# B21 知识检索参数与每次回答快照

2026-10-31。连接原 `rag.similarity_threshold`、`rag.bm25_top_k`、`rag.knn_top_k` 与普通问答/导购的实际消费者；此前数据库有键，运行时仍使用固定阈值/窗口。

## 管理与兼容

GET/POST `/api/v1/admin/platform/knowledge-retrieval-settings`。新固定非敏感组键 `rag.knowledge-retrieval-policy`，审计 target_type 为 KNOWLEDGE_RETRIEVAL_SETTINGS。POST 精确接受 confirmed=true、expectedVersion、similarityThreshold、bm25TopK、knnTopK 五字段；不接受查询参数、额外/重复字段、尾随 JSON。阈值必须 JSON 数字，范围 0..1，去除尾随零后最多六位小数，使用 BigDecimal 直接解析，避免二进制舍入接受超精度值。两个 topK 必须 JSON 整数 1..10，范围沿用现有查询/结果模型的实际支持边界。默认 0.72/10/10；它们不是经正式质量实验确定的最佳参数。

有效来源依次为：完整 ACTIVE 组文档；组不存在时完整的三个旧 ACTIVE 键；四者均不存在时部署默认。旧三键须全部存在、各一条、非敏感、有效版本/状态/时间，JSON 精确为单字段 value；部分缺失、重复或损坏均 503，不拼接部署默认。存在组时不读取旧键，之后外部改旧键不影响组策略。旧键集合基线返回 source=LEGACY_ACTIVE_KEY_SET、version=0，首次发布组为 v1；旧三个键各自的版本号不作为组 CAS 版本。未修改 V2 种子、既有数据库或新增迁移。

部署属性 `smart-mall.rag.knowledge-retrieval.similarity-threshold`、`bm25-top-k`、`knn-top-k` 采用相同范围。当前 ACTIVE 未删管理员及 config:manage、读后同 actor 复核/ACTIVE 双读、expectedVersion CAS、退役/插入/审计同事务和写后授权沿用既有 B21 约束；GET 返回有效来源、部署默认及最近二十条组历史。成功 200/no-store，非法 400、未认证 401、当前权限不足 403、版本/读取竞争 409、配置损坏或依赖故障 503。仅固定 JSON 列，不读取任意键或密文。最后复核到 commit/响应的窗口及 REQUIRED 外层事务限制仍存在。

## 实际消费者

普通问答在知识检索之前捕获引用上限和检索参数的完整组合。组合读取使用独立只读 REQUIRES_NEW、READ_COMMITTED、五秒事务：读取检索观察与引用版本，解码，再重复读取两者；其间任一变化则拒绝本次快照。依赖故障不回退旧值/默认。失败发生在知识检索和模型调用前，普通 SSE 仍按原协议给依赖失败终态，不能将流的 HTTP 200 当作回答成功。

真实 BM25/kNN 并行请求分别使用捕获的 bm25TopK/knnTopK；RRF 排序、引用窗口、阈值门禁、Prompt、trace/hits、持久引用和 SSE 沿同一次选择。引用上限仍由 answer-citation-settings 独立发布，组合捕获保证一次检索不混用读取期间的版本。发布不取消已经捕获快照的回答；下一次检索使用新值。显式旧 AnswerCitationLimit 重载和直接两参数搜索入口保留默认检索参数，仅生产完整策略入口消费当前组合；不宣称任意旧调用都动态读取配置。

ES cosine kNN 的原始 `_score=(1+cosine)/2`，证据门禁转换为 `max(0,2*_score-1)` 后比较阈值，BM25 原始分数不作为余弦相似度。真实 ES 夹具中 raw 0.8 对应 cosine 0.6，应通过 0.5、被 0.7/0.72 拒绝。负余弦在当前非负证据模型中夹到零；阈值为零时也可接受经过原来源/分块校验的关键词候选或零分候选，因此降低到零会显著放宽证据筛选，不代表证据质量保证。[ES 官方计算说明](https://www.elastic.co/guide/en/elasticsearch/reference/8.19/knn-search.html)。

导购在商品摘录阶段捕获一次完整组合，至多三张卡片共享阈值、两路窗口和整答引用额度。验证候选时也用捕获阈值，使降低阈值实际生效；来源/ACTIVE 版本/分块 hash/页码/商品归属等验证保持。中途发布不改变剩余卡片的策略。该快照不覆盖此前的商品规划查询；阈值拒绝不移除商品卡片，而按既有无可用引用语义呈现。引用不足不凑数，历史消息和 GET 回放不重算。

## 验证范围

新增单元覆盖组/旧键优先级、精度/边界、双读竞争与事务、真实查询参数、归一化分数、普通问答及多商品共享快照。新 HTTP 场景使用隔离 MySQL/Redis/ES+IK、真实认证/治理/检索/RAG/导购及本机合成 Chat/Embedding；明确准备知识/商品/索引夹具，未通过新上传/解析/发布 worker。仓储/store spy 委托真实 SQL/ES，仅用于观察实际窗口及在读后以独立 HTTP 发布制造竞争。

验证旧键消费、部分/损坏配置在模型前拒绝、阈值升降、两路限额、回答生成中发布、组合两处读取竞争、导购第一商品检索后发布而三商品共用旧策略、下一请求新值、历史/回放、CAS/审计失败回滚/当前撤权/严格 JSON/历史20。七类平台参数最终授权与既有知识发布/购物/引用/保留/检索存储/SSE 分开回归。固定输入最终结果与哈希在本项 evidence 和完成报告中记录；正式 provider、资料质量/容量、多实例、管理 UI 与系统 Gate 另行验收。

## 2026-10-31 固定输入结果

最终独立快照 `/private/tmp/backend-knowledge-retrieval-policy-final-20261031` 首轮 1662 unit/224 类、21 相关 IT/8 类全过，03:34，11:59:25 完成，零失败/错误/跳过。新增 47 unit（五新类42项及旧类新增5项）/一个 HTTP IT；前一晚 1660 unit 快照早于余弦修复与两项回归、新 HTTP/第七授权参数，不与最终数量相加。

新场景81次应用HTTP。普通Prompt证据数 [5,10,7,1,10,1]，导购引用 [3,0]；真实ES记录两路2/7、9/1、10/10、1/1等请求限额/命中数。余弦0.6在0.5可用、0.7/0.72拒绝且不调用Chat；两个组合读取竞争在检索/模型前失败，在途普通回答与三商品导购保持原组合，下一答新值，旧历史与回放保持。最终37条引用、组v24/24审计/历史20；本机合成Chat6/Embedding17。

七参数最终授权74HTTP，七组读后撤权/审计写后撤权回滚/读时发布竞争，最终14版本14审计。既有知识五阶段142、购物155、引用70、订单保留51分别记录；合计573次TCP HTTP观察，另12项SSE传输与3项检索存储IT不加到观察数。旧知识本机Chat/Embedding2/3、购物15/45、引用5/11，新授权与订单保留0；无外部provider调用，不据合成响应推断语义质量。

29自有Java（16新13改）、1486输入复制前后稳定且归档时根目录无漂移；另一聊天Dashboard两文件相对上一里程碑的变化另列，非本项实现/验收。当前54声明输入/8数据证据、快照1469/8均 HASHES_MATCH，17配置/资源/seed另列哈希。V1–V22、三POM、原Embedding客户端保持；Security只增本参数精确GET/POST路径。原待批Embedding超时补丁未应用。

证据 `evidence/knowledge-retrieval-settings-*20261031.json`，主manifest SHA256 `a0febfd8f71b04339c3a02d3ab43c6ff40a5caeb3deb4c6b26d6f1e955f73f98`，快照manifest `d189b847fd2aae1cd0a24dfc74bcbc2c45f2280dbf11b5e69f6f536c6c9d63bc`。仅字节完整性；Gate固定NOT_EVALUATED。无安装/新DDL/既有库迁移/真实秘密/前端发布接线/提交推送/部署。B21尚有原待批Embedding、管理UI、末次窗口/外层事务及正式质量容量/多实例/系统Gate待验；下一轮从后端计划核对独立缺口继续。
