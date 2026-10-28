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

2026-10-27 18:07离线检索指标准备：新增独立Python标准库工具，Recall@5/观测窗口MRR/NDCG@K、原排名重复来源首次计分、无标注null、失败与合法空分开、成功与故障计零宏平均、冻结单检索器/参数及完整样本/唯一trace。最终25工具用例通过（初23后补2且随契约变更复验，不相加为48）；CLI仅2合成排名样本/1预热3正式，业务/模型HTTP0。见retrieval-metrics-tool-validation-20261027、synthetic-final结果及契约；源码hash归档时记录，无运行前隔离快照。不是80条黄金集/20%复核/真实检索质量、B19/P1执行、全量或系统Gate。Embedding限定补丁仍待人类答复，未应用/重测；B05并行HTTP最终归档待另一聊天，未接手。

2026-10-27 13:51 B21 Embedding超时候选：管理/版本/审计及读取端口已写，拟议消费者仅临时快照。73不同定向分轮通过（初70/3新桩错误，只补失败3，新19/旧54），新HTTP IT仅编译1.421秒，实际HTTP0。精确客户端/安全四行补丁已请求具体许可、根保护文件未改，不扩展旧Chat/AI入口许可。13:53追加启动/安全18通过，跨阶段91不同定向、969输入，73未重复，实际HTTP仍0；见embedding-timeout-candidate-startup-20261027及原proposal-validation/候选契约/当日待批准报告；不是生效/当前根全量或系统Gate，真实Embedding延迟/数据质量仍待本专项后续，B21其他范围继续独立。

2026-10-27 12:46/12:47 B21 AI入口开关闭环：具体“允许这份限定补丁”后接通RAG消费者，精确六行安全规则保留/不覆盖并行/admin/ai。固定三布尔管理/版本审计与公开投影，问答/导购/游客独立，新POST含幂等重发受控、已接受流和所属历史/GET回放/状态重置保留。当前快照启动18通过、新IT首轮1/1、61应用HTTP含5登录+3本机Chat另列；原候选30只按历史阶段引用，跨阶段48非本轮全量。并发200/409、4版本4审计1ACTIVE、权限夹具403/坏配置满池503/审计回滚、最终消息6/trace3/引用3/ChatUsed3/Embedding0通过。948当前输入/949声明与3证据一次HASHES_MATCH、14自有Java/两YAML匹配；见assistant-entry-settings-*20261027和当日闭环报告。旧待批准阶段保留，当前不是该许可阻塞；检索为合成fixture，非真实ES/正式模型/质量/UI/容量/多实例/B05执行或系统Gate，B21其他参数继续待。

2026-10-26 23:12 AI入口开关候选：管理/公开投影/版本审计及拟议RAG消费者已写；30逻辑用例分轮通过（初1架构失败来自测试包归属，归bootstrap后只重跑接线6/架构5，服务19未重复）。HTTP测试仅编译，真实应用/模型HTTP0；保护Controller及6行路由尚未获具体批准、未应用。见assistant-entry-proposal-validation-20261026/候选契约/待批准报告，不把存在bean、临时拟议代码或编译当开关生效/系统验收；其他工作按最新事实独立推进。

2026-10-26 22:01/22:03 B21 Chat请求超时：新读取/严格确认发布、版本/审计及实际请求消费者，当前DB管理员/config权限；具体保护补丁获明确“允许这份限定补丁”后应用。66不同定向分轮通过（首48中4测试模拟地址失败后仅4修正补跑，另主应用18），新IT首轮1/1、34应用HTTP/4登录+4本机Chat HTTP，3版本/3审计/1ACTIVE+2RETIRED，ChatUsed4/Embedding0。3.4s同头延迟在6s成功、3s超时、4/5s成功；立即头/3.3s后SSE正文在3s请求超时下仍完成，不能称全流期限。并发/回滚/权限/依赖恢复有证据。934兼容输入/932声明对根仅B05两文件漂移，3证据/13自有Java/2YAML匹配；见chat-timeout-settings-*20261026及报告契约。不是当前根/全量/正式模型/UI或系统Gate；其余开关等仍待。

2026-10-26 21:22/21:24 B21限额发布：固定非敏感模型每日尝试数GET/POST已接版本/审计/运行时消费者，当前DB ACTIVE管理员/config权限、严格确认和expectedVersion；仅该精确路径四行获用户委托安全决定后放行。首轮33定向+主应用18分轮51通过，新IT首轮1/1、64真实HTTP含4登录。24成功API版本/24审计/1ACTIVE+23RETIRED、历史20，CHAT/Embedding已用1/2未重置；生产内部consume验证0/降低上限，并发200/409、审计拒写原子回滚、坏配置/满池/Redis故障503及恢复通过。内部调用与MockMvc均不当模型HTTP，正式模型0。922输入/920声明与3证据一次匹配、两YAML/13自有Java匹配，见model-budget-settings-*20261026及契约报告。B21其他开关/超时/检索发布和前端仍待；配置读取/Redis准入不是分布式事务，不替代费用、容量/多实例或系统Gate。

2026-10-26 19:45 平台告警业务操作补证：新AlertLifecycleHttpIT最终1/1、36真实应用HTTP含3登录；首轮告警3/模块5共8检查通过，IT两轮测试预期错误保留不计，后仅该IT通过。实际确认/关闭、重复409、并发200/409仅一审计、操作者/action/after_json/响应trace核验；审计拒写使确认/关闭原子回滚并可恢复，暖DB满池503状态/审计不变。工作台计数3→3→2→1→0/最终待办0，3CLOSED/6成功审计、消息/trace/索引任务0。初始告警为合成夹具，非监控生成；未改生产源码/配置/安全/迁移。908输入、907声明与3证据一次HASHES_MATCH/YAML及新IT匹配，见alert-lifecycle-*20261026、契约及当日Day60报告；不替代UI/自动监控/正式资料provider/容量/多实例与系统Gate。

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

## 2026-10-26 知识过期重领共享预算

修复RUNNING租约过期重领不计次数：过期重领消费共享预算，耗尽job/version一起FAILED/KNOWLEDGE_LEASE_EXPIRED，清租约/心跳/期限；PENDING/RETRY_WAIT不重复消费，ACTIVE版本仍禁止。默认次数/60s租约/依赖退避不变。

728应用全量单测、Repository9整体成功；最终新租约7/HTTP重试1整体成功，完成13在首轮整体失败命令内通过（两项旧ACTIVE夹具已修正）。最终30不同IT分轮组合，不称单次30整体绿；新方法8、728含并行媒体不归本轮新写。7项覆盖旧owner/并发/触发器回滚/混合预算，HTTP27请求、10Embedding/2Chat本机。1160声明输入/2证据归档HASHES_MATCH，见knowledge-lease-recovery契约/证据/API7.20/报告。

逻辑过期不替代实际OS进程死亡/60s租约后重启抢占；下一项补该链。多实例、迟到ES对账、正式provider/资料/UI/质量/容量/全角色仍待，Day54/G4/P0不关闭。

## 2026-10-26 知识worker实际进程死亡与重启

两独立worker JVM顺序启动，首个Embedding等待中强制终止并确认退出；第二个在原默认60s租约前ready，477次只读检查未提前接手，到期后同job新owner/count1自动成功。API宿主继续服务，真实上传/索引后仍INDEXING、明确发布才1引用，回放/历史无新增模型；最终1知识job/1chunk/1ES文档。

首轮新1IT/25应用HTTP通过，8Embedding/1Chat本机，历史728单测/30分轮IT未重复；1163输入/2证据归档HASHES_MATCH。只新增两测试/支持源，额外并行AlertLifecycleHttpIT不声明验收；子进程清环境、生产classpath、仅自建Process、target内合成配置/日志，无正式秘密/外部提交。见knowledge-process-crash契约/证据/API7.21/报告。

单次知识Embedding前死亡/顺序重启不代表并发多实例/连续崩溃预算/迟到ES或整个API故障。下一项商品worker进程恢复，正式资料/provider/UI/独立质量/容量/全角色仍待，不关闭G4/P0。

## 2026-10-26 商品worker实际死亡与投影恢复

真实商品JVM在Embedding等待中强制终止，第二JVM在旧60s租约前ready，489次检查不提前抢占；到期同Outbox/job换新owner/token，两表retry1，恢复前search_version3。独立知识宿主完成真实资料上传/发布但未投影商品仍0候选；恢复业务4/ES外部5后卡片与1引用/回放/历史成立，随后下架5自动投影、旧历史保持。

初轮仅外部/业务版本错误断言失败，按既有v+1协议修正后同1IT最终通过（不计重复/失败）；26应用HTTP、8Embedding/4Chat本机，3PUBLISHED商品事件/4SUCCEEDED任务/总重试1。1165输入/2证据归档匹配，既有源较上一快照不变，728/30IT及知识进程仅历史。见product-process-crash契约/证据/API7.22/报告；没有生产或默认配置变动。

下一项ES写后SQL确认前死亡的幂等重放；当前不等于多实例/连续崩溃/迟到写入/整个API故障，正式资料/provider/UI/质量/容量及全角色仍待，G4/P0不关闭。

## 2026-10-26 商品ES写后/SQL确认前实际死亡重放

合成商品行锁制造真实ES已写/可搜索业务4外部5、SQL进度3且任务未确认窗口；锁内终止实际worker，rollback释放无业务写改。原60s租约前新JVM ready，506检查不抢占；到期同事件/job新owner/token/count1，SQL成功推进4，ES全部内容、非空序号/任期/外部5保持，支持REPLAYED路径（未独立代理统计409）。有效ES命中+实时SQL资格仍允许确认滞后窗口卡片读取，未发知识仍无引用；发布、回放/历史、下架/旧计划均通过。

首轮新1IT/26应用HTTP通过，8Embedding/2Chat本机；历史728/30及旧进程用例未重复。1177输入/2证据归档匹配，含并行预算改动不声明其验收，收尾仅预算IT变化见closeout，本轮测试/证据保持，原快照不覆盖。见product-postwrite-crash契约/证据/API7.23/报告；本轮仅一测试新增。

接续P0矩阵B05单品/全量重建执行；多实例/任意晚到写入、默认时序/容量、正式provider/资料/UI/独立质量/全角色仍待，G4/P0不关闭。

## 2026-10-27 B05持久代际与双写底座

V17新增重建任务/代际/分项三表，无旧表/历史改写；active持久路由，building先写/active后写且单次向量，tombstone同序。未发布代异常可原子失败/清绑定继续旧代；PUBLISHING不允许弃新代只写旧代。真实ES冲突/坏mapping/SQL拒写回滚及失败代唯一约束均验证，当前代切换仅SQL夹具、没有实际alias发布。

793应用单测/13不同IT分轮通过（新9unit/5IT、旧worker6/迁移1/导购1），目标12unit不重复；155HTTP、45Embedding/15Chat本机。1206输入/2证据归档匹配，11本轮源绑定，793含并行模型设置不归本轮新写。见product-rebuild-routing契约/证据/当日报告、V17迁移登记及完整execution-plan。

仍无重建受理/后台扫描/调用限额执行/明确发布恢复/管理员幂等审计API，不能描述为完整B05；接续上述链后做HTTP和单品修复。混合旧writer不支持、现有库未迁移、无正式provider/秘密/推送部署，G3/P0不关闭。


## 2026-10-27 B05内部受理与分批执行到READY

V18前向追加契约及未来发布字段，内部受理/状态/取消复核当前DB ACTIVE平台管理员+maintenance:manage，namespace加锁后二次查幂等键，任务/绑定/审计同事务。默认关闭；全目录含tombstone按主键分页，maxRetries+1调用前持久预留/不退款、每日HTTP预算照常；60s租约/token、独立心跳、期限与游标/分项栅栏，过期owned代失败不自动付费重做，正常批末释放后继续。READY保留旧alias/search_version。

完整830应用单测/157类，23不同IT分轮通过（最终执行10+旧worker6+路由5同命令21，迁移1在此前混合失败命令单独通过，导购1后续通过）。新31unit/10IT；初种子数量及次unsigned Long断言两轮失败保留，仅修测试。新执行47.716s/本机模型HTTP9/每日预算9/应用HTTP0，12行含11tombstone READY、旧_seq_no/alias不变、取消中请求/撤权/超限/真实拒写及并发同键验证。旧导购155应用HTTP、45Embedding/15Chat另列。

product-rebuild-execution-*20261027证据1227源/3证据HASHES_MATCH，25本轮源及YAML hash另列；当前830含并行设置不全归本轮。显式poll、principal/目录/ACL/期限夹具，不是管理员HTTP/JWT或自动调度；未访问真实provider/秘密/现有库或部署。明确发布/alias恢复/覆盖/版本确认、HTTP闭环、单品修复及正式质量/容量继续待，B05/G3/G4/P0不关闭。


## 2026-10-27 B05内部明确发布与恢复到PUBLISHED

当前DB平台管理员/maintenance权限及明确PUBLISH/代际/契约确认、自然幂等审计；先PUBLISHING、可恢复发布租约再ES，严格单一alias/filter/路由及目标mapping、manifest逐项/当前目录版本覆盖。remove旧alias mustExist保护晚到切换；未知HTTP/SQL结果不猜失败，按实际target恢复DBactive/清building，独占活动槽保留至search_version分项GREATEST/最终审计。撤权阻止source侧新切换，可明确再授权；target侧安全收尾不受旧actor/provider阻断。

849应用单测/159类和37IT同命令通过（发布13/执行10/增量6/路由5/迁移1/存量升级1/导购1），新增19unit/14IT，早期目标53/初21不累加。发布13场景16本机模型HTTP/16预算含回填及两次增量，应用HTTP0；14任务最终PUBLISHED、旧索引全保留。真实代理1次切换响应丢失、SQL激活/确认拒写、撤权再授权、过期token/并发、第三代后晚到旧请求、新目录行/版本及错误manifest同数校验通过。V17已排队任务真实升级V18后NULL契约固定失败/0成本，旧历史代不复用。

旧执行9/9模型与预算；导购155应用HTTP+45Embedding/15Chat另列。product-rebuild-publication-*20261027证据1240源/4证据HASHES_MATCH，20本轮源另列，849包含并行设置不全归本轮。Tomcat类末AsynchronousCloseException与AFTER_CLASS关停一致、HTTP断言通过，保留日志事实不推生产SLA。

当前仍是显式poll/principal/SQL故障夹具，service重构造不是OS进程死亡；严格管理员HTTP/JWT/自动调度、单品修复及正式质量/容量/UI待。付费回填上限与当前目录10000验证上限分开；混合旧writer和任意手动并发改alias不支持。无真实provider/秘密/既有库迁移/推送部署，B05/G3/G4/P0不关闭。


## 2026-10-27 B05管理员HTTP与自动执行发布

新六资源操作、严格闭合/规范输入、限定URL和方法维护授权、当前DB ACTIVE平台管理员、独立JSON/OpenAPI/bearer及no-store。真实JWT即便具maintenance但非平台role仍403，SQL撤权/恢复、池满503/恢复、400/404/409均有HTTP证据。23商品/主图/SKU经HTTP创建，自动构建心跳/取消后新代READY、双并发明确发布、23分项跨20批确认、检索/真实图片/导购/后续编辑下架形成闭环，无手动worker。初始部署alias是明确夹具。

80应用HTTP+1本机存储GET，6Embedding/1Chat，发布额外Embedding0。NULL品牌误读0及上架通用编辑漏Outbox为实际生产缺陷，修复后同事务拒写503回滚、解除后自动写新代5/6而旧seq_no保留；不自动追溯旧编辑计费。新16unit/1IT，当前880应用单测/163类及44IT同命令通过；15并行超时新增不归本轮，其他原商品编辑4/创建搜索/自动知识/155导购回归分列，不混算为一场HTTP。

product-rebuild-http-*20261027证据1254源/10证据HASHES_MATCH、11本轮源；失败attempt2/3/4及日志hash保留，最初无HTTP文件不重造。闭合模型形状断言未放宽；类末AsynchronousCloseException与AFTER_CLASS关闭一致，断言通过不推生产SLA。单JVM/1s测试时序、合成身份/目录/提示模板/初始alias/SQL故障及本机模型；无真实provider/秘密/现有库升级/部署。单品修复、UI/正式质量/容量仍待，B05/G3/G4/P0不关闭。

### 2026-10-27 BE-B05 单品修复与同契约向量复用

- 新增严格/index-repairs预览及REPAIR受理，当前DB ACTIVE平台管理员/维护权限、规范ID/UUID、闭合七字段/独立OpenAPI、幂等跨全量/单品空间；任务详情增加operation/repairProductId，仍独立PUBLISH。
- 来源必须同契约已PUBLISHED。完整新代仅目标生成向量，其他在售商品核对来源业务/external版本与嵌入文本、合法向量后用当前SQL重组公开元数据，墓碑不调用模型；非目标失败不自动扩大付费范围。复制为O(N)，不是单行操作，目标已经花费不退款。
- 真实HTTP4件商品含3在售/1草稿，53应用请求（3登录/1OpenAPI）与8本机Embedding/Chat0。全量3调用、目标修复1、非目标损坏失败场景0、取消READY修复1、墓碑修复0；坏目标同版本向量在新代修复，业务4/external5不变，最终代6，旧索引保留、自动worker无手动调用。零调用复制失败特指目标排最后，不能泛化到已调用目标的顺序。
- V19纯前向DDL范围/来源FK/CHECK/历史索引，V15/V17到19/重复运行通过，旧行NULL保持全量。FK/CHECK可能扫描/锁，不承诺零停机；既有库未迁移、V1-V18未改。真实约束拒绝NULL错配与自引用。
- 当前同一命令893应用单测/165类及45IT（12类）全通过，新增13unit/1HTTPIT；定向39单测与此前3IT被覆盖，不重复累加。完整输入1264项在执行前后无漂移，29本轮源、8证据由独立校验器HASHES_MATCH绑定。既有并行模型设置用例包含在总数中，不全归本轮新写。
- 失败轮据实保留：两轮Mockito快照夹具、GetResponse泛型编译，以及新增仓储final导致真实Spring CGLIB启动失败（生产修复，非纯夹具）。完整回归未掩盖失败；参见product-single-repair契约/证据与当日单品修复报告。
- B05仍部分完成：商品运营角色范围/UI、旧代清理与正式质量/容量/多实例继续待；模型指纹不证明语义质量/同名权重不变，不支持同代混合不同模型或旧worker。无真实provider/秘密/外部提交/部署，G3/G4/P0不关闭。下一步准备旧代保留/清理的只读候选核对，实际删除必须另有具体范围授权。

### 2026-10-27 BE-B05 旧代清理候选与首次部署初始化保护

- 新增GET/index-cleanup-candidates，当前DB ACTIVE平台管理员+maintenance:manage，JSON/no-store、规范keyset、默认10/最大20，仅当前namespace已知任务目标。返回物理索引/UUID、候选指纹和逐项保护原因，不自动创建索引/切alias/改历史/调用模型或删除。
- 终态至少7天、索引存在且无任何alias，才可能候选；保护当前/配置/上一发布来源/在建目标/未决发布源与目标。SQL短只读快照后在事务外读ES，返回前复核当前授权、route/revision/活动意图和actual alias；变化409、异常/不一致503，不冒充可删。7天与一个上一来源是候选策略，尚非正式保留期批准。
- 实际清理预览19应用HTTP（含1OpenAPI，无额外登录/模型），与原修复53应用HTTP/8本机Embedding分开；在建READY3已实际保护。8天历史/缺失目标/外namespace等夹具下，2/4候选、3上一来源/5额外alias/6当前保护、7不存在且未创建；索引1..6保留、删除0。SQL revision漂移409、alias过滤故障/满池503、撤权403及恢复，48次spy远程读确认不在SQL事务内。
- 最终同一命令908应用单测/168类及45IT/12类通过，零失败/错误/跳过。新增15unit（预览11/初始化保护4），扩展既有1个HTTPIT，无新增JUnit集成类/总数；定向11/18和首轮独立HTTP1不累加。1272声明输入执行前后无漂移，14本轮/适配源码及1并行provisioner源码分别标注，9证据由独立校验器HASHES_MATCH绑定。
- 第一完整尝试904单测2失败、IT未执行：共享新增无条件初始化器强制依赖provisioner。保留首次部署能力，改为initialize-read-alias显式开关/默认关，持久路由或历史存在时不按旧配置初始化；缺少依赖不破坏调度，日志不带上游正文。并行ensureReadAlias helper保留，不归本轮原创；最初枚举导入编译/Mockito重设桩失败也保留。
- 不新增迁移，V1-V19未改、既有业务库未迁移，无真实provider/秘密/推送部署。实际清理受理/删除/未知结果恢复/审计、正式保留策略/UI/商品运营权限/质量/容量/多实例仍待，B05/G3/G4/P0保持部分完成。下一项继续做严格确认和可恢复的删除工作流，任何实际删除按具体对象范围授权。

### 2026-10-28 BE-B05 明确确认的旧代删除与未知结果恢复

- 新增/index-cleanups受理/历史/详情/取消/重新授权，六字段DELETE_INDEX严格确认一个源任务/物理名/UUID/新预览指纹，当前DB ACTIVE平台管理员+维护权限；请求幂等、对象UUID唯一任务、源/namespace锁与审计同事务，JSON/no-store及独立OpenAPI。执行默认关闭，未知/跨namespace/通配对象均不接受。
- V20新增持久意图、60s授权人/owner/token租约、独立心跳、3次登记窗口及累计数；SQL与ES分离。当前资格/UUID/所有alias/实际读代重检，源历史与审计保留，只有精确旧对象可删。登记是许可计数，不等于实际HTTP次数，登记后未发出也不退还。
- 未知响应/超时或删除后的SQL确认故障保持DELETING、30s延期；观测缺失可在旧授权人撤权后确认历史结果，不发新DELETE。新保护/权限/UUID变化或达到上限需REVIEW_REQUIRED；首次登记前取消自然重放一次审计，登记后409，取消任务可用新eligible预览明确重批。
- 内部13IT真实MySQL/ES，12原执行场景+1实际NULL完成结果/终态时间CHECK拒绝。代理真实转发DELETE后丢响应，观测1次实际DELETE HTTP，重领缺失确认不重复删除；请求/尝试/完成审计触发器、撤权/新管理员重批、UUID替换、旧租约、登记后未发送恢复及上限覆盖。显式principal/历史/alias/poll/租约/延期为夹具，服务重建不等于OS崩溃。
- 新增实际删除32应用HTTP，无额外模型，生产自动调度完成v2/v4两任务，11审计/3登记/3删除端口调用（一次因新alias保护）/两索引删除；独立心跳、并发同键、取消栅栏/重新确认、当前搜索3卡与1/3/5/6保留均断言。原修复53HTTP/8本机Embedding与只读预览19分列；预览保留事实在后续明确删除前成立，不扩称全流程终态。
- 最终同一命令931应用单测/173类及58IT/13类全部通过，新增23unit/13内部IT、扩展既有HTTP1类；此前34定向、混合14与补跑2IT不累加。1298声明Java/SQL/build输入执行前后无漂移，32本轮源码与12份证据由独立校验器HASHES_MATCH绑定；继承的其他配置用例包含在总数中，不归本轮新写。
- 首轮14IT中13通过/1夹具数字类型失败，实际重批任务已完成，JDBC Integer/Long改Number.longValue后补跑2IT通过；新IT Container导入和HTTP复合var两次编译0执行保留。V1-V19不变、V20空库/V15/V17升级到20/重复验证，80业务表，既有库未迁移；DDL/物理删除回滚边界和保留策略仍需正式评审。
- 下一项明确：REVIEW_REQUIRED遇到目标缺失/替换UUID时，目前resume要求新eligible同对象，仍需无新DELETE的人工核对终结入口。SDK只有按名删除，预读UUID/alias不是原子CAS；不支持并发手工同名重建/任意迟到请求。UI/商品运营角色、正式资料/质量/容量/多实例及B05/G3/G4/P0保持部分完成，无生产删除、真实provider/凭证、推送或部署。

### 2026-10-28 BE-B05 原UUID缺失或替换的人工核对终结

- 新增GET /index-cleanups/{taskId}/reconciliation-preview与POST /{taskId}/reconcile，严格五字段physicalIndex/indexUuid/observedIndexUuid/observationFingerprint/confirmation=CONFIRM_ORIGINAL_ABSENT；observedIndexUuid即使为空也须显式null。当前DB ACTIVE平台管理员+maintenance:manage、JSON/no-store、闭合OpenAPI。
- REVIEW_REQUIRED或CANCELLED只有原UUID缺失才可确认COMPLETED/ABSENT_CONFIRMED；同名新UUID及其alias保留，关闭的原索引仍算存在。两次ES元数据读取、绑定任务/观察指纹、SQL任务锁与完整快照重检，重新批准可使旧观察409，SQL提交前再次授权阻止读后撤权。
- 完成和PRODUCT_INDEX_CLEANUP_RECONCILED审计同事务；触发器拒写可回滚后重试，并发相同确认只写一次审计。同证明自然重放先验持久审计，不再依赖ES；不同证明或普通worker完成无该证明409，重放仍复核当前角色。原requester/authorizedBy不改，实际确认人记审计actor。
- 不新增删除许可、计数、删除端口或模型调用，执行开关关闭也能核对。新增实际HTTP20（两个人工结论/两审计）及独立关闭worker HTTP4（含登录/一次审计）均通过；v5原对象受保护、v8替换且带alias仍保留，v7缺失。原删除32/预览19/修复53按先后阶段分列，旧保留事实不冒充后来夹具终态。
- 内部原13删除IT+新8观察IT共21通过，覆盖实际UUID替换、closed原索引、审计回滚、并发重放、读后撤权、重新授权竞态、两读之间创建新UUID及取消任务核对；新8项调用删除端口0，模型0/每日预算0，每项源历史3保留。测试会明确直接删除/重建/关闭隔离v2作故障夹具，不是生产核对入口发DELETE或OS进程崩溃。
- 最终同一命令943应用单测/174类、67IT/14类全部通过，新增12unit、8内部核对IT和1关闭执行开关的HTTP IT，另扩展既有修复HTTP20请求；定向21/33unit、20内部IT与2HTTP IT不累加。1303个声明Java/SQL/build输入执行前后无漂移，14本轮源码和13份证据经独立校验器HASHES_MATCH绑定，V1–V20均未改；YAML/seed仅另记归档时hash。
- 观察与SQL提交不是分布式原子操作，不保证此后物理名永远缺失、不撤回旧在途DELETE；结论只限原UUID的历史观察。正式保留策略、UI/商品运营角色授权边界、真实资料/provider与独立质量/容量/多实例仍待；B05/G3/G4/P0保持部分完成，无既有库迁移、真实provider/凭证、推送或部署。
- 下一项补PRD-06实际版本对账：现商品详情esVersion来自MySQL search_version，仅是已确认投影值；应独立读取当前读代ES文档并区分业务版本/外部版本/SQL确认值、缺失与依赖故障，运营只读授权独立核对，不扩大管理员全目录发布/删除权限。保留期限和真实数据验收不自行拍定。

### 2026-10-28 BE-B05 商品实时索引版本对账

- 新增GET /api/v1/admin/catalog/products/{productId}/index-diagnostic，规范正Long、无query/namespace/generation覆盖，JSON/no-store和独立OpenAPI。当前DB ACTIVE商品运营/管理员角色及catalog:manage/index-job:manage双权限；带双grant但角色不符仍403，暖JWT撤权和ES读取后撤权均阻止返回。
- 独立返回businessVersion、confirmedProjectionVersion、当前ES源/外部版本及状态、活动读代/route revision/物理UUID；原商品详情esVersion继续是SQL确认值，不改旧外层契约。只GET productId/version/status，realtime，严格external=source+1；SQL确认2不冒充ES观察4。
- 区分VERSION_MATCH、MISSING_DOCUMENT、ABSENT_NOT_INDEXABLE、INVALID_DOCUMENT、VERSION_CONFLICT、ES_BEHIND、ES_AHEAD、STATE_MISMATCH；OFF_SALE墓碑不误算缺失。lastIncrementalSuccessAt仅为该商品跨代增量成功历史最大时间，不等同当前代发布/最后真实同步时间；失败和任务历史沿用index-jobs。
- 当前SQL/实际单一过滤读alias对齐，GET前后核对index UUID/alias元数据，返回前再次读当前角色/catalog/route。alias/商品/route变化409，依赖故障503与SQL商品不存在404分开；观察非分布式原子，VERSION_MATCH不证明完整内容、向量、刷新可检索或语义质量。
- 新HTTP28通过，实际读持久代3而非配置代1；明确关闭/重开隔离v3验证503及恢复。16次元数据端口调用断言无实际SQL事务；worker关闭/provider空，outbox/维护意图/审计新增0、SQL确认仍2。合成最小元数据和权限/商品/alias屏障为故障夹具，非正式搜索质量数据。
- 最终同一命令979应用单测/178类及14相关IT/7类全部通过；新增36unit/4类、1HTTP IT/28应用HTTP（含3登录、1OpenAPI）。36定向与首轮失败1IT不累加，之前67IT属于前一阶段、当前未全数重跑。1315个Java/SQL/build输入执行前后无漂移，13本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V20未改，YAML/seed仅归档时另记hash。
- 首轮HTTP1失败保留：前27观察符合预期，末尾OpenAPI因测试漏开springdoc开关返回500/NoResourceFoundException；仅补测试配置后随最终命令整链通过。Tomcat上下文关闭异常保留诊断，不宣称停机/生产时序SLA。
- B05继续部分完成：管理员全量/单品及发布/删除/人工核对已验，运营实时只读对账补齐；运营单商品重建授权/执行与UI、正式保留策略/真实资料与独立质量/容量/多实例/G3/G4/P0仍待。下一项先核对运营单商品修复的范围/版本/预算与既有增量重试语义，保持管理员全目录发布和删除边界；无既有库迁移、真实provider/凭证、推送或部署。
