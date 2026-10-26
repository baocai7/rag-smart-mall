# Day54 自动依赖失败与真实退避恢复（2026-10-26）

RetryingProductGuideHttpIT启用生产商品/知识Spring调度器，测试扫描/心跳1s、任务上限30s，Embedding客户端重试关闭、超时20s。商品、主图、SKU、知识来源/TXT、偏好确认及导购均由真实API创建；SQL仅准备身份/目录/Prompt，只读观察运行状态。商品alias在业务前初始化一次，不直接调用worker/claim/poll，不修改retry_count、next_retry_at、时钟或生产配置。

本机模拟provider按商品description与知识正文中的不同合成标记精确定位worker请求，各第一次返回503，第二次正常。两次调用均有最多15s的有界观测屏障，finally释放；导购检索请求不命中故障标记。实际provider尝试计数、同job与新owner、数据库退避共同区分任务重试与客户端内部重试。

| 观测 | 商品投影 | 知识索引 |
| --- | --- | --- |
| 首次503 | RETRY_WAIT，retry_count=1，固定EMBEDDING_UNAVAILABLE | RETRY_WAIT，版本FAILED，retry_count=1，固定错误码 |
| 等待期间 | job owner/lease清空，search_version仍3，导购0候选 | owner/lease清空，SQL chunk为0，发布409，导购无资料引用 |
| 实际重试 | 存储next_retry_at与updated_at相差30s；第二次请求不早于UTC到期时间；同job、新product-owner | 同样保持真实30s退避、同job、新knowledge-owner |
| 恢复后 | 自动投影版本4，当前商品/SKU/99元/主图成为候选 | 自动SUCCEEDED，恰好1 SQL chunk/1 ES文档，错误码清空；版本仍INDEXING |
| 发布以后 | 导购引用实际该商品资料 | 明确publish后第五轮生成1引用，回放/历史无新增模型请求 |

最终自动下架投影版本5；3个商品事件PUBLISHED、4个index jobs SUCCEEDED、重试总数2，两个故障任务各retry_count=1、worker尝试各2，无新增重复任务/分块/引用。API与知识错误消息不包含合成上游原文标记。

17:08首轮新增1IT通过（90.52s），27应用HTTP（200×19、201×6、202×1、409×1）、10Embedding/2Chat均本机合成。后台存储/ES调用不混入应用计数。没有重跑历史697单测或旧集成，不重复累计；没有生产修改需要补全量回归。

证据retrying-product-guide-{http,summary,manifest,integrity}-20261026.json保存脱敏观测、最终JUnit方法/时长/XML hash、运行日志hash及1158声明Java/构建/迁移输入和2证据，归档HASHES_MATCH。声明快照含并行媒体工作，不证明其验收或整个当前工作区已全量构建。HASHES_MATCH不等于系统Gate。

本轮只验证每类任务一次短暂故障、单JVM、1s扫描和真实不变30s退避，不是重试耗尽、进程死亡、租约抢占、多实例、默认生产时序/SLA、正式provider/资料、UI/容量或开放语义质量验收。Day54/G4/P0继续部分完成；下一项核对持续依赖失败的有界终止及停止自动重试。
