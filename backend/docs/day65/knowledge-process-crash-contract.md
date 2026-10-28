# 知识worker实际进程死亡与重启（2026-10-26）

KnowledgeProcessCrashHttpIT首轮验证真实OS子进程死亡后的生产领取恢复。API应用的知识调度器关闭、商品调度器以1s测试扫描自动投影；两个先后启动的独立JVM运行实际SmartMallApplication及知识调度器。SQL仅bootstrap身份/叶分类/Prompt和只读观察，业务通过真实商品/主图/SKU/状态、知识来源/TXT上传、MERGE确认、导购/回放/历史API创建。

## 进程隔离与生命周期

子进程classpath只含复制的processfixture.KnowledgeWorkerProcess入口、生产classes和依赖，去除整个target/test-classes，避免加载其他测试配置。入口实际启动Spring应用并确认知识scheduler bean后才输出ready。ProcessBuilder清空继承环境，子进程user.home、java.io.tmpdir、合成properties和日志均限定在本测试target/gates/knowledge-crash-*目录。配置只含该隔离MySQL/Redis/MinIO/ES、本机Chat/Embedding和既有合成JWT/PII数据，不读取真实认证文件或.env。

只操作本测试直接创建并保存的Process对象，不扫描/选择外部PID。先启动worker1并观察一次心跳推进，确认RUNNING/count0；在Embedding等待中destroyForcibly，waitFor确认已退出且isAlive=false后才放行旧请求。最后AfterEach对仍存活的自建worker执行停止并等待，必要时强制终止，JUnit成功涵盖清理。配置/日志正文与PID不归档，只存ready结果及日志hash。

## 不压缩的60秒租约

终止后读取最后heartbeat_at与lease_until，相差精确60000ms；保持数据库原值，不手改租约/重试次数/时间。worker2使用不同OS进程，在旧租约到期前已ready。到期前477次只读检查仍为旧owner/count0，没有提前抢占。

第二次真实worker Embedding请求的到达时间不早于存储UTC到期时间。同一知识job由新的knowledge-owner接手，retry_count=1，恢复前SQL chunk仍0。第二次请求放行后生产解析/索引链自动SUCCEEDED，最终只有1 job、1 SQL chunk/1 ES文档；版本仍INDEXING，清空owner。崩溃等待时publish409，恢复索引后未publish仍无资料引用。

明确publish后第四轮导购出现正确商品/SKU/99元/站内主图及实际资料引用；回放事件一致，历史计划保持，均无额外Chat/Embedding。最终只有1持久化引用。商品alias在业务前显式初始化一次，知识alias由生产executor建立，不把部署前置条件冒充自动发布。

## 结果与局限

19:49首轮新1IT通过（100.482s），25应用HTTP（200×17、201×6、202×1、409×1），8Embedding/1Chat均本机合成。两worker进程/一次强制死亡、两次worker Embedding、一次过期重领；API宿主全过程可用。没有生产/默认配置/迁移变化，历史728单测/30分轮集成未重跑，不计入本轮。

证据knowledge-process-crash-{http,summary,manifest,integrity}-20261026.json，记录JUnit方法/时长/XML hash、Maven及两个子日志hash/ready、复制入口class hash与脱敏观察；1163声明Java/构建/迁移输入及2证据归档HASHES_MATCH。与上一快照相比，仅新增本轮两测试/支持源及并行AlertLifecycleHttpIT，既有源码无差异；未运行/验收该并行告警用例。hash匹配不决定系统Gate。

本轮只覆盖知识Embedding前的一次实际进程死亡、顺序重启、1s扫描/心跳、未改变的默认60s租约。没有同时多实例、连续崩溃耗尽、WRITE_ES/VERIFY之后死亡、迟到ES写入、整个API宿主故障、默认扫描/心跳SLA、正式provider/资料或容量证明。下一项补商品worker实际进程死亡及同版本投影恢复；Day54/G4/P0继续部分完成。
