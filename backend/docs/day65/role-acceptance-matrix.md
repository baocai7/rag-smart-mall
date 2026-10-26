# Day 65 角色与核心流程验收证据矩阵

依据实施计划第 6 节，每个角色应覆盖正常流程、水平越权、垂直越权和依赖失败。本矩阵将新执行证据、历史模块报告、待验项分别标记，P0 Gate 保持未关闭。

2026-10-23 新执行 `RoleAccessGateIT` **13/13** 通过：真实回环 HTTP、签名 JWT、MySQL RBAC 与 Redis；未用 MockMvc 注入身份或 mock 业务服务。五种数据库单一角色的 token 故意声明不同角色，验证授权只取数据库事实。正常入口使用空业务集合，不能等同完整角色任务完成。

| 角色 | 正常流程证据与缺口 | 水平边界 | 垂直边界 | 依赖失败 |
| --- | --- | --- | --- | --- |
| 游客 | 本轮商品列表 200；2026-10-23 RAG SSE 12 项另有当前源码绑定证据。搜索/正式知识数据整链待验 | RAG 回放跨 owner 拒绝已在 SSE 专项验证；不代表所有游客资源边界 | 本轮购物车、FAQ 后台 401 | 历史搜索/模型故障见 Day63；本轮未新增游客依赖故障 |
| 消费者 | 本轮购物车/地址 HTTP；历史结算 23；本轮支付 5、订单状态机 7 通过，新增同一订单支付→两仓发货→签收。2026-10-24 后续 ShoppingJourneyHttpIT 已从真实 HTTP 注册/登录起点串接加购/地址/预览建单/支付/两仓发货/签收；仅合成商品库存与员工权限预置 | 本轮地址列表不含他人记录，删除他人地址 404 且数据库记录保留；本轮支付/订单 owner 专项及新增流程的他人付款/签收 404 通过 | 本轮伪高权限声明不能访问模型预算，403 | 本轮冷 RBAC 满池 503/恢复 200；2026-10-24 支付中途真实断连返回 503、全部回滚，同键恢复及重放通过；Redis/其他写入仍有独立专项边界 |
| 客服/AI 运营 | 本轮 FAQ 列表 200；2026-10-24 FAQ 3 项重放通过：真实 JWT 草稿/提交/审核分离/知识与任务入队/解析；尚未索引发布，也不替代客服队列和质量业务 | FAQ 作者/审核分离是业务约束，不能代替所有会话/质量数据水平边界；待补 | 本轮库存仓库入口 403；禁用账户清理授权缓存后，同一有效 JWT 返回 401 | 本轮冷 RBAC 满池 503/恢复 200；FAQ 入知识及任务后、审计前真实断连 503，整体回滚并恢复重试；会话业务故障仍待补 |
| 商品/内容运营 | 本轮商品管理列表 200；商品状态 HTTP→真实 Outbox/worker→ES/IK→公开搜索已补证，包含下架即刻过滤、ES 故障重试与显式 alias 发布；初始元数据为 fixture，商品创建/媒体全流程及知识发布仍待验 | 资料不按 owner 私有划分时需按产品/状态/权限核验；不得臆造 owner 模型，当前系统级边界待确认验证 | 本轮伪高权限声明不能访问模型预算，403 | 本轮冷 RBAC 满池 503/恢复 200；本轮 ES 故障下任务 RETRY_WAIT/版本不假推进、恢复真实重试及旧租约拒绝已补证；上传等专项不据此重计 |
| 仓储/履约人员 | 本轮仓库列表 200；本轮履约 20、库存调整 6 通过，含签名 JWT 的同订单付款→两仓领取/发货→签收；后续购物 HTTP 整链的库存预占/分仓均由真实建单产生，员工通过实际登录进入各自仓库范围 | 本轮 FulfillmentQueueIT 仓库领取/发货/物流越权拒绝；库存调整撤权后重放仍拒绝，当前源码和用例证据已绑定 | 本轮伪高权限声明不能访问 FAQ，403 | 本轮冷 RBAC 满池 503/恢复 200；2026-10-24 发货扣库存后真实断连 503，库存/版本/流水/事件无半写入，恢复与重复拒绝通过 |
| 平台管理员 | 本轮预算 Redis 读取 200；2026-10-24 RBAC 9 项通过，含最后管理员、并发互降、审计回滚/断连恢复；后续 AuditExportHttpIT 已补审计查询/审批/生成/下载/过期及存储故障整链；参数和健康整体仍待验 | 全局 RBAC 管理不具有普通 owner 边界；最后管理员及并发全局不变量已当前重放，不能冒充普通资源的水平越权项 | 本轮仅 PLATFORM_ADMIN 的账户即使 token 声明 CUSTOMER 也不能进入购物车，403；多角色真实配置应另验 | 本轮冷 RBAC 满池 503/恢复 200；角色/会话已修改后、审计前断连恢复通过，无幽灵缓存权限；后续已补 MinIO 暂停时审计导出 FAILED/恢复新申请成功；失败文件回收和运行年龄终止已补证；Redis、实际多进程调度及长期晚到写入/存储对账仍独立待补 |

本轮交易与履约补证见 `evidence/trade-test-summary-20261023.json` 和 `evidence/trade-manifest-20261023.json`：38 项通过，其中新增同订单流程使用签名 JWT，其余既有专项仍使用 MockMvc 注入权限。没有把这些专项合并为真实 TCP 的完整购物流程。

2026-10-24 后续：修复事务回滚包装导致连接故障误报 500，全量单测 505、支付 6、履约 21 项通过，见 `evidence/transaction-disconnect-*20261024.json`。这轮是 COMMIT 前连接故障，不能推断提交阶段结果一定未提交；旧 trade manifest 保留历史，新改动源码以本次 manifest 为准。

2026-10-24 FAQ/RBAC 后续证据：`evidence/faq-rbac-summary-20261024.json` 与 `faq-rbac-manifest-20261024.json`，12 项集成、5 项架构门禁。真实签名 JWT 的 FAQ 正常/故障路径，以及 RBAC 角色/会话/审计/缓存一致性均补证；审计导出、客服队列、真实索引发布独立待验。

完整购物 HTTP 补证：`evidence/shopping-http-20261024.json`、`shopping-test-summary-20261024.json`、`shopping-manifest-20261024.json`。32 次回环 HTTP，无 mock/spy/预置订单或测试签发 token，包含真实注册与登录；作为合成数据正常业务整链证据，不扩展到真实支付、浏览器、正式索引或生产容量。

审计查询/导出后续：`evidence/audit-export-*20261024.json`；修复实际 MySQL 操作者映射 500，全量单测 505、最终 HTTP 整链 1 通过。覆盖脱敏分页、独立审批、一次性并发下载、过期删除与暂停存储故障恢复；worker 显式调用，不能替代调度/崩溃恢复或生产容量。

审计恢复后续：`evidence/audit-recovery-*20261024.json`；单测 507、整链 1 通过。失败文件按桶/任务/创建人/类型限定，存储恢复后再清理；超龄 RUNNING 在扫描时终止且旧完成拒绝。不是心跳检测或真实崩溃计时测试，详见 `audit-export-recovery.md`。

商品发布后续：`evidence/product-publication-*20261024.json`，19 次真实 HTTP，模块边界 5 与整链 1 通过。生产 worker 与本地合成 Embedding HTTP/ES 实际执行；alias 作为部署步骤在测试中显式发布，初始商品/SKU/主图为 fixture。正式模型/索引、知识发布与商品媒体创建整链不在该证据范围。

## 证据强度

2026-10-26 17:57 主应用整体单测快照：142类/728不同用例最终全通过，初次727通过/1缺日志资源错误，补入已审application-dev.yml后仅重跑1项；无Java/断言变化，不计729或宣称首轮全绿。149非IT源码/helper全含、142预期类与实际匹配；108 IT及mall-ops-mcp/reactor不在本轮。1056输入/1052声明与3证据一次HASHES_MATCH，4普通配置/合成JSON资源另匹配，临时及字体缓存限定任务目录。见app-full-unit证据/当日回归报告；更新整体单测记录，不是实际依赖/系统角色或全P0 Gate证明，不重复计旧HTTP。另一聊天的知识租约预算真实SQL修复另按其后续证据。

2026-10-26 16:56 本人FAILED发现到恢复：具体GET提案获人类“帮我决定，要安全…”委托，最小两行匹配已加；新1IT首轮27应用HTTP＋2成功GET/1缺失HEAD，前32单测不重复。实际上传孤儿的操作ID来自GET而非SQL，confirmed恢复后total3→2、外人记录/ACTIVE基准保持；只读列表在MinIO暂停200、当前权限撤销403/DB503、参数400、稳定分页/字段白名单验证。911输入/910声明与4证据一次HASHES_MATCH，8本轮/YAML匹配，见owned-media-discovery-journey证据/闭环报告。原待批准阶段是历史，现无此阻塞；不等于前端、自动扫描、当前全量/系统Gate。

2026-10-26 16:41 本人FAILED发现准备：32定向（新12）通过，Controller/查询/同RR count-page与严格page/size已实现，只列本人配置桶FAILED未软删，字段最小化，不调用MinIO。新GET安全匹配两行已出补丁、正在等待具体人类许可，尚未执行真实GET/发现到恢复IT（仅编译）。911输入/910声明及2证据一次HASHES_MATCH，7自有文件匹配，见owned-media-discovery-unit证据与待GET批准报告。不得把准备/单测冒充新HTTP/系统验收，也不把旧POST许可扩为GET。

2026-10-26 16:16 本人失败媒体恢复HTTP：严格confirmed=true与无客户端范围，catalog:manage＋当前数据库授权＋创建人隔离，服务端取键；共享POST匹配仅人类明确批准的两行。初轮24检查（新增10）/wrapper6跟进、最终新1IT23应用HTTP＋3成功GET/1缺失HEAD，暖JWT缓存仍有权限时DB撤权403、跨创建人404、严格400、ACTIVE/近期409、依赖503及SQL失败重试幂等验证；最终1ACTIVE/1DELETED/1对象。908输入/907声明及3证据一次HASHES_MATCH，8自有/YAML匹配，见owned-media-recovery契约/证据。未提供FAILED发现列表，测试JDBC定位ID，不能冒充完整后台、扫描或系统Gate。

2026-10-26 13:38 FAILED媒体内部恢复：新增3main/2test，14定向（新增9）/1IT首轮通过；3应用HTTP制造孤儿、11内部恢复调用，另4成功GET/1缺失HEAD。身份/类型/配置桶/生成键/创建年龄/已知引用栅栏，暂停存储保留FAILED、真实DELETE后SQL拒绝再重试DELETED/幂等、ACTIVE字节保留，最终1ACTIVE/1DELETED/1对象。904输入/903声明与3证据一次HASHES_MATCH，5自有与YAML匹配。见failed-media-recovery契约/证据；无恢复HTTP/鉴权/扫描，调用方需独立授权，创建年龄非失败静置/迟到PUT证明，不能据此关闭系统Gate。

2026-10-26 12:41 媒体激活失败真实补偿：新ProductMediaCompensationHttpIT首轮1/1，4应用HTTP符合200/201/500/201；触发器拒绝前实际GET新对象/UPLOADING行，补偿后HEAD NoSuchKey/FAILED，基准字节保留，恢复新ID/键。4成功GET＋1缺失HEAD分列（探测总请求未计），最终2ACTIVE/1FAILED/2对象、商品/消息/任务0。897输入/896声明和3证据一次HASHES_MATCH，新IT/YAML匹配；旧mock/模块未重复。见product-media-compensation契约/证据；只证明补偿成功，删除失败恢复/孤儿清理/多实例仍待，人工SQL拒绝不当断连或提交未知。

2026-10-26 11:44 真实非PNG媒体上传：新ProductMediaFormatsHttpIT及合成helper，无生产改动；JPEG两扩展/MIME规范化、WebP/PDF/MP4共5接受及12坏头/MIME/另一有效格式拒绝，字节/长度/SHA/SQL与对象MIME一致，最终5ACTIVE/5对象且拒绝无额外行或对象。首轮5模块检查/1IT通过，18应用HTTP＋5直接GET，内部stat/list不计应用样本。896输入/895声明与3证据一次HASHES_MATCH，自有两Java及默认YAML匹配；见product-media-formats契约/证据。短签名契约不是完整格式结构/codec或内容安全，也未逐类型绑定发布、容量或系统验收。下一项可查真实激活失败补偿（旧仅mock），具体审批只删除本次新对象，避开并行增量确认整链。

2026-10-26 11:14 商品媒体真实大小边界：新增ProductMultipartBoundaryHttpIT发现整请求11MiB＋1时错误信封截断，仅默认Tomcat吞读改有界12MB，接收仍10MiB文件/11MiB请求。7相关检查首轮通过，最终新1IT/8应用HTTP＋3直接存储GET；三接受字节/长度/hash核验、四拒绝后无额外SQL记录/对象，三ACTIVE最终一致。初次非递归列表断言及第二次真实传输失败保留，不累计通过。896输入/895声明与3证据一次HASHES_MATCH，测试/YAML自有两份匹配；不是全量/任意大请求/类型安全/容量/系统验收。见product-multipart-boundary-contract.md与evidence/product-multipart-boundary-*20261026.json。下一项先查其他真实格式接受/拒绝覆盖，避开另一聊天的增量确认；普通搜索回退已有其659/24专项，不重复实现。

2026-10-25 22:22 真实创建商品到搜索：新ProductCreationSearchHttpIT经实际API生成产品/文件/主图/SKU和状态，再由生产租约/worker/assembler、本机合成Embedding、ES/IK及显式测试alias到BM25搜索。13检查/最终1IT通过，19应用HTTP＋1存储GET＋1合成Embedding分列；Outbox/任务3完成、版本5，ES滞后时下架已被当前目录过滤。首轮零库存默认SKU预期错误已修测试并留档，真实SKU由ES/详情核验；无库存不提供默认SKU。894输入/893声明一次SOURCE_CHANGED仅并行GuideConversationOrchestrationService，新IT1匹配，非共享工作区全量/系统验收。见product-creation-search-contract.md及evidence/product-creation-search-*20261025.json。alias/worker显式，正式provider/数据、语义质量/调度/容量/UI仍待；另一聊天644/32等引用结果独立按其报告，不并入本轮。

2026-10-25 21:44–21:51 Day54历史投影：messages接口只读完成助手的计划白名单和轮次，AVAILABLE/NONE/UNAVAILABLE三态，金额两位、明确历史属性，坏行不泄露raw metadata也不影响普通消息/引用。633单测（本切片新增8）、历史1/会话库10/游客反馈7/生成1共19集成通过；22历史HTTP证明owner/认领、失效会话、回放过期、Redis暂停、SQL503及零状态键，真实5轮生成的5计划也全部可读，生成回归66HTTP。见guide-plan-history manifest/契约；非owner沿用200空页而非404。历史cursor/保留期、UI、RAG理由/实际回退及正式质量仍待，G4/P0不关闭。

2026-10-25 21:20 商品媒体实际HTTP：ProductMediaJourneyHttpIT经登录创建商品/PNG上传/绑定/SKU/状态及公开访问，商品/文件不再预置，仅身份/叶分类/桶fixture。7项定向检查及新1IT首轮通过，36应用HTTP＋3本地签名GET分列；MinIO上传故障FAILED→恢复ACTIVE、权限/版本/字节SHA、公开及下架新入口404验证。旧签名URL下架后仍在5分钟有效期内可用，未验即时撤销或自然过期。最终对象1、ACTIVE1/FAILED1、主图/SKU各1、Outbox3，worker/ES未执行，不拼接历史fixture发布为系统完成。892输入/891声明HASHES_MATCH，新IT1匹配，见product-media-journey-contract.md及evidence/product-media-journey-*20261025.json。正式数据/provider、索引衔接、容量/并发与UI仍待。

2026-10-25 20:30/20:38 B01参数闭环：真实HTTP诊断19非法场景中15个被接受200，未复现500；两个自有控制器分别限制计数空参数、健康单个view=health，其他视图/授权不变。19定向检查、新1IT/32HTTP、受影响计数1IT/22HTTP通过；计数客户端范围旧忽略200同步400，保留角色/调仓/故障恢复。诊断不计验收。另一聊天已修正旧导购编译错误；本轮捕获当前应用main编译通过，最终906输入/905声明HASHES_MATCH、4份自有文件匹配。见dashboard-query-contract.md及evidence/dashboard-query-contract-*、dashboard-query-closeout-*20261025.json。不是全量、持续根构建或系统Gate；并行导购投影最终业务证据、前端与正式数据仍待。

2026-10-25 06:37 B01启用ES/MinIO健康：新DashboardEnabledDependenciesHttpIT使用实际四依赖及生产探测，MinIO缺桶DOWN、ES red为OUT_OF_SERVICE、ES/MinIO暂停DOWN及恢复UP通过，固定状态脱敏且模型NOT_CONFIGURED/NOT_PROBED、预算0。15项定向检查及最终1IT/16应用HTTP通过，6次ES夹具请求另计；首次误期望red=DOWN已按本地Spring 3.4.5实现纠正，仅改测试，不计失败为通过。901输入为保留兼容性基线，2份测试输入匹配，900声明一次SOURCE_CHANGED为3份导购历史文件，非当前根通过。见evidence/dashboard-enabled-health-{http,summary,build-inputs,manifest,freshness}-20261025.json及契约。空桶/索引对象文档0，未验正式provider、召回/上传、容量、前端或完整系统Gate；启用健康缺口关闭，当前根重集成等仍待。

2026-10-25 05:40 B01履约待办：FULFILLMENT_WAITING要求数据库FULFILLMENT_OPERATOR及fulfillment:manage，普通员工当前仓库、明确兼任管理员/履约全局；单一管理员与JWT高声明不扩权，同JWT调仓不清缓存立即换仓。与计数共享剩余预占订单/仓库组及ENABLED/地址/无shipment筛选，复合组ID及FIFO分页，不读PII/解密。35/35定向单测/架构（新增7）、新1IT/52HTTP及商品/平台/客服回归各1IT/46、40、42HTTP首轮通过。A2/B2/全局4、无仓0、shipment夹具后A1/全局3且同订单B组保留、数据库故障/恢复均覆盖；调仓/权限/shipment为隔离夹具，不冒充业务动作或生产撤权。899输入为保留依赖基线叠加，10份本轮文件匹配，898声明一次SOURCE_CHANGED为3份导购历史文件；不是当前根编译或系统验收。见evidence/dashboard-fulfillment-tasks-{http,regressions,summary,build-inputs,manifest,freshness}-20261025.json及契约。B01六类明细分层实现已具备，当前根重集成、启用ES/MinIO健康补证和前端仍待。

2026-10-25 04:39 B01客服活跃待办：dashboard?view=tasks&metric=SUPPORT_ACTIVE要求数据库CUSTOMER_SERVICE及cs-conversation:read，沿用CS-01跨用户/游客的员工全局元数据范围，不读取身份或原文；明确兼任客服的管理员可读，单一管理员不能借权限取得客服工作区。ACTIVE/未软删/未过期与计数共享，事务内固定数据库asOf，last_message_at/id分页，503不伪装空。28/28定向单测/架构（新增6）、新1IT/42HTTP及商品/平台回归各1IT/46和40HTTP首轮通过；内部实际JDBC注入2秒等待验证过期边界4/4→下一HTTP3，不计HTTP样本。897输入为保留依赖基线叠加，9份本轮文件匹配，896份声明一次SOURCE_CHANGED为3份导购历史文件，非当前根编译通过。证据evidence/dashboard-support-tasks-{http,regressions,summary,build-inputs,manifest,freshness}-20261025.json及对应契约。权限/关闭为隔离夹具，非生产即时撤权或关闭API；履约仓库明细、前端及P0继续待补。

2026-10-25 03:40 B01平台告警待办：dashboard?view=tasks&metric=PLATFORM_ALERTS要求数据库PLATFORM_ADMIN及health:read/alert:manage，保留现有告警读取门禁；计数权限不足以读明细。OPEN/ACKNOWLEDGED与计数共享筛选、CLOSED排除、有限分页及元数据白名单，无summary/trace/动作。22/22定向单测/架构（新增6）、最终1IT/40HTTP及商品回归1IT/46HTTP通过；首轮错误信封traceId断言失败保留，仅修测试后重跑告警。不代表当前根编译通过：895输入来自保留依赖基线叠加，7份本轮文件匹配，894份声明一次SOURCE_CHANGED为3份导购历史文件。证据evidence/dashboard-platform-tasks-{http,product-regression,summary,build-inputs,manifest,freshness}-20261025.json，契约dashboard-platform-tasks-contract.md。权限码变化/关闭状态为隔离夹具，前者显式失效合成缓存，不外推生产即时撤权或关闭业务API。当前导购阻塞、客服/履约明细、前端与P0继续待补。

2026-10-25 B01商品运营明细：view=tasks支持审核/商品失败/知识失败3类，工作角色与逐项权限、共享计数筛选、有界稳定分页及白名单输出。基线28项定向单测/架构、1IT/46HTTP通过，审核3/商品失败2/知识失败2一致、权限夹具变化同JWT逐项拒绝、暖/冷查库503恢复有证据。**当前共享源码因另一聊天的导购历史投影仍编译失败**；本轮未修复其文件，只在23:36已通过依赖基线上叠加本轮9份源码/测试，不能称当前全量或根构建通过。证据evidence/dashboard-product-tasks-manifest-20261025.json及freshness（SOURCE_CHANGED）、契约dashboard-product-tasks-contract.md。修复后需当前重集成；其他角色明细/仓库/owner范围、前端与P0仍待验。

2026-10-24 B01快捷入口：GET admin/dashboard?view=shortcuts按数据库工作角色/逐项权限返回固定站内路由，多角色并集最多11项，no-store；不授予动作权限，不接受客户端role/user/仓库范围。独立快照21项定向单测/架构、最终1IT/28HTTP首轮通过，真实角色API撤权/恢复后同一JWT变化、伪高角色声明拒绝、冷鉴权满池503/恢复、原计数/健康视图不变均有证据。11条前端路由存在性核对不是UI验收。证据evidence/dashboard-shortcuts-manifest-20261024.json（884份声明源码HASHES_MATCH），契约dashboard-shortcuts-contract.md；B01业务明细/前端、正式依赖和P0仍待验，不冒充全量测试。

2026-10-24 23:08–23:10 Day54槽位编排：可选guideTurn已将确认槽位用于真实向量候选及模型选题式1–2问，缺项/>20收敛、上限不问、充分时前3当前卡片，简短预算续答不需重复搜索词。593单测（本切片14新项，含并行健康6项）、导购1/接收4/SSE12共17集成通过，新导购64HTTP、25商品→3匹配SKU、6次Embedding/5次Chat均本地合成。真实ES/MySQL/Redis且无业务mock，修复DTO冻结和金额回放，故障/Prompt门禁/reset均验证。见guide-shopping manifest/契约；尚无RAG理由、实际普通搜索、历史guidePlan投影、增量自然语言合并/UI或正式质量，G4/P0不关闭。

2026-10-24 B01健康摘要：GET admin/dashboard?view=health要求数据库平台管理员及health:read，no-store；只映射基础设施固定状态与模型配置/NOT_PROBED，不泄露名称/维度/URL或读取任务明细。独立临时快照19项定向单测/架构、最终1IT及15次HTTP通过，MySQL/Redis实际UP→DOWN→UP、关闭ES/MinIO为UNKNOWN、模型预算均0，原计数默认视图仍可用。证据evidence/dashboard-health-manifest-20261024.json及dashboard-health-contract.md；4份新文件与测试一致，其他聊天4份导购源码变更使整体快照SOURCE_CHANGED，见dashboard-health-freshness-20261024.json；不宣称共享工作区全量通过。B01快捷入口/授权明细、前端、正式依赖和P0仍待验。

2026-10-24 22:15–22:17 Day54聊天接线：既有chat/stream可选guideTurn接入SQL消息/轮次幂等提交和PENDING→STREAMING唯一逻辑启动；完整输入绑定、原事件/在途回放、5轮上限、Redis恢复、未知启动不重领/超时FAILED、reset/认领后零成功引用/trace均有证据。573单测、聊天4/提交6/SSE12共22集成、新聊天72次HTTP通过；修复自完成后错误重验STREAMING和空回放200，前轮失败不计。见`evidence/guide-chat-admission-manifest-20261024.json`及对应契约。检索fixture/本地Chat，未用槽位编排候选/追问，不声明provider HTTP恰好一次、真实崩溃/多实例或G4/P0完成。

2026-10-24 21:38–21:41 Day54内部轮次提交：SQL原子保存两条消息与guideSlots/guideRound等快照和V16待投影记录，提交后Redis按固定revision幂等推进。569单测、提交6/迁移1/既有SSE12/确认1/状态1共21定向集成通过，确认58和状态45次HTTP。实际SQL回滚、Redis已写而SQL确认失败、TTL不续期、reset/过期/认领边界及助手状态/恢复保留快照有证据；前两轮夹具错误不计通过。见`evidence/guide-turn-commit-manifest-20261024.json`和`guide-turn-commit-contract.md`。轮次是已接收用户轮次，失败也计数；未接公开聊天、未验唯一模型启动或后台投影。Day54/G4/P0仍未关闭，历史manifest保持原始快照。

2026-10-24 Day54预览与明确确认：会话POST guide-proposals与/confirm已有owner/Origin/revision隔离、模型前后重校验、服务器槽位及目录指纹复核、Redis双key应用/同令牌幂等；预览先建空revision屏障，确认不推进轮次或写消息。09:33全量567/567（新增13项）、最终GuideProposalHttpIT 1/1、58次真实HTTP及11次本地合成Chat/预算一致通过；首轮断言编译错误不计通过。21:22接续未重跑，声明源码/归档一致，原JUnit摘录仍在但两份临时原日志缺失；可用性见evidence/guide-confirmation-closeout-20261024.json，原证据见guide-confirmation-manifest-20261024.json，契约guide-confirmation-contract.md。聊天轮次/消息metadata、正式provider和系统G4/P0仍未关闭。

2026-10-24 Day52受控目录映射：内部提案经过保守词法阻断后，实际MySQL精确映射当前有效叶分类、SKU OPTION轴与排除品牌；未知/歧义/冲突整份拒绝，成功均REVIEW_REQUIRED且需确认，不写状态/消息。全量554/554（新增13项）、GuideSlotCatalogMappingIT 1/1首轮通过，18项观测/17次本地合成Chat HTTP与预算一致；目录停用/软删/歧义/选项变化/同轴冲突及恢复有实际查询证据。消息/trace/guide-state key均0，无业务导购HTTP。证据`evidence/guide-slot-mapping-manifest-20261024.json`、边界`guide-slot-mapping-contract.md`；词法阻断不能证明语义完整，确认提交、消息metadata与完整导购仍待接，G4/P0未关闭。

2026-10-24 Day52模型提案契约：内部服务经真实MySQL ACTIVE Prompt/hash门禁、生产Chat HTTP和Redis每日预算取得带当前消息引文的槽位标签/金额提案。新增12单测、全量541/541、集成1/1首轮通过；17项观测、12次合成Chat HTTP，下一次每日门禁保留429/Retry-After且不发请求。坏结构/来源/数值、截断/空输出及provider429/503/超时均返回安全回退决策；缺/草稿/禁用/坏hash Prompt不调用模型。消息/trace/状态key均0。证据`evidence/guide-slot-extraction-manifest-20261024.json`，边界`guide-slot-extraction-contract.md`。未提供业务HTTP或真正执行搜索；字面来源不证明否定/语义质量，提案业务映射、状态/消息提交和全角色导购仍待接线，G4/P0未关闭。

2026-10-24 Day54短期状态补证：已有会话的GET/PUT guide-state与POST reset通过当前MySQL owner锁及真实Redis Lua/CAS/TTL隔离，游客写需可信Origin，非owner管理员同样404。全量529/529（新增8项）、最终GuideStateHttpIT 1/1、45次HTTP通过；并发一胜一冲突、重置及过期后的旧revision拒绝、严格JSON阻止客户端写轮次、非空游客槽位认领不自动继承、坏缓存/Redis暂停与数据库满池503恢复均有证据。5轮上限由内部应用调用验证，聊天消息0行；未据此验收生成式追问、槽位抽取或消息快照。契约`guide-state-contract.md`，证据`evidence/guide-state-manifest-20261024.json`，G4/P0保持未关闭。

2026-10-24 Day53内部导购候选补证：`GuideCandidateService`经生产Embedding客户端、本地合成HTTP、真实ES/IK和MySQL当前目录复核，支持精确叶分类/预算/同SKU规格/排除品牌/可选库存。新增6单测、全量521/521、最终应用集成1/1通过；12商品夹具、9项观测、10次合成Embedding HTTP。过滤滞后商品及SKU/库存事实，缺alias、暂停ES、Embedding503/维度错误均不冒充无结果；最终恢复2候选。证据`evidence/guide-candidates-manifest-20261024.json`，边界`guide-candidate-contract.md`。这是内部应用服务，尚无导购HTTP、会话归属/权限/限流、多轮槽位/reset或RAG推荐理由；合成向量不验收正式语义质量，G4/P0保持待验。

2026-10-24 B01待办计数补证：`GET /api/v1/admin/dashboard`按数据库角色及各项权限返回限定计数；22次真实HTTP、最终集成1/1与全量单测515/515通过。覆盖8账户实际登录、无工作角色拒绝、角色卡片隔离、当前仓库授权、同一JWT调仓、签名高角色声明与客户端范围不可扩权、明确管理员/履约多角色范围，以及数据库故障不返回假零、恢复后计数重现。证据见`evidence/dashboard-counts-manifest-20261024.json`，口径见`dashboard-counts-contract.md`。首次必填创建人夹具错误已修复且未计通过。仅计数投影，未读取业务原文；实时健康摘要、B01完整界面/入口/任务明细、业务创建流程和正式数据仍待独立验证。

2026-10-24知识发布与实际RAG补证：FAQ真实HTTP审核→inline解析/分块→生产索引executor/租约→本地合成Embedding→ES/IK→知识发布→实际检索/Prompt/Chat/SSE/引用事务闭环通过。修复ES文档ID与数据库chunk ID混用导致token后error的缺陷，源码绑定见`evidence/knowledge-publication-journey-manifest-20261024.json`。511项单测、最终整链1/1、27次HTTP按预期；索引后未发布不可见、发布验证ES故障无副作用、停用后旧ES文档不可用、回滚恢复均有证据。客服与商品运营承担FAQ审核/知识发布各自权限，消费者及无权限客服发布被拒绝。合成向量/模型不代表正式provider、质量、文件上传或定时调度验收。

2026-10-24 CS-01补证：`GET /api/v1/admin/cs/conversations` 已从实际会话读取结构化脱敏队列，按最近一次可见assistant回答关联trace与反馈；CUSTOMER_SERVICE及PLATFORM_ADMIN可读，CUSTOMER及PRODUCT_OPERATOR被拒绝。30次真实HTTP、最终集成1/1及全量单测510/510通过；已删/过期、分页、未知布尔语义、最新流式回答覆盖旧反馈和业务查询连接池故障恢复均验证。证据见`evidence/support-queue-manifest-20261024.json`。SQL不读取原文及个人身份字段，前端工单Mock尚需单独接入会话队列；不是P1接管/质量报表或正式数据验收。

- `evidence/role-http-20261023.json`：本轮 28 次 HTTP 断言的状态摘要，无 JWT、cookie、地址或 provider 密钥。
- `evidence/role-test-summary-20261023.json`：实际执行的 13 项名称、数量与时间；编译失败和容器启动顺序失败的尝试不计通过。
- `evidence/role-manifest-20261023.json`：本轮测试、授权代码与直接入口的 SHA-256，以及证据 SHA-256。
- `evidence/historical-suite-index-20261023.json`：本地既有 JUnit 计数、用例名、报告时间与 hash 的只读盘点；当前测试源码 hash 单独记录，历史执行并未与当前源码绑定，不作为新的系统 Gate 通过证据。报告缺失如实标记。
- `../day64/evidence/rag-sse-manifest-20261023.json` 的 6 个源文件与 2 个证据文件 hash 本轮复核一致，保留原始 12 项执行结果，不重复计数。

冷 RBAC 满池是公共鉴权依赖的故障测试，覆盖每个角色进入应用前的拒绝与恢复；不表示五个业务域各自的数据访问、存储和外部依赖均已演练。管理员购物车拒绝仅针对数据库中单一管理员角色，不禁止被明确授予 CUSTOMER 的多角色账户。

## 下一步执行顺序

1. 交易/履约、商品发布、审计、客服只读队列、知识到RAG引用、工作台计数、导购状态/确认/轮次/幂等接收、槽位候选/选题式追问及历史计划投影已有分层证据；B01计数/健康/快捷入口及六类待办有独立切片证据，启用ES/MinIO健康已有后续证据；参数路由契约及当前计数重集成已有20:38补证；其他业务按依赖影响核验，界面、容量与正式数据仍待。Top-3已有引用/回退/编辑/说明价格/质量参考及真实发布主图；自动调度、续租与可见性已有成功延迟补证，下一项自动依赖故障重试恢复。较新revision取代旧在途提交资格，普通回退受前100窗口限制，开放语义/正式质量仍待，不等于完整导购或系统验收。
2. FAQ/RBAC故障、失败导出文件清理和模拟停滞任务终止已补证；实际多进程调度/晚到写入/存储对账、并发发布及正式数据容量保持独立边界。前端只读队列尚待接入；P1质量报表与接管不以P0队列完成而提前接收。
3. 使用已批准的正式索引/数据集进行整链验收。真实模型 provider 探针需要明确授权具体服务、凭据和调用范围；普通后端开发授权不包含读取或使用真实密钥。
4. 完成计划中的全角色流程、安全、并发、性能与故障矩阵后才复核 G6。MCP 执行、历史会话和其他 P1 不因当前入口门禁通过而提前接收。

## 2026-10-24 自动完整性核验补充

`backend/tools/p0-gate/verify_evidence.py` 首次盘点10份Day64/Day65清单，6份声明文件匹配、4份源码已变化。后者为旧读取基线、改动前写链路快照、旧交易专项及事务断连专项；具体路径和hash见`evidence/evidence-freshness-final-20261024.json`。其中文件变更有后续切片的合理原因，不能把旧清单直接当作当前源码通过，也不应把失配自动判为业务回归失败；先分析变更与覆盖关系，必要时定向补证。

工具专项12/12通过，摘要及工具源码hash见`evidence/evidence-freshness-tool-validation-20261024.json`。它只校验清单已声明的文件，不判断未声明依赖或测试结果，始终标记`gate=NOT_EVALUATED`。审计导出并行修改期间的失败构建不计入本矩阵通过项；其最终证据另行绑定。


## 2026-10-25 Day54 商品专属摘录引用补证

CANDIDATES 最多3卡接入商品专属原样知识摘录及 citationOrdinal；通用资料/其他商品不作当前商品理由，adapter 新增 ES/MySQL 商品归属一致性复核。回答/guidePlan/trace/hit/citation 同事务完成后发送 token→citation→done。selected_for_prompt=false，EXTRACTIVE_GUIDE 用途不冒充模型生成；历史摘录必须与同消息持久化引用商品/序号/原文匹配。无证据、依赖失败与无效证据明确不可用。

最终644/644单测（新增11）及导购1、历史1、会话库10、游客反馈7、知识发布1、SSE12共32集成通过。73导购HTTP、25合成商品、4知识文档、1引用、16Embedding/5Chat本地HTTP；伪造归属、通用混用、来源停用历史及引用写入失败回滚有证据。前轮架构测试越层及事件顺序失败已留档并修复，不累计为通过。1121声明源码/构建/迁移及3证据hash匹配；见guide-evidence-*20261025.json与guide-recommendation-evidence-contract.md。

本切片为可追溯的资料摘录依据，不含场景适配/优劣推理、实际普通搜索回退、自然语言增量合并及前端；知识检索与提交间不持发布锁。无正式provider/数据/容量验收，不关闭Day54/G4/P0。下一项实际搜索回退须保留已确认硬约束及失败语义，不能直接丢弃规格/排除品牌。


## 2026-10-25 Day54 实际普通搜索回退补证

SEARCH_FALLBACK实际执行BM25前100召回，再以当前MySQL同一SKU复核预算、全部规格、排除品牌及库存，最多展示10项；不使用索引最低价/库存先过滤。新增ordinarySearch的EXECUTED/NOT_EXECUTED/UNAVAILABLE及独立窗口计数，依赖失败不等于空结果，filtered不冒充索引陈旧。回退不新增模型调用/轮次，未确认scope或超长查询不静默忽略/截断；严格历史兼容旧动作型记录。

最终659/659单测（新增15）、导购1/历史1/接收4/账本6/SSE12共24集成首轮通过。86导购HTTP、25合成商品、4知识文档、1引用、17Embedding/7Chat本地HTTP；实际回退3项匹配SKU、无模板25结果展示10、ES不可用/恢复、历史无重搜、长查询/未确认scope不执行均验证，既有原子引用回滚保留。1125声明输入与2证据hash匹配；guide-fallback-*20261025.json和guide-ordinary-search-fallback-contract.md，旧证据不累计。

下一项自然语言增量提案与明确确认，再接UI和综合适配/比较理由；无正式provider/数据集/容量或全角色验收，不关闭Day54/G4/P0。回退保留硬约束，但关键词、索引分类/状态和前100窗口可能漏掉目录中其他可用商品，不宣称全目录结果或深分页。

## 2026-10-26 Day54 自然语言增量确认补证

公开guide-proposals可选严格MERGE，以当前owner/revision已确认槽位为基线，仅抽取当前消息；未提及字段和库存偏好保留，预算分别更新、规格按code更新、排除品牌去重追加。完整合并目录复核、明确布尔确认、空状态revision屏障及既有REPLACE兼容保留。合并冲突/取消/无变化不签发token；模型调用释放owner锁，返回后版本冲突不能覆盖并发显式编辑。

673单测（新增14）、目录/抽取/购物链/状态4集成通过；确认HTTP初轮夹带未知字段却期待200失败，严格接口实际400。只修测试并加首次MERGE/仅当前消息断言后，最终确认1IT、98HTTP、24本地Chat/预算一致通过；最终5IT来自两轮，不计失败/重跑重复。1128声明输入/2证据HASHES_MATCH，包含并行新测试快照而不声称已执行该测试。契约guide-incremental-confirmation-contract.md，证据guide-incremental-*20261026.json。

不宣称自然语言清空/删除/库存切换或开放中文语义；完整显式编辑仍可用。下一项增量确认到公开导购/历史整链，再补综合适配/比较理由与UI。正式provider/数据/容量及全角色验收仍待，Day54/G4/P0保持部分完成。

## 2026-10-26 Day54 增量到导购与历史整链补证

同会话公开MERGE/确认→真实聊天/历史已补：预览black不应用时仍22候选；聊天推进revision使旧提案409，重预览确认后3同SKU/价格100/专属引用；再确认blue后19候选，旧black历史计划/引用保持且读取无检索。SQL用户消息快照UNSET/UNSET/black/blue，最终round4，确认不推进轮次，回放无额外模型调用。

只增强既有购物链，最终1IT/114HTTP（原86＋新增28），27Embedding/13Chat含4抽取，25商品/4知识文档/2引用。首轮模型fixture忽略固定system guard而错分响应，失败保留；修测试路由和SQL快照查询后通过，无生产/迁移改动。上轮673单测不重跑，重复IT不累计。1130声明输入/2证据HASHES_MATCH，包含并行媒体测试快照不声明运行；见guide-incremental-shopping契约及同前缀证据。

下一项综合适配/比较理由证据约束，再补UI/正式质量/容量/全角色；自然语言删除/清空/库存切换仍待，不关闭Day54/G4/P0。

## 2026-10-26 Day54 候选说明与展示价格比较补证

新增assessment记录同SKU硬条件摘要、精确商品引用的明确肯定场景表述及全部展示价格配对；只复用原citation，不因卖点/场景词共现推断适配，否定/已知模糊表述提示核对。价格按当前匹配SKU计算，范围DISPLAYED_MATCHING_SKUS，不改变向量顺序或产生新模型调用。历史复算商品/分类/预算、场景状态/序号与全部配对；未知/缺字段/篡改差额使计划UNAVAILABLE，引用仍保留，旧历史兼容。

首轮22定向、680全量单测（新增7）/24集成通过；122购物HTTP、25商品/5知识文档/4引用、31Embedding/13Chat全本地合成。SQL第二SKU110而原索引夹具100，实际比较100/110/100、差10/0/10；明确/否定/缺证据3类和历史/回放/篡改失效验证，MERGE与旧故障回归继续通过。1133声明输入/2证据HASHES_MATCH，见guide-assessment-*20261026.json及guide-candidate-assessment-contract.md；快照非逐文件执行/系统验收。

下一项质量样本与条件/不确定/否定范围覆盖；不声称开放中文蕴含、来源真伪或综合适配/优劣理由已验收。正式provider/数据/UI/容量/全角色与Day54/G4/P0仍待。

## 2026-10-26 Day54 场景来源V2质量参考补证

68条冻结合成开发参考样本先复现34误判肯定，V2增加语句边界/当前主体与已知模态、条件、转述/广告/指令阻断后，同输入12肯定/56拒绝全部匹配。新结果带scenarioPolicy=GUIDE_SCENARIO_LITERAL_V2，安全旧历史缺省V1继续可读，未知版本拒绝；V1也须当前复核，旧不确定误判使计划UNAVAILABLE，正文/引用仍保留，无重新生成。标签由代理编写且用于开发，非独立盲测/正式语言质量。

683单测（新增3）通过；首次同版本知识覆写夹具被immutable ES校验正确拒绝，其余23IT通过。仅修夹具为新版本后购物1IT/130应用HTTP通过，最终24不同集成分两轮组成，不计失败/重复。25商品/5来源/6引用、35Embedding/13Chat本地合成；不确定原文正常2引用但无肯定场景，旧V1绕过失败，历史/回放不再生成。1136输入/5证据HASHES_MATCH，resource/归档/前后dataset hash一致，见guide-scenario-quality-*20261026.json及契约。

下一项受控自然语言删除/清空/库存操作；正式资料/provider、独立质量评审、UI、容量和全角色仍待，Day54/G4/P0不关闭。

## 2026-10-26 Day54 显式清空/删除/库存确认补证

MERGE整条受控命令支持预算/场景/分类/规格/品牌排除/全部偏好清空、精确规格名称或明确代码移除、库存开关；混合/模糊/重复/相反不签部分提案，明确代码可移除停用旧轴，剩余状态完整目录复核。来源EXPLICIT_SLOT_EDIT无Prompt/Chat，模板停用也可预览，但依旧需true确认及owner/Origin/revision/token/目录屏障。清空不重启轮次，源标记保留至消费，模型旧JSON字节兼容；旧二进制新格式及滚动发布未验。

首轮696单测（新增13）/26集成通过；136确认HTTP、23Chat/预算一致，显式全程零新增；155购物HTTP、25商品/5来源/10引用、45Embedding/15Chat本地。候选3→4→23→24、库存快照true/false/false/false，清空后追问及历史可读，确认不占轮次；歧义/失效轴、无变化TTL、reset及旧模型确认回归验证。1140声明输入/3证据HASHES_MATCH，见guide-explicit-edit-*20261026.json及guide-explicit-slot-edit-contract.md，旧轮不累计。

下一项真实创建商品/知识发布到导购候选引用衔接；任意自然语言/混合赋值操作、正式资料/provider、UI、独立质量/容量/全角色与Day54/G4/P0仍待。

## 2026-10-26 Day54 真实创建发布到导购及主图修复补证

新IT通过实际商品/图片/SKU/状态、来源/TXT上传/发布、MERGE确认、导购/回放/历史；生产商品worker3次和知识解析分块索引executor1次显式驱动，商品alias显式发布。SQL仅身份/目录/Prompt bootstrap，无业务或ES直接夹具。首轮暴露导购SQL固定NULL主图，现取当前有效媒体并只允许规范站内file路径；外链/签名/遍历/非法ID拒绝，图片实际字节一致，下架后404、历史原计划仍在。

29定向/新1IT、全697单测/旧购物历史2IT通过，合计3不同集成分轮；空图失败及record同名编译错留档不计。40应用HTTP＋1单列存储GET，10Embedding/3Chat本地合成，唯一商品/SKU/来源/chunk及2引用；发布/回滚可引用、未发布/停用不可引用，源ES仍在也不绕过；5轮后409、下架旧索引未更新时新候选0。1144输入/2证据HASHES_MATCH，含并行恢复3源码快照不声明其验收，见published-product-guide契约/证据。

下一项自动调度时序补证；零库存展示不等于购买授权，正式provider/资料、UI/独立质量/容量/多实例和全角色G4/P0仍待。

## 2026-10-26 Day54 自动调度与续租时序补证

真实商品/知识生产定时器以1s测试扫描/心跳自动领取，源码无直接poll/claim/execute/process调用；商品alias仅业务前部署夹具初始化1次。两道Embedding阻塞期间owner保持，heartbeat_at/lease_until推进且API响应；商品未投影0候选、知识未完发布409，成功索引不自动发布，明确publish后导购引用/回放/历史成立，自动下架后新会话0候选。

新1IT首轮及补强后通过，仍只计1不同用例；34应用HTTP、9Embedding/4Chat本机，3PUBLISHED事件/4成功index jobs/1引用，两道主动释放、重试总0。697及旧集成未重复；归档1147输入/2证据HASHES_MATCH，收尾仅并行两恢复Repository文件SOURCE_CHANGED，测试hash/证据保持一致，差异见scheduled-product-guide-closeout，原快照不变，不证明当前全工作区构建或恢复验收。

下一项自动依赖故障与重试恢复；默认生产时序/SLA、进程死亡/租约抢占/多实例、正式资料/provider、UI/独立质量/容量/全角色仍待，Day54/G4/P0不关闭。

## 2026-10-26 Day54 自动依赖失败与真实退避恢复

RetryingProductGuideHttpIT以实际双调度器覆盖商品/知识各一次Embedding503→RETRY_WAIT→真实30秒退避→同任务新owner恢复；无worker直调、SQL时间重写。等待期间旧商品投影/0候选、知识0chunk且发布409/无引用，恢复1chunk/ES文档，明确publish后1引用，回放/历史不新增模型。

首轮新1IT/27应用HTTP通过，10Embedding/2Chat本机合成；最终4成功任务/2重试、错误码清空。1158声明输入/2证据归档HASHES_MATCH，历史697及旧IT未重复；不声明并行媒体验收。见retrying-product-guide契约/证据。持续失败终止、崩溃/抢占/多实例、正式资料/provider、UI/质量/容量/全角色仍待，Day54/G4/P0不关闭。

## 2026-10-26 Day54 自动重试耗尽与终态

实际双调度器并行走完30/60/120秒退避，各初次+三重试=4次本机503，同job/新owner；最终FAILED且retry_count=max_retry=3，商品outbox DEAD，无租约/期限，耗尽retry API各409。失败旧知识0chunk、发布409，商品0候选，无引用。

新1IT/33应用HTTP通过，12Embedding/4Chat本机，8预期503；provider恢复后新商品事件/知识版本正常成功，随后10秒87观察旧终态及完成时间/计数不变。最新1159输入/2证据归档HASHES_MATCH、测试运行中hash一致；此前恢复1IT另计、历史697/旧IT未重跑。契约exhausted-index-jobs/API7.19/证据及当日报告已同步。下一项知识过期重领预算；崩溃/真实多实例、正式provider/资料/UI/独立质量/容量及全角色仍待，不关闭G4/P0。
