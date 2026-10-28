# 知识任务过期重领的共享预算（2026-10-26）

## 修复内容

原JdbcKnowledgeIndexJobRepository领取已过期RUNNING任务时不增加retry_count，因此连续worker丢失可以绕过max_retry。现在在现有领取事务、FOR UPDATE SKIP LOCKED保护下，RUNNING过期（含缺失lease_until）重领消耗一次已有预算。PENDING和到期RETRY_WAIT保留次数：后者已在安排重试时消费，不能重复扣除。领取统一清空next_retry_at。

若RUNNING过期且retry_count>=max_retry，不再返回claim。单条joined UPDATE将job与知识版本一起标FAILED，固定本地错误码KNOWLEDGE_LEASE_EXPIRED，消息“Knowledge index worker lease expired and the retry budget is exhausted.”；清空job owner/lease/heartbeat/next_retry_at，写入finished_at，保留阶段和既有溯源。随后FAILED不再被自动领取，现有人工retry预算检查拒绝耗尽任务。

max_retry默认3、60秒租约和既有依赖30/60/120秒退避不变，无迁移/默认配置/接口新增。依赖失败、人工安排重试和过期重领共用现存retry_count，不重置预算。已有历史丢失但未计数的次数无法追溯补算，本修复从下次领取开始执行。ENABLED来源、未删除与版本未发布资格条件保持；ACTIVE版本不能借任务夹具绕过保护。

## MySQL回归

KnowledgeLeaseRecoveryIT使用独立MySQL容器、现有合成seed和自有版本/任务，各测试通过TransactionTemplate调用真实Repository/完成服务。显式传入逻辑now检查边界，不声称等待了真实60秒或杀死过OS进程。

1. 精确到期重领消耗1次，旧owner不能心跳、推进、失败、登记分块或成功；新owner可完成，版本仍INDEXING，不自动publish。
2. 连续三个过期重领计数1/2/3，第四次到期原子终止、不增加次数，后续扫描/人工重试与旧owner不能复活。
3. PENDING及到期RETRY_WAIT保持已分配次数；未到期不能领，最后一次允许执行，领取清掉旧期限。
4. 缺失租约且零预算终止；来源DISABLED时仍不得领取，恢复ENABLED才进行处理。
5. 实际MySQL触发器拒绝知识版本FAILED写入，整个终止写回滚、job/version不半写；移除拒写后可正常终止。
6. 两个独立连接竞争同一过期任务，SKIP LOCKED使第二领取为空，预算只扣一次。
7. 实际完成服务先安排一次依赖重试，再过期重领，再依赖失败，计数共享1→2→3；后续退避为120秒而非重置，最后到期终止。

既有KnowledgeIndexJobRepositoryIT两项领取夹具原来指向seed的ACTIVE版本，被已有生产资格门禁拒绝。改用自有FAILED/INDEXING版本，保留已发布seed，并新增明确ACTIVE排除回归；测试共9项。没有放宽生产where条件。

## 验证结果与计数

- 初始新6项均按预期失败，保存失败摘要和原源码/XML/log hash。
- 生产修复后新6项与KnowledgeIndexJobCompletionIT13项通过；同一命令中旧Repository8项有2项上述夹具失败，所以该命令整体仍BUILD_FAILURE，原样保留，不改写为整体通过。
- 夹具修正后smart-mall-app全量728单测、Repository9集成同一命令BUILD_SUCCESS。728含并行媒体新增测试，本切片未编写新单测，不归功于本轮。
- 增加混合预算第7项后，只跑最终新7项和既有RetryingProductGuideHttpIT1项，BUILD_SUCCESS；生产源码未再改，不重复全量单测。真实HTTP回归27应用请求、10Embedding/2Chat本机合成，商品/知识各一次503及真实30秒退避恢复照常成立。

最终不同集成30项=租约7+Repository9+完成13+HTTP1，分轮组合；完成13来自首个整体失败命令中的通过class，其余两个命令整体成功，不能描述为单次30项整体绿色。6→7用例、旧失败和重复执行不重复累计；新集成方法8个（新类7+ACTIVE负例1）。

证据knowledge-lease-recovery-{http,summary,manifest,integrity}-20261026.json：142单测class名单、各最终JUnit方法/数量/时长/XML hash、各轮日志hash、失败尝试、声明1160 Java/构建/迁移输入及2证据，归档HASHES_MATCH。原快照含并行媒体源码，不声明该功能集成或整个系统验收。hash一致不等于Gate。

本轮只有一份生产Repository改动及两份测试变动。真实OS进程死亡/60秒续租缺失后的重启抢占、同时多实例、SQL与ES迟到写入对账、默认生产时序/容量、正式provider/资料、UI及独立语义质量仍待。Day54/G4/P0继续部分完成；下一项实际worker进程丢失及重启恢复验证。
