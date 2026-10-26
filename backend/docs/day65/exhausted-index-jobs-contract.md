# 自动索引重试耗尽与终态（2026-10-26）

ExhaustedIndexJobsHttpIT使用生产商品/知识调度器、真实MySQL/Redis/MinIO/ES和本机合成模型。测试扫描/心跳1s、任务上限30s、Embedding客户端内部重试关闭。商品/图片/SKU/知识来源及两份TXT版本由真实API产生，SQL仅bootstrap身份/目录/Prompt及只读观测；业务前显式初始化一次商品alias，不直接调用worker/claim，不修改重试次数、期限或时钟。

## 真实预算耗尽

按商品description/知识正文的不同合成标记精确注入503，其他检索请求正常。两类任务并行走完初次尝试及三次重试：存储退避分别30、60、120秒，后续请求到达时间均不早于UTC期限，仍为同一job ID，每次新product-/knowledge-owner。每轮有最多15秒观测屏障并finally释放，避免仅靠快速瞬间采样。

前三次失败job进入RETRY_WAIT、释放owner/lease，retry_count依次1/2/3。第四次失败不再安排重试，两类job均FAILED且retry_count=max_retry=3、finished_at非空，商品outbox为DEAD。owner、lease_until、next_retry_at清空；商品lease token也清空。GET任务API实际核对状态、预算及固定EMBEDDING_UNAVAILABLE，上游合成错误原文不进入API/知识错误消息。

整个失败期间商品search_version仍3、导购0候选；旧知识版本FAILED且0 SQL chunk，publish409，最终无引用。耗尽后两类现有retry API各409，不扩大预算或隐式新建job。

## provider恢复后的独立新工作

模拟provider恢复200后，用实际商品OFF_SALE接口创建版本5新事件、实际TXT上传创建同来源第二版本。两类调度器自动完成新工作；新知识版本retry_count=0、1 SQL chunk/1 ES文档并可明确publish。它们证明定时器仍能工作，避免把调度线程停掉误认为耗尽终止。

随后连续10秒（87次只读观察）检查旧job仍FAILED、次数3、无租约/下次重试、finished_at不变；商品worker请求仍4次、知识只有新版本增加1次成功请求，没有旧job恢复调用。该有限时间观察结合领取查询排除FAILED/DEAD的源码检查，不宣称无限时间实测。旧知识版本仍0chunk，新旧任务/版本不同。

## 结果和边界

17:19首轮新增1IT通过，251.171秒（含完整210秒累计退避及启动/业务/观察）。33应用HTTP（200×21、201×6、202×2、409×4）；12Embedding/4Chat均本机合成，其中8次有意503。最终5任务=初始商品审核及两个新控制任务3成功+2耗尽失败，重试总6、引用0。

只新增测试，无生产源码/默认配置/迁移变化，历史697单测及其他集成未重跑，不重复计数。证据exhausted-index-jobs-{http,summary,manifest,integrity}-20261026.json保存最终JUnit方法/时长/hash、日志hash、脱敏时序、1159声明Java/构建/迁移输入及2证据，归档HASHES_MATCH；本轮测试与运行中捕获源码hash一致。快照含并行媒体源码不声明其验收，hash匹配不等于系统Gate。

单JVM/1s扫描/合成数据不能证明默认生产SLA、崩溃/租约过期抢占、多实例、正式provider/语义质量、UI或容量。Day54/G4/P0仍部分完成。源码审查发现知识RUNNING过期重领尚未消费重试预算，须独立处理；本次依赖503耗尽不能代替进程丢失或反复租约过期的上限验证。
