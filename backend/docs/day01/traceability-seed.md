# 首批需求追踪种子

> 格式：需求 -> 页面 -> API -> 数据 -> 规则 -> 测试 -> Gate

| Trace ID | 需求/目标 | 页面 | API 基线 | 表/索引 | 权限/状态规则 | 测试种子 | Gate |
|---|---|---|---|---|---|---|---|
| TR-AUTH-001 | 注册、登录、刷新、登出 | C14/C15、B00 | `/api/v1/auth/**` | `sys_user`、会话/RBAC 表 | BCrypt、refresh 轮换、限流、默认拒绝 | TC-AUTH-LOGIN/REFRESH/DENY | G2 前置 |
| TR-CATALOG-001 | 公开商品浏览与详情 | C01-C04、B02-B04 | `/api/v1/categories`、`/brands`、`/products` | 分类、品牌、商品、SKU、媒体 | C 端只读 `ON_SALE`；后台按角色 | TC-CATALOG-PUBLIC/PUBLISH | G2 |
| TR-TRADE-001 | 加购到模拟支付 | C05-C09 | `/api/v1/cart`、`checkout-previews`、`orders`、`payments` | 购物车、订单、订单项、支付、库存 | owner 条件、服务端重算、固定锁序、幂等 hash | TC-ORDER-IDEMPOTENCY/STOCK/PAY | G2 |
| TR-SEARCH-001 | 商品检索 | C02-C04、B05/B26 | `/api/v1/search`、后台索引任务 | MySQL 商品事实、ES `product_v*`、Outbox | ES 故障返回 503，不静默全表扫 | TC-SEARCH-RRF/OUTBOX/DEGRADE | G3 |
| TR-KNOWLEDGE-001 | 文件上传、解析、版本发布 | B06-B08 | `/api/v1/admin/knowledge/**` | 文件、知识源、版本、分块、任务 | 私有桶；只有验证通过版本可 ACTIVE | TC-KB-UPLOAD/RETRY/PUBLISH | G3 |
| TR-RAG-001 | RAG/SSE/引用/拒答 | C11-C12、B14-B19 | `/api/v1/assistant/chat/stream` | 会话、消息、citation、trace、retrieval、ES knowledge index | POST SSE；单终态；引用来自本次候选；无证据拒答 | TC-RAG-SSE/CITATION/REFUSAL | G4 |
| TR-ADMIN-001 | 用户角色与最后管理员保护 | B20 | `/api/v1/admin/users/**`、`roles/**` | 用户、角色、授权、审计 | `@PreAuthorize`；锁角色行；至少保留一个管理员 | TC-ADMIN-RBAC/LAST-ADMIN | G5 |
| TR-OPS-001 | 健康、任务、审计 | B24-B25 | `/api/v1/admin/platform/health`、`/api/v1/admin/platform/audit-logs` | 任务、告警、审计 + Actuator | 敏感值不回显；审计追加写；导出先申请并留痕 | TC-OPS-HEALTH/RETRY/REDACTION | G5 |
| TR-SEARCH-REBUILD-001 | B05完整索引重建 | B05 | /admin/catalog/index-rebuilds六资源HTTP，真实JWT/自动构建及明确PUBLISH/恢复/确认 | V17/V18、product_v*、商品编辑原子Outbox | 当前DB平台权限、闭合确认/预算/幂等审计、building先写/unknown恢复、旧索引保留 | 880应用单测/44IT同命令；新16unit/1HTTPIT见product-rebuild-http证据 | 全量HTTP/自动链已验；单品修复/UI/质量容量/G3/G4/P0待验 |


这些编号是实现前的追踪种子，不替代 `prd-handoff-智能购物商城-v1/traceability-matrix.md`。后续 DTO、OpenAPI 和测试类落地时，应将实际标识回填，禁止只保留抽象占位。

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
