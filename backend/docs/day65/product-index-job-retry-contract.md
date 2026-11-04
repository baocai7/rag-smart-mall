# B05 旧商品索引任务授权与重试审计（2026-10-28）

沿用GET /api/v1/admin/catalog/index-jobs、GET /{jobId}、POST /{jobId}/retry。JWT入口仍需index-job:manage，服务层逐次查当前数据库ACTIVE用户、ACTIVE PRODUCT_OPERATOR/PLATFORM_ADMIN角色，以及来自ACTIVE角色的catalog:manage/index-job:manage双权限。签名/缓存grant不能代替当前授权。成功响应JSON/no-store，原字段、筛选归一化/分页及请求形式保留。

| 状态 | 口径 |
|---|---|
| 202 / RETRY_WAIT | 仅原任务重试排队，返回jobId/nextRetryAt |
| 401 / 403 | 未认证或当前数据库用户/工作角色/双权限不符 |
| 404 | 详情或retry任务不存在/不属于商品任务类型 |
| 409 | 非FAILED/关联非DEAD/预算耗尽/无或错配关联/CAS竞态 |
| 503 | SQL授权/队列/审计依赖失败，固定消息，不泄漏异常正文 |

只返回PRODUCT_UPSERT/PRODUCT_DELETE；不通过此入口读写知识或旧FULL_REBUILD类型。继续原ID正数与可支持signed-long范围校验，不把旧筛选接口替换成新修复的闭合JSON。retry只使用持久路径任务，客户端不能控制新的actor、商品目标、计数、时间或预算；真正新修复/新代继续使用7.30明确确认入口。

retry使用5s、READ_COMMITTED事务：授权→读取原失败状态与剩余预算→锁定核对job/outbox类型/商品/目标版本/次数→两者RETRY_WAIT且次数+1，清故障/租约并写下次时间→再次授权→审计→同提交。其他连接在队列更新后已提交的撤权能被第二次SELECT看见，403并回滚本事务；审计拒写503也不能留下已排队却无审计的状态。

审计action=PRODUCT_INDEX_JOB_RETRY_REQUESTED、targetType=PRODUCT_INDEX_JOB、targetId为原jobId、result=SUCCESS，记录actor_user_id/实际活动角色/请求trace。after_json只含status=RETRY_WAIT、新retryCount、nextRetryAt，不写凭证或上游正文；UTC毫秒排队时间与响应/job.next_retry_at/event.next_attempt_at一致。管理员原audit:read查询可按action/target过滤，运营不新增审计权限。

只接受FAILED、正确关联DEAD且retryCount<maxRetry，保留原累计上限与30/60/120秒退避，不恢复耗尽预算、不额外创建任务/代/调用模型。并发为202+409，一个受理/一个审计；已排队重复仍409，不新增幂等202。retryCount和审计是协议计数，不等于实际模型HTTP次数。

当前权限是受理时点检查，不与SQL提交构成永久原子撤权。已受理/到期事实重试继续由自动worker和每日模型预算约束，不因之后撤权自动取消；正常事件、旧失败重试与新单品修复的预算/幂等语义分开。

最终同一命令1012应用单测/179类及18相关IT/8类全部通过；新增6unit/1实际HTTP IT（30请求含3登录、2审计查询），旧MockMvc3例补持久身份与生命周期。13定向、8专项及首轮1012/18不累加，前一阶段69IT未全数重跑。1322声明Java/SQL/build输入执行前后无漂移，7本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V21未改，YAML/seed仅归档时hash。

实际30HTTP含3登录、2审计查询，覆盖暖缓存撤权、错误角色、双连接池全占503/恢复、非商品/缺失404、无/错配Outbox409、耗尽3保持、审计回滚后再受理、并发202/409、更新后单独线程已提交撤权/回滚/恢复、管理员PRODUCT_DELETE重试。最终4队列对/4审计，次数2/2/2/1，预算0/ES写端口0；worker关闭的本场景不冒充自动完成。

相关当前Outbox6、耗尽1、repository4/MockMvc3、诊断1、修复链1、Flyway1及新HTTP1共18IT。旧修复53/预览19/删除32/核对20/运营修复38按先后阶段解释，旧active6不冒充后续active12。未重跑旧全部69IT，不宣称系统Gate或生产SLA。

首轮1012/18断言过，但旧MockMvc缓存上下文/审计worker在容器关闭后残留；在已有持久JWT身份夹具上，关闭无关worker/provider、加AFTER_CLASS清理并断言无AuditExportWorkerService bean后完整重跑，已知旧调度栈最终0，旧日志/初次输入hash保留。Tomcat关闭诊断不作为生产停机验收。

无新迁移，V1–V21不变，无既有业务库/正式provider/秘密/外部提交/部署。product-index-job-retry-*20261028绑定9份脱敏JSON与1322输入；原始XML环境/日志正文、JWT、密码、签名URL不归档。系统Gate均NOT_EVALUATED，B05 UI/质量容量等及B07仍待。
