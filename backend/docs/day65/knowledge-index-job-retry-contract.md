# B07 知识索引任务授权与重试事务审计（2026-10-28）

沿用GET /api/v1/admin/knowledge/jobs、GET /{jobId}、POST /{jobId}/retry，路由、筛选归一化/分页及响应字段保留，成功JSON/no-store。JWT入口knowledge:manage之外，每次服务调用读取当前数据库：ACTIVE且未删除用户、至少一个ACTIVE CUSTOMER_SERVICE/PRODUCT_OPERATOR/PLATFORM_ADMIN角色、来自ACTIVE角色的knowledge:manage。FAQ权限不等于知识管理权限；默认客服授权不改，明确额外授予knowledge:manage后可以管理任务，无需catalog:manage或index-job:manage。错误工作角色仅有grant仍不能通过。

| 状态 | 口径 |
|---|---|
| 202 / RETRY_WAIT | 原任务已排队，返回jobId/nextRetryAt；不代表解析、索引或发布完成 |
| 401 / 403 | 未认证；当前用户、工作角色或知识权限不符 |
| 404 | 任务不存在/非KNOWLEDGE_INDEX/所属来源已删除 |
| 409 | 非FAILED、耗尽、非允许生命周期、DONE或CAS竞争 |
| 503 | 当前授权、排队或审计SQL依赖故障，固定摘要 |
| 400 | 非正数或超过Long.MAX_VALUE的ID；原有非法筛选/分页 |

retry为5秒READ_COMMITTED事务：当前授权→查询原状态并保留剩余预算→单次joined UPDATE同时复核来源启用且未删除、版本为UPLOADED/PARSING/INDEXING/FAILED、任务FAILED/非DONE/当前次数匹配且未耗尽→原任务RETRY_WAIT/次数+1/UTC毫秒next_retry_at，清旧error_code/error_message/finished_at/lease_owner/lease_until/heartbeat_at→再次当前授权→成功审计→同提交。来源/版本状态保持，领取后由既有worker按生命周期进入解析或索引，不自动ACTIVE。阶段/进度和原预算不重置。

另一连接在排队写入后已提交的撤权可被第二次SELECT看见，403并回滚本事务；审计拒写503同样回滚。两并发请求为202+409，只有一个次数增量/一审计；已排队重复请求仍409，不新建任务或恢复额度。继续原累计maxRetry及30秒起指数退避、最多15分钟，每次重试次数不等于模型HTTP次数。

审计action=KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED、targetType=KNOWLEDGE_INDEX_JOB、targetId为原jobId。记录当前actor及实际活动角色（管理员优先、其次运营、客服）、请求trace、RETRY_WAIT、新retryCount、nextRetryAt。响应/数据库/审计的时间一致到UTC毫秒。管理员audit:read可查五条，本切片不扩大客服/运营审计权限。

公开DTO不回传数据库error_message原文。15个本地允许码保留码并使用固定本地消息；未知码统一KNOWLEDGE_INDEX_FAILED，原码为空时错误消息也为空。持久化错误不被此展示逻辑擦除。SOURCE_DISABLED或其他未列码也使用通用失败，不把上游响应、SQL、存储路径带入摘要。其他来源/版本DTO独立待审，不把本变更扩大为所有知识接口脱敏已完成。

新HTTP隔离夹具50请求（5登录、2审计查询），覆盖暖权限撤销、错误角色/默认FAQ-only、额外获权客服、用户/角色停用、SQL满池503恢复、12次ID边界请求、范围404、生命周期/耗尽409、真实审计拒写回滚、并发、写后已提交撤权回滚与恢复。最终5排队/5审计，每个次数2；耗尽任务仍3。10版本9 FAILED/1 ACTIVE保持，分块/Outbox/重建/清理新增0，Embedding/Chat预算0，调度器关闭且claimBatch未调用。合成inline失败任务不冒充真实上传或自动完成。

最终同一命令1026应用单测/180类、37相关IT/9类通过。构成为新HTTP1、repository11、lease recovery7、completion13、真实知识发布1、自动调度1、耗尽1、商品重试1、Flyway1。新增14unit及3IT用例；20定向与12专项不累加。首轮12专项仅末尾测试错误期望常驻服务不存在，修成调度关闭/领取0后12及37均过，保留失败日志hash。

evidence/knowledge-index-job-retry-*20261028归档6份脱敏JSON，加manifest/integrity共8文件；1324 Java/SQL/build输入、9本轮源码一次HASHES_MATCH。配置/seed仅归档时hash，V1–V21未改。记录用例名/状态/事实及原日志/XML hash，不归档原日志/XML环境正文或凭证。HASHES_MATCH只证明该次完整性，系统Gate均NOT_EVALUATED。

当前授权是受理时点复核，不能永久原子绑定撤权与SQL提交，也不取消后续已受理工作。真实worker、发布、租约和耗尽行为分别由当前回归覆盖，正式资料/provider/质量容量/多实例/UI/G3/G4/P0仍待。下一项继续版本发布/回滚/停用的当前授权和实际审计角色。无既有业务库迁移、真实秘密/provider、外部提交或部署。
