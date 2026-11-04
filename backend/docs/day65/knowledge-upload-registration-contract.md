# B07 知识上传暂存与原子登记（2026-10-29）

继续POST /api/v1/admin/knowledge/sources/{sourceId}/versions，multipart字段file，原sourceId/versionId/versionNo/fileId/jobId/jobNo/status响应保留，成功202/PENDING/no-store。sourceId为1..Long.MAX_VALUE；actor只从当前principal取，Controller和receive方法不再接受actor参数。当前DB ACTIVE未删除用户、ACTIVE客服/商品运营/管理员角色及活动knowledge:manage贯穿各授权点；默认FAQ客服不增权，明确获知识权客服无需商品双权限，B08发布权限独立。

旧实现先用FileObjectLifecycle.activate的REQUIRES_NEW提交ACTIVE，随后才写知识版本/任务；这些写入或外层commit失败时，可能留下提前ACTIVE的元数据，原catch也看不到代理返回后的提交异常。本次仅为知识上传新增文件模块application facade及事务参与仓储，商品媒体生命周期不改，跨模块只通过application层，ArchUnit通过。

流程分为预检、暂存、存储、最终登记：

1. receive保持Propagation.NEVER。当前授权/短来源预检后，在事务外有界复制和SHA-256；保留10MiB、允许扩展/MIME/PDF-DOCX签名。实际空流、路径/控制字符文件名拒绝。临时文件由本调用清理。
2. 暂存短REQUIRES_NEW/READ_COMMITTED/5s事务锁来源，要求ENABLED且未删除、内容未登记，保存本请求生成的UPLOADING元数据并再次授权。Ticket仅服务端内部持有，记录来源版本、随机对象key、file/version/job IDs、hash/大小/MIME/actor/trace。
3. 存储put在实际SQL事务外执行，存储前再查当前权限；没有来源行锁或数据库连接覆盖网络等待。put异常固定503。
4. 最终短REQUIRES_NEW/READ_COMMITTED/5s事务先授权并锁来源，要求启用/原暂存来源版本不变/内容未登记。文件模块MANDATORY锁完全匹配的自有KNOWLEDGE/UPLOADING元数据并排除引用，激活文件；同事务插入UPLOADED版本、PENDING知识任务，再授权并追加KNOWLEDGE_VERSION_RECEIVED审计。任一失败全部回滚，文件回到已暂存UPLOADING，版本/job/成功审计不留下。
5. 来源锁串行分配版本号，支持到Integer.MAX_VALUE，达到上限拒绝新版本；内容hash唯一及原sourceId:hash任务幂等键保留。上传不推进来源version，不自动解析、付费或ACTIVE发布；不同内容依次分配versionNo，并发同内容只有一个最终登记。

来源版本是在本地校验后的暂存点捕获，未新增客户端expectedSourceVersion字段，不能把它解释为请求到达时的全程快照。当前授权与来源检查是受理点复核，不是永久原子撤权。

| 响应 | 口径 |
|---|---|
| 202 / PENDING | 受理原子提交，或同一调用内核实此前commit已完成 |
| 401 / 403 | 未认证/当前管理权限不符；写后撤权回滚 |
| 400 | 路径ID非法/超支持范围 |
| 404 | 来源不存在或已删除 |
| 409 | 来源停用/版本变化/内容已登记/文件状态不符/版本号上限 |
| 422 | 文件类型、大小、签名、名称或实际空流不符 |
| 503 | 存储/SQL/提交或结果核实依赖故障，固定摘要 |

审计action=KNOWLEDGE_VERSION_RECEIVED、targetType=AI_KNOWLEDGE_VERSION、targetId=versionId，当前actor/真实角色/请求trace。after_json含sourceId/versionId/versionNo/fileId/jobId、PENDING、contentSha256、sizeBytes，不含bucket/key、原文件名、正文或凭证。文件ACTIVE、版本、任务和审计是同一次SQL提交，审计拒写不能留下提前激活。

提交与存储结果不确定时，先在独立短读事务核实完全匹配的ACTIVE文件、版本归属/hash、任务类型/请求人，以及成功审计的actor/trace/fileId/jobId。完整回执存在则保留对象，在当前仍获权时返回原202和该版本号，不能重新计算MAX。核实不可用则不做abandon/delete；可能返回503但业务已登记，后续同内容请求仍409，不承诺跨HTTP请求重放原202。当前版本列表/任务查询可供获权操作者查看。

未确认登记且可观察时，只允许锁定完全匹配自有UPLOADING/FAILED且无任何已知引用的文件，提交FAILED后才在事务外删除本请求随机key。引用防护包括知识、商品媒体、头像/品牌、售后/评价、维护结果、订单图片快照。ACTIVE、有引用、非本actor/桶/key/hash/MIME/大小或已删除文件不能被失败补偿处理。失败状态提交异常或结果核实异常时不删除；删除失败保留FAILED元数据/对象，留待下一步明确授权恢复。不存在“任何异常都删对象”的回退。

KnowledgeUploadRegistrationHttpIT用真实JWT/MySQL/Redis/MinIO、实际multipart TXT和私有文件解析，关闭worker/model。40应用HTTP包含5登录、2来源创建及callback中的真实来源状态/元数据API；SDK校验GET/list/stat不计应用HTTP数。存储端口put12、delete尝试8/真实委托完成7，这些是端口调用数，不是SDK底层HTTP计数。

实际覆盖暖缓存撤权、FAQ-only/错误角色、合法客服、四个ID边界、MIME/签名、同内容查重；真实审计触发器拒写回滚；put已完成但确认丢失；put后撤权；实际ACTIVE文件/版本/job写后另一线程已提交撤权；put时来源停用/修改；两并发已暂存并put的相同内容；真实transactionManager.commit完成后两次注入确认丢失。一次完整回执恢复202，一次观察不可用503仍保留全登记；重试409且原字节不变。确认丢失为委托完成后的受控故障，不冒充OS崩溃或任意晚到网络请求。

最终12文件元数据=4ACTIVE+8FAILED，4版本/4任务/4上传审计、versionNo1..4；5物理对象=4登记+1明确失败清理保留。第一份曾因真实来源停用而任务FAILED，文件仍ACTIVE且有引用，补偿不得删除。模型预算/分块0，不能将受理夹具冒充自动索引完成；当前自动调度/FAQ整链另行回归。失败保留对象的明确恢复入口尚未实现。这些是测试容器销毁前的业务终态，容器清理不计为生产补偿成功。

最终不可变快照1134应用单测/188类、48相关IT/11类通过；上传新增20unit/2类与1HTTP IT。25定向、两次失败2IT、专项2和共享目录1134/48不累加。失败分别为在事务代理上设桩触发另一个spy，以及首次使用运营JWT时已撤权导致负缓存；修正夹具后全部场景通过。共享目录首轮实际测试也全过，但期间其他模块输入漂移，最终结论只绑定独立快照/target。

证据evidence/knowledge-upload-registration-*20261029共8份脱敏数据，加主manifest/integrity共10文件。完整1360复制输入前后hash无漂移；独立仓库校验器仅批准Java/迁移/POM，因此快照manifest覆盖1348，额外12配置/测试资源/seed另核对复制前后hash。原工作区主manifest覆盖12自有Java+21迁移+3POM=36，独立快照与原工作区分别HASHES_MATCH。19个其他库存/告警并行Java变更作为快照上下文记录，不归本轮实现；当前自有12与已测快照一致。临时快照路径和完整hash声明在snapshot-inputs证据中。原日志/XML环境、文件正文/对象key/凭证不归档，系统Gate均NOT_EVALUATED。

V1–V21不变，无新迁移，既有业务库未迁移。混合旧上传二进制、OS中断/任意晚到存储请求、多实例/容量/真实资料与provider质量未验；不能把SQL和对象存储变成分布式原子事务。下一项明确失败/中断知识上传的当前授权查看与恢复，保留静默期、所有引用保护、归属/审计和未知删除结果处理。B07/B08、UI、正式质量与G3/G4/P0仍部分完成，无外部提交或部署。
