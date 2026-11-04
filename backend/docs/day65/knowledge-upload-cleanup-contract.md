# B07 自有失败与停滞知识上传的明确清理契约

2026-10-29。本项接续 knowledge-upload-registration-contract.md 的上传暂存与原子登记。旧上传夹具的 12 份文件、5 个对象是清理前阶段事实；新增清理阶段另记 knowledge-upload-cleanup-http.json，不能将两个阶段的终态混为一谈。B07/G3/G4/P0 仍部分完成。

## 入口与当前授权

基础路径 `/api/v1/admin/knowledge/uploads`，成功 JSON 为 no-store。

| 方法与路径 | 行为 |
|---|---|
| GET /uploads | 当前本人、配置知识桶、KNOWLEDGE、未删除 FAILED/UPLOADING；cursor 为上页 nextCursor，按 id 倒序，limit 默认10/最大20 |
| GET /uploads/{fileId} | 本人知识文件详情，包括受保护 ACTIVE 或已清理 DELETED 的状态 |
| POST /uploads/{fileId}/cleanup | 明确确认同一文件及静态元数据指纹，领取/恢复唯一持久清理意图，当前调用内执行检查与清理 |

POST 仅接受两个字符串：`{"fingerprint":"64位小写十六进制","confirmation":"DELETE_UNREGISTERED_UPLOAD"}`。拒绝多余/重复字段、尾随 JSON、非字符串、未知/重复查询参数。路径与 cursor/limit 为规范正 signed Long，不接受前导零、负数或 unsigned 溢出。客户端不能指定 actor、bucket、key、租约、删除次数或结果。

每次使用当前 DB ACTIVE 未删除用户、ACTIVE 客服/商品运营/管理员角色及 knowledge:manage；默认 FAQ-only、错误工作角色带 grant 均403。额外明确获权客服可用，不要求商品双权限。资源始终本人所有，管理员也不能越过 owner；非本人/其他业务/其他桶统一404。来源管理权限或来源创建人不代替上传文件 owner。B08 发布角色范围不扩大。

View 为闭合字段：fileId、filename、contentType、sizeBytes、uploadState、createdAt、cleanupState、deleteAttemptCount、outcome、errorCode、eligible、protections、fingerprint、eligibleAfter、retryAfter；无对象地址/租约 token。Page 仅 items/nextCursor。OpenAPI 请求和返回模型均关闭 additionalProperties。

## 资格、意图和预算

指纹为长度前缀 SHA-256，绑定 id、owner、服务端 bucket/key、名称、MIME、大小、内容 hash、createdAt；不含可变 status/deletedAt，允许清理后的同指纹自然重放。它是确认绑定，不是访问凭证。文件需为服务端知识随机 key 格式、合法静态元数据、创建至少10分钟。ACTIVE、已删除、任何已知引用均受保护；检查知识、商品媒体、用户头像、品牌、售后、评价、维护结果以及订单图片快照引用。

短 READ_COMMITTED/REQUIRES_NEW 事务锁文件再锁意图。停滞 UPLOADING 先改 FAILED，再创建同 file 唯一意图和 REQUESTED 审计，同事务领取 UUID token/60秒租约、CLAIMED 审计；审计失败全部回滚。原上传后来恢复时不能将 FAILED/DELETED 文件激活。进行中且租约未过409；过期后明确 POST 可换 token 领取，旧 token 后续数据库操作被拒绝。没有后台定时删除任务，也不会因页面 GET 触发清理。

HEAD 和 DELETE 委托均在实际 SQL 事务外；每次之前在短事务复查当前授权、owner、完整指纹、FAILED、无引用、任务 token 与租约。初始 HEAD 确认不存在时无需删除许可，直接完成 ABSENT_CONFIRMED。HEAD 失败/桶缺失不等于对象不存在；MinIO 只将 NoSuchKey 解释为缺失。

对象存在时先持久登记一次删除许可、增加 deleteAttemptCount 和 DELETE_ATTEMPT_REGISTERED 审计，再复核并执行 DELETE。单意图最多3次许可；即使进程在许可提交后、实际请求之前停止，也保守占用预算。次数是应用端口许可/调用边界，不承诺 SDK 底层网络重试次数。三次后 REVIEW_REQUIRED，后续明确 POST 仍可 HEAD 确认缺失并完成；对象仍在则409且没有第四次 DELETE。eligible 只表示元数据/年龄/引用资格，不能解释为新的删除许可，须同时查看意图状态/预算。

DELETE 后必须再 HEAD 确认不存在，才能同事务将文件置 DELETED/deletedAt、意图 COMPLETED、结果/finishedAt 与 COMPLETED 审计提交。实际 DELETE 已完成但确认丢失时，检查缺失可用 ABSENT_CONFIRMED 完成，不再发第二次 DELETE。完成提交确认丢失时，独立短读检查当前权限、同一文件/指纹、DELETED、无引用与成功完成审计；完整回执可恢复200。自然重放已完成意图无需 HEAD/DELETE。

审计拒写导致完成事务回滚时，已物理删除的对象不能回滚恢复：文件保留 FAILED、意图回到 PENDING/达到预算则 REVIEW_REQUIRED，后续确认缺失补完成。依赖故障或撤权时内部释放只针对完全匹配 token，不授予新的删除权，故障摘要仅 DEPENDENCY_UNAVAILABLE/ACCESS_DENIED/STATE_CONFLICT；释放失败保留租约供过期恢复。DEFERRED 系统释放审计角色为 NULL，不伪造当前管理授权。其他成功动作记录当前 DB 实际角色和请求 trace；after 仅 fileId/status/deleteAttemptCount/outcome/errorCode，无文件名、正文、指纹、bucket/key 或凭证。

## 响应与边界

401 未认证，403 当前权限/工作角色不符，400 非法契约，404 非本人/不可见，409 指纹变化、静默期、受保护文件、引用、忙租约或预算耗尽，503 SQL/存储/观察依赖故障。200 表示本次已确认缺失并提交完成，或可核实此前的完整完成回执；不表示删除过多少物理字节。

数据库与对象存储没有分布式原子提交。授权和引用检查是受理点复核，最后检查与外部请求/提交仍有窗口。静默期不能证明不存在任意迟到 PUT；外部手工改 key、对象 ABA、混合旧二进制、多实例/OS死亡、长期容量与实际等待时长未验。当前清理针对停滞元数据与受控存储结果，不能声称彻底消除外部迟到对象。

## 迁移与发布

V22 纯追加 ops_knowledge_upload_cleanup 表，file 唯一键、owner/file RESTRICT 外键、状态/租约/完成结果/最多3次 CHECK；sys_file_object 增加 owner/biz/bucket/status/id 索引，ALGORITHM=INPLACE/LOCK=NONE。V1–V21不变，没有数据回填、对象删除或既有业务库迁移。应用回退需关闭入口、停止在途调用并保留表/审计历史；不能把已删除对象随数据库回退恢复。生产规模 DDL 的元数据锁、索引构建容量及部署顺序仍需发布评估。

实际 MySQL V21→V22 升级保留 UPLOADING/FAILED/ACTIVE 三份旧元数据和一份已引用版本；重复迁移0；81业务表；次数4、缺完成结果、缺运行租约和同文件重复意图均被数据库拒绝。索引以强制索引 EXPLAIN 确认可用，不等于生产查询优化器/容量验证。

## 专项验证口径

44新增单元测试/3类；真实 JWT/MySQL/Redis/私有 MinIO 的清理场景接在上传40HTTP之后独立记录。逻辑 Clock 前移721秒覆盖10分钟静默期/60秒租约，不冒充真实等待。实际 multipart PUT 已委托完成后暂停 ACK，过期接管只删除一次，旧清理调用用新完成回执恢复；原上传恢复后409且无新增版本/任务。它不是 OS kill 测试。

覆盖本人分页/详情、管理员 owner 越权、FAQ-only/错误角色/当前撤权、严格 JSON/OpenAPI、近期保护、请求审计回滚、并发忙/过期 token、缺失0 DELETE、自然重放0存储调用、预算3/无第4次、删除 ACK 丢失、HEAD后撤权/新增引用、完成审计回滚/补确认、实际完成 commit 后确认丢失、获权客服清理本人失败上传。为恢复不同失败夹具，SDK直接补5个合成对象、直接移除1个预算夹具对象，单独记录，不并入生产 DELETE 委托计数。

清理终态10意图/10完成审计/10 DELETED，4已登记文件/4对象与原 hash 持续保留，版本/任务/上传审计各4不变。HEAD31、DELETE端口10，其中3为故意不执行的成功 ACK，实际委托删除7；自然重放额外存储0。模型预算0/worker关闭仅证明清理，不等于索引、正式知识质量或整体验收。

最终固定副本1214应用单测/194类、62不同相关IT/15类通过。第一命令1214/34通过（02:36，13:46:57结束），但部分筛选名不存在，未将其当成完整范围；第二命令只补实际缺失5类/28IT（01:15，13:48:55结束），无重复IT类。前两次44定向和首次2IT不累加。64清理HTTP观察=63业务API+1OpenAPI，上传40HTTP仍为前阶段独立事实。

1395复制输入在两命令前后无漂移，独立仓库校验器覆盖1378 Java/迁移/POM及8证据，额外17资源/config/seed（含MCP配置与未执行pending SQL）单独核对复制前后hash；pending脚本未被执行。原工作区主manifest覆盖19自有Java+22迁移+3POM=44及10证据，两边HASHES_MATCH。19 Java中14新增/5修改；21个其他库存/告警/履约Java差异仅为快照上下文，不归本轮实现。证据 knowledge-upload-cleanup-*20261029 共10份数据+主manifest/integrity共12文件。原日志/XML环境、密钥/token、对象key/正文不入归档。完整snapshot-inputs说明两个根的校验边界；所有系统Gate为NOT_EVALUATED。
