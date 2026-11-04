# B06/B07 来源管理授权、审计与私有预览（2026-10-28）

沿用知识来源GET列表/详情、POST创建、PUT /{sourceId}/product、PATCH /{sourceId}、PATCH /{sourceId}/status，以及GET /knowledge/versions和/{versionId}/chunks/preview。JWT入口knowledge:manage不变，成功JSON/no-store。当前DB需ACTIVE未删除用户、ACTIVE CUSTOMER_SERVICE/PRODUCT_OPERATOR/PLATFORM_ADMIN角色，且由ACTIVE角色授予knowledge:manage；优先角色为管理员、运营、客服。FAQ-only默认客服不增权，明确获知识权的客服无需catalog:manage/index-job:manage，错误工作角色只持grant仍拒绝。B08发布继续仅R4/R6。

新增KnowledgeManagementAccess/JdbcKnowledgeManagementAccess及KnowledgeManagementAuthorization供这些管理入口使用。当前actor来自CurrentPrincipalProvider，create不再接受actorUserId形参；客户端不能选择审计操作者或角色。默认role/permission种子不改。

| 响应 | 口径 |
|---|---|
| 201 / 200 | 创建或原来源CAS更新与审计同提交；只读查询/预览成功 |
| 401 / 403 | 未认证；当前用户/工作角色/知识权限不符，或写后/读后撤权 |
| 400 | 非正数/超过Long.MAX_VALUE的ID，更新版本超0..2147483646，原字段/分页校验不符 |
| 404 | 来源/待绑定商品不存在或来源已删除 |
| 409 | 来源代码已占用、版本不符、状态相同或并发CAS失败 |
| 422 | 已收到知识版本后禁止更改来源元数据或商品归属 |
| 503 | SQL授权/业务写入/审计依赖失败，固定摘要 |

写入为READ_COMMITTED/5秒事务：当前授权→原验证及读取→创建或版本CAS→必要的未完成任务/版本终止→读取结果→再次复核同actor和当前角色→追加审计→同提交。保留代码/类型/标题/描述归一化、代码唯一性、商品资格/可空解绑、接收版本后不可变规则和每次版本+1。正常短只读SQL查询在入口查当前权限，依赖故障不回传SQL正文。

| 审计动作 | targetType |
|---|---|
| KNOWLEDGE_SOURCE_CREATED | AI_KNOWLEDGE_SOURCE |
| KNOWLEDGE_SOURCE_PRODUCT_UPDATED | AI_KNOWLEDGE_SOURCE |
| KNOWLEDGE_SOURCE_METADATA_UPDATED | AI_KNOWLEDGE_SOURCE |
| KNOWLEDGE_SOURCE_STATUS_UPDATED | AI_KNOWLEDGE_SOURCE |

targetId为来源ID，记录当前actor/实际活动角色/请求trace和前后快照。创建before_json为空。快照含sourceId/sourceCode/productId/sourceType/status/version，以及titleSha256/descriptionSha256；标题/描述按归一化值的UTF-8 SHA-256登记，空描述为null，不把原文写入审计。管理员现有audit:read可查，客服/运营不新增审计权限。明确获权客服创建来源、管理员兼CUSTOMER仍记录PLATFORM_ADMIN，实际中文摘要与Java UTF-8计算一致。

source DISABLED继续joined写入使PENDING/RUNNING/RETRY_WAIT知识任务和允许生命周期版本同时FAILED，保留累计次数，设置故障/终态时间并清owner/lease/heartbeat/nextRetryAt；补齐原来未清heartbeat_at的字段。启用来源只恢复来源资格，不重置或重启失败任务；原B07明确retry才可排队，同样遵守剩余预算和生命周期。终态与来源状态、审计故障均能回滚。

预览保持Propagation.NEVER，不把私有文件读取/解析/分块放在SQL事务内；先当前授权，再有界ID/分页、读取解析、分块，返回前再次授权。实际内联读取后的另一线程已提交撤权，403并阻止返回内容。只预览，不保存分块或调用ES/Embedding。上传服务的对象存储/事务/补偿尚未改造，不能把预览改造冒充上传完成。

本轮发现既有Controller状态路由从未进入安全authenticated白名单，合法PATCH /knowledge/sources/{id}/status也被默认拒绝。只新增该精确PATCH模式，其他默认拒绝不变；新HTTP验证匿名401、错误角色403、当前获权角色200。旧17项MockMvc补DB持久运营角色/subject，关闭无关worker/provider并AFTER_CLASS关闭上下文；其合成actor审计/授权清理只在测试容器，无生产删除审计接口。

新增KnowledgeManagementAuthorityHttpIT 69HTTP（5登录/2审计查询），覆盖当前权限/暖撤权/用户角色停用、SQL双连接全占503恢复、16读ID边界与写ID/版本上界、缺失404、已收到版本422、四类真实审计拒写503全回滚、写后已提交撤权、并发、来源停用原子终止/显式重试、私有读后撤权和审计摘要。最终正常来源版本5、夹具来源2，2来源/8来源审计/1重试审计；夹具job RETRY_WAIT且次数2、version FAILED，模型预算0/无分块/Outbox/维护意图，调度关闭且claimBatch未调用。内联RUNNING/INDEXING行为是明确合成夹具，不冒充上传或自动完成。

最终同一命令1070应用单测/182类及47相关IT/10类通过。新增36unit/2类、1HTTP IT，原17MockMvc保留；相关直接来源2/接收登记1、completion15、lease7、Flyway1、真实FAQ扩展1、自动调度1、知识重试1。44定向和两轮18专项不累加。首轮新HTTP因真实缺失安全路由失败，修复后18及最终47全过；失败日志hash保留。

evidence/knowledge-management-authority-*20261028有6份脱敏证据，加manifest/integrity共8文件；1331声明Java/SQL/build输入执行前后无漂移，19本轮源码一次HASHES_MATCH。配置/seed仅归档时hash，V1–V21未改，无新迁移。原日志/XML环境和凭证不归档，系统Gate均NOT_EVALUATED。旧真实FAQ27HTTP的来源版本3/审计3先于权限扩展31HTTP终态7，不能混为同一终态；与本来源夹具为独立数据库。

当前授权是受理时点复核，不能把后续撤权与SQL提交永久原子绑定。单实例/合成目录与内联任务，不证明正式资料/provider/容量/质量/多实例或UI。B06/B07上传当前权限/审计和SQL/对象存储提交补偿、其他版本错误DTO脱敏、B08明确确认/原因与G3/G4/P0仍待。无既有库迁移、真实秘密/provider、外部提交或部署。
