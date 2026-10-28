# B05 旧商品索引代清理预览（2026-10-27，HTTP及相关回归已验证）

后续明确删除任务链已验证，见product-index-deletion-contract.md；本文“无删除实现/执行”和908/45为原预览阶段记录，保留其历史证据范围。

本阶段实现清理候选复核资源，尚未实现删除受理/执行/恢复。仅列举当前namespace内有重建任务记录的目标代，不用通配扫描或自动删除未知/遗留索引；无任务记录的配置初始代不在分页候选内。页默认10、最大20，以规范正jobId降序keyset分页。API不创建索引、切别名、修改历史或调用模型。

GET /api/v1/admin/catalog/index-cleanup-candidates 只允许cursor/limit各一个query；额外namespace/条件、重复参数、非规范ID或越界均400。响应JSON/no-store，须JWT maintenance:manage和当前DB ACTIVE平台管理员，外部维护grant不能替代角色。返回当前SQL代、观测读代、路由revision、上一发布来源代、retentionDays=7、观测UTC时间和候选。每项包含jobId、generation、jobStatus、finishedAt、physicalIndex、indexPresent、indexUuid、eligible、protections、candidateFingerprint。具体物理索引/UUID仅当前管理员可见，便于后续按确切对象复核；不接受客户端namespace/index/provider输入。

候选策略：任务为PUBLISHED/FAILED/CANCELLED，完成时间至少7天，索引存在、无任何别名，且不是当前代/静态配置代/上一发布来源代/在建目标/未决发布源或目标。无完成时间、非终态、未满7天、任何别名均给出保护原因；索引缺失单列indexPresent=false且不符合删除候选，不冒充依赖成功删除。7天与保留一个上一发布来源是本轮候选策略，尚未构成正式保留期限批准或实际删除授权。

先在短REPEATABLE_READ只读事务取当前授权、route/活动任务/历史页，再于SQL事务外读ES元数据（UUID和所有alias）。实际读alias须单一、属于本namespace、ON_SALE过滤、nonwrite且无routing；普通状态须匹配SQL当前代。PUBLISHING源SQL/目标alias的已切未激活窗口允许观察但同时保护两代。返回前再读alias和SQL路由/活动意图/当前授权；状态变化409，依赖或不一致503，撤权403。分页上限与SQL事务5s限界不构成严格全请求SLA，仍受ES传输超时约束。

candidateFingerprint绑定候选任务/代/完成时间/物理UUID、路由revision和活动意图/保留策略。它是观测摘要，不能授权删除，也不能保证SQL与ES的分散读取原子；后续正式删除必须重新校验权限、资格、UUID和别名。并发手工ES操作/同名重建ABA、任意晚到旧writer和多实例删除仲裁未验。

定向11项新增预览单测通过；第一次Mockito重设桩触发旧answer的测试错误已用doThrow/doReturn修正。真实HTTP首轮在原修复链后增加18次预览相关请求通过，8次Embedding全部属于先前商品/重建/修复，预览额外0；6个已知目标，2/4为候选，3上一来源保护、5额外alias保护、6当前代保护、7不存在，索引1..6保留。8天历史/缺失目标/外namespace/路由revision漂移/alias过滤故障与授权/满池均显式夹具。最终回归增加在建READY目标保护和不创建缺失索引的断言并通过；新增早期在建检查使清理相关HTTP为19，原修复53请求按case独立保存。

完整回归首轮904单测2失败、0IT执行：共享工作区并行增加的ProductOutboxWorkerConfiguration初始化器强制要求provisioner，使独立调度上下文启动失败。保留首次部署初始化能力，现需独立initialize-read-alias=true且没有持久路由或历史记录；默认关闭，不能按静态旧代恢复已有系统，诊断不输出上游正文。与本轮预览合计18项定向通过（新增初始化4项），最终同一命令908应用单测/168类及45IT/12类通过，零失败/错误/跳过。新增15unit（预览11/初始化保护4），扩展既有1个HTTPIT，无新增JUnit集成类/总数；定向11/18和首轮独立HTTP1不累加。1272声明输入执行前后无漂移，14本轮/适配源码及1并行provisioner源码分别标注，9证据由独立校验器HASHES_MATCH绑定。并行ProductSearchIndexProvisioner.ensureReadAlias helper保留，未归为本轮原创。

不新增数据库迁移，V1-V19保持；既有业务库未迁移、未使用真实provider/秘密、未提交推送或部署。正式删除工作流、保留策略评审、UI/商品运营角色、质量/容量/多实例和B05/G3/G4/P0仍未完成。

证据product-index-cleanup-*20261027：清理HTTP/原修复/全量/发布/执行/导购/创建/调度各自范围及汇总，9份证据/1272声明输入HASHES_MATCH；原始XML环境/日志正文、JWT/密码/签名URL不归档。YAML/seed仅归档时另记hash，不扩称执行前绑定；完整性不是系统Gate。
