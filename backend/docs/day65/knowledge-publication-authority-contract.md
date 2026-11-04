# B08 知识版本发布当前授权（2026-10-28）

沿用POST /api/v1/admin/knowledge/versions/{versionId}/publish、rollback、disable，JSON请求仍为expectedSourceVersion，JWT入口knowledge:manage。按功能分配B08 R4/R6，仅当前数据库ACTIVE且未删除用户、ACTIVE PRODUCT_OPERATOR/PLATFORM_ADMIN角色、来自ACTIVE角色的knowledge:manage可执行。默认FAQ客服及单独获知识管理权限的客服都不能通过B08，B06/B07的R3管理范围独立，不能复制为发布范围。没有新增或修改默认grant。

| 响应 | 口径 |
|---|---|
| 200 | 原来源版本CAS及状态切换/审计同提交，JSON/no-store |
| 401 / 403 | 未认证；当前用户/工作角色/权限不符 |
| 404 | 已获权但版本不存在或来源已删除 |
| 409 | 来源版本、状态或已验证快照变化，验证不符；并发第二次操作 |
| 400 | 非法ID或来源版本超出0..2147483646可更新范围 |
| 503 | SQL权限/状态/审计依赖故障或原ES验证依赖故障，固定摘要 |

服务保持Propagation.NEVER：参数/身份校验后先查当前SQL权限，再取完整候选并执行既有真实ES来源/版本/分块hash/页码/向量及数量验证，整个网络验证没有实际SQL事务。INDEXING才可publish，DISABLED才可rollback；已完成索引和数量/连续分块要求不改。disable不依赖ES。

最终仓储activate/disable使用READ_COMMITTED、5秒事务：先查当前发布权限，按既有顺序锁来源、复核expectedSourceVersion及完整verified快照，切换旧ACTIVE/新版本或停用，来源版本+1；实际写入后、审计前再次查当前权限，随后同事务写审计。另一个连接在验证后已提交撤权，或版本/来源写入后已提交撤权，都阻止提交；后一种403回滚版本状态/published_by/发布时间/停用时间/来源版本和审计。审计SQL拒写503同样回滚。

仓储方法移除actorRole形参，调用方不能指定审计角色。审计继续AI_KNOWLEDGE_VERSION目标和KNOWLEDGE_VERSION_PUBLISHED/KNOWLEDGE_VERSION_ROLLBACK/KNOWLEDGE_VERSION_DISABLED动作，实际活动角色由当前SQL得出，PLATFORM_ADMIN优先于PRODUCT_OPERATOR，保留真实actor、请求trace、前后状态/来源版本和替代旧版本。管理员兼CUSTOMER角色不会被缓存排序写成CUSTOMER。新增操作没有赋予客服/运营audit:read。

两个并发停用为200+409，来源只加一次/审计一次；旧expectedSourceVersion409，不把重复操作变成隐式成功。sourceVersion必须能在支持的signed-int范围内+1；最大值2147483647拒绝400。正常验证、单ACTIVE锁、历史引用、明确发布与回滚语义保持，没有自动ACTIVE或新模型/索引写入。

KnowledgePublicationJourneyHttpIT保留先前27HTTP快照（sourceVersion3/audit3/ACTIVE/2 citations），随后KnowledgePublicationAuthorityHttpScenario新增31HTTP，包括3登录、2审计查询。新阶段4成功动作/4审计、4次生产ES验证读取，最终sourceVersion7/audit7/ACTIVE；一物理文档/一分块/两历史引用保留，Embedding/Chat新增0。两阶段证据按时间解释，旧3不冒充组合终态7。

31观察覆盖FAQ-only/明确获权客服/错误角色、暖JWT撤权、用户/角色停用、缺失404、来源版本上界400、真实审计触发器拒写回滚/恢复、真实验证后另一线程已提交撤权、真实版本写入后已提交撤权/全回滚、管理员实际角色、并发停用和审计查询。故障夹具恢复原权限/用户/角色并移除触发器。真实验证委托器断言无SQL事务，写后撤权屏障断言事务内已见ACTIVE和来源+1，证明不是只在写前拒绝。

最终同一命令1034应用单测/180类、26相关IT/6类通过：completion15、lease7、真实FAQ扩展HTTP1、知识重试HTTP1、自动调度HTTP1、Flyway1。新增8unit及2直接仓储IT；15定向/16专项不累加，之前37/69IT非本轮全量复跑。旧仓储测试由未获权演示用户改为明确合成运营，原审计拒写夹具改用超长合成trace，不再伪造角色。

evidence/knowledge-publication-authority-*20261028包含5份脱敏证据，加manifest/integrity共7文件；1325声明Java/SQL/build输入执行前后无漂移，8本轮源码一次HASHES_MATCH。配置/seed仅归档时hash；V1–V21未改，无新迁移。记录用例名/状态/事实及日志/XML hash，原XML环境、日志正文和凭证不归档。系统Gate均NOT_EVALUATED。

当前授权检查不能把撤权与SQL提交永久原子绑定，ES读取与SQL提交也不是分布式事务，不能保证验证后没有外部索引变更。本场景一实例/合成模型/一个已索引FAQ，不替代正式质量容量/多实例/UI验收。高风险确认/原因交互尚未实现，B08及G3/G4/P0保持部分完成。下一项继续B06来源CRUD/版本查询的当前权限、审计和ID边界；上传/网络存储补偿单独复核。无既有业务库迁移、真实秘密/provider、外部提交或部署。
