# B05明确发布及恢复契约（2026-10-27，内部发布链已验证）

> 后续进度（2026-10-27 14:27）：本文件保留该阶段验证边界；管理员HTTP/JWT与自动执行发布现已接通，880应用单测/44IT同命令通过，详见product-rebuild-http-contract.md。单品修复与系统Gate仍待。


本阶段接续内部重建到READY，实现独立明确发布、实际alias核对、持久路由收尾及分项版本确认。尚无公开重建HTTP入口、管理员JWT全链或单品修复；不关闭B05/G3/G4/P0。

## 发布确认与权限

内部requestPublication按job ID及服务端绑定的namespace定位任务，必须提供详情中的sourceGeneration/targetGeneration/contractFingerprint和精确PUBLISH确认。每次复核当前DB ACTIVE平台管理员及maintenance:manage，namespace及job加锁后校验READY/绑定/代际/分项计数/当前模型契约，原子写PUBLISHING、published_by及审计；网络操作在事务外。已PUBLISHING/PUBLISHED且同一确认内容自然重放，不重复发布申请审计，变更内容409。

构建申请人和明确发布人可以不同。发布前旧发布者撤权会阻止新的alias切换；另一位当前管理员可明确重新确认，原子替换publisher、失效旧SQL租约并记录PUBLICATION_REAUTHORIZED，保留PUBLISHING。旧网络请求不能被SQL租约撤销，仍可能完成，后续必须核对实际alias。

## 发布执行及完整覆盖

发布领取可恢复的60秒租约、新owner/token，绑定publisher及当前路由；独立心跳、批次期限和5秒SQL事务时限。发布过期允许重新领取，因为该流程不调用模型。构建过期仍采用另一条“不自动重复付费”的失败策略，二者不可混淆。

每次先读取配置namespace的实际alias，只允许单一预期source或target物理索引、ON_SALE term过滤、非write alias且无routing。空alias、多索引、意外第三代、跨namespace及错误过滤器均保留PUBLISHING并记录固定PUBLISH_ALIAS_CONFLICT，不扩大移除范围。

alias仍在source时验证目标索引已经存在、完整mapping/维度/analyzer符合当前契约，不在发布阶段创建缺失目标。核对分项总数、上限及每项实际ES文档主键/业务版本，再按短事务分页读取当前目录（每页20，含tombstone及当前SKU/类目可索引状态），验证目标文档版本及状态。ES realtime multi-get检查_source.version和严格external版本+1、可见文档向量维度；业务版本相同时状态必须与当前快照一致，合法并发新版本可高于已读快照。不是只比较文档总数。

maxProducts限制该任务付费回填扫描量；READY后由普通增量双写进入的新目录行也需覆盖检查，但不借发布再次生成向量。当前目录验证另有固定10000行上限；超出/尚未完成增量同步时保持PUBLISHING等待恢复，不自动追加模型成本或修改确认限额。每次ES调用前后都不持有目录/任务SQL事务。此分页检查不是覆盖整个目录的单一时点快照；检查后发生的合法写入依靠building先写、active后写保证新代不缺失已在旧代可见的更新，SQL尚未同步的后续更改可能暂时在两代都滞后。

确认租约和发布人当前权限后，ES原子remove source alias（mustExist=true）和add target（ON_SALE过滤/非write）。必须再次读到单一target才激活DB路由。所有发布者共用持久namespace活动槽，晚到旧请求在旧alias已经不存在时不能追加回旧代。外部管理员并发任意手工修改alias不在独占发布协议内；遇到已可观察的意外归属会拒绝自动覆盖。

## 未知结果、路由与版本确认

网络响应丢失、ES错误、SQL激活/确认失败均不能将PUBLISHING猜测为FAILED/CANCELLED。保留任务、固定错误码，30秒后重试；SQL不可用而无法写入延期时保留租约，过期后恢复。error不包含ES/模型原始正文。

若下一次实际alias已在target，直接安全收尾，不再要求当前provider配置或旧发布者权限，不调用Embedding或重发切换。先原子active=target/清building绑定，再按manifest每批20项确认search_version，GREATEST且不超过当前商品业务版本，不改version/updated_at。分项标记与版本确认同事务。目录物理行确已不存在时记录PRODUCT_REBUILD_ITEM_ABSENT审计并标记分项，不虚构search_version；此分支当前以单测验证。

清building后仍由任务的active_namespace唯一约束保留活动槽，所有分项确认完并与processed_count一致才PUBLISHED并写最终审计，之后才允许下一代。后续增量读取持久active，不再写旧配置代。旧索引保留，不自动删除、不SQL模糊回退。

## 验证进度与部署前提

定向53单测/架构检查通过（本阶段新增19）；首轮10发布IT、10旧执行IT、1真实V17存量任务升级IT同命令21通过。首轮覆盖真实MySQL/ES、SQL激活及确认拒写、当前目录版本变化、撤权/再授权、分项版本异常、租约恢复及晚到旧代切换；全部本机合成模型，显式poll及principal/SQL/alias故障夹具，不是进程崩溃或管理员HTTP。

当前同一命令849应用单测/159类及37IT全部通过（13发布/10执行/6增量worker/5路由/1迁移/1存量任务升级/1导购），本阶段新19unit/14IT。此前目标53/初21被当前结果覆盖，不重复计数。Maven6m47、13:24:39结束；发布类210.499s不是生产SLA。

发布13场景共16次本机Embedding HTTP/16预算尝试，包含回填、第二次代际构建及两次普通增量，发布本身不产生新向量。真实HTTP代理已转发1次ES别名切换且丢弃响应，观测actual alias=target而DBactive=source/PUBLISHING，随后新service实例收尾。13场景共14任务最终PUBLISHED，全部旧索引保留；并发及READY后新增一行目录的覆盖/正常双写恢复通过。旧执行另9次模型/9预算，导购155应用HTTP、45Embedding/15Chat另列，新发布/执行均为应用HTTP0。

product-rebuild-publication-*20261027证据绑定1240 Java/SQL/build输入、4份证据，一次独立HASHES_MATCH；20本轮源另列，gate=NOT_EVALUATED。全849含并行配置不全归本轮。导购类末出现Tomcat Acceptor的AsynchronousCloseException；该类AFTER_CLASS关闭上下文，155HTTP断言均通过，保留日志hash，不借此推断生产SLA或重写为失败。

未应用新增迁移到既有库，未访问真实provider/秘密/外部提交或部署。

必须先让所有商品writer使用持久路由、保持同模型/维度契约并具备正确旧读alias，再启用默认关闭的重建功能；混合旧静态writer及发布后直接退回旧二进制不受支持。停用开关不清除PUBLISHING/双写状态；恢复需使用识别该协议的版本。旧数据/迁移/物理索引保留，修正用前向迁移，不覆盖V17/V18。
