# 商品worker实际进程死亡与投影恢复（2026-10-26）

ProductProcessCrashHttpIT运行独立API/知识宿主和两个先后启动的商品worker JVM，生产商品scheduler/executor/Outbox领取与确认均真实执行。API宿主关闭商品worker，启用知识worker；子进程恰好相反。业务经实际登录、商品/主图/SKU/状态、知识来源/TXT/发布、MERGE确认与导购/回放/历史接口创建，SQL只准备身份/目录/Prompt及只读观察；不直接调用worker，不改租约、retry_count或时钟。

## 崩溃和到期接手

首个子进程自动完成审核版本3投影，在ON_SALE版本4的Embedding等待中观测心跳推进后被destroyForcibly，waitFor/isAlive确认实际退出。读取终止后的最后heartbeat_at/lease_until，精确相差60000ms，job与Outbox期限一致。

API仍响应，search_version/esVersion保持3，导购0候选。独立知识worker完成实际TXT索引并经publish，导购仍0候选，证明已发布资料不会使尚无商品投影的记录提前出现。

第二个不同PID的JVM在旧租约到期前ready；489次到期前只读检查中，Outbox PROCESSING、job RUNNING、原owner/token和count0不变。第二次worker Embedding到达不早于存储UTC期限；同Outbox ID和同job ID接手，换新product-owner及lease token，两表retry_count均1，写入放行前search_version仍3。

放行后自动PUBLISHED/SUCCEEDED、清owner/token、search_version=4。实际ES读取同时检查_source.version=4和外部_version=5：生产从零业务版本映射external=business+1，不能把两者混为一谈。第三轮导购得到真实商品/SKU/99元/主图及1资料引用，回放和历史不增加模型调用。

继续真实OFF_SALE版本5，由重启worker自动投影，当前导购0候选；旧历史仍保留第三轮原计划。最终3 PUBLISHED商品事件、4 SUCCEEDED index jobs、总重试1、引用1，商品worker Embedding恰好两次，没有重复任务。

## 子进程与证据隔离

ProductWorkerProcess仅复制入口class，classpath剔除整个target/test-classes，余下生产classes/依赖；确认真实ProductOutboxJobScheduler后才输出ready。清空继承环境，user.home、java.io.tmpdir、合成配置/log均target/gates/product-crash-*内。只操作直接创建并保存的Process对象；JUnit AfterEach停止剩余自建子进程并等待退出。无真实凭证/.env/外部provider，配置/日志正文/PID/token不归档。

测试1s扫描/心跳、30s任务上限、20s客户端超时，租约保留生产60s；alias仅业务前初始化一次部署夹具。不是默认扫描、心跳、延迟或容量SLA。

## 验证和局限

首轮20:13在业务4对应ES5处失败，是测试误把外部版本当业务版本。保留失败JUnit/source/log hash；按生产既有映射分别断言两个值后，21:08同一用例通过（98.4s）。仍只计1个不同JUnit用例，不把初次失败/重复运行加入通过数。26应用HTTP（200×19、201×6、202×1），8Embedding/4Chat均本机合成。

只新增两测试/支持源，没有生产/默认配置/迁移变化；历史728单测/30分轮集成及知识进程测试未重复，不并入本轮。证据product-process-crash-{http,summary,manifest,integrity}-20261026.json保存最终方法/时长/XML hash、两轮日志/失败摘要、子日志ready/hash、入口class hash与脱敏观察；1165 Java/构建/迁移输入及2证据归档HASHES_MATCH。相对知识进程快照仅新增本轮两源，既有声明源hash无差异，不据此声明并行功能或整个系统Gate。

本轮仅一次商品Embedding前死亡、顺序重启且API/知识宿主保持可用，不覆盖同时多实例、连续崩溃耗尽、ES已写而SQL未确认时死亡/迟到写入、整个API故障、正式provider/数据/UI/容量。下一项核对ES写入后、SQL确认前进程丢失的幂等重放和版本一致性；Day54/G4/P0继续部分完成。
