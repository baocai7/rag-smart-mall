# 商品ES写后、SQL确认前的真实崩溃重放（2026-10-26）

ProductPostWriteCrashHttpIT新增一项实际OS进程故障验证，复用未改的ProductWorkerProcess。API/知识宿主保持运行、商品worker只在两个顺序JVM中启用。商品/媒体/SKU/状态、知识TXT/发布、导购/回放/历史仍经真实HTTP；SQL只bootstrap身份/目录/Prompt、只读观察及本轮明确的合成商品行锁，没有业务字段UPDATE或租约/次数/时钟改写。

## 确定的ES/SQL分界

首worker加载商品版本4并进入Embedding屏障后，测试单独JDBC连接执行SELECT version,search_version FOR UPDATE，持有该合成商品行锁。放行Embedding，让生产ES外部版本写入完成，实际search查询确认ON_SALE文档可见：源version4、外部_version5；此时search_version仍3、Outbox PROCESSING、job RUNNING、原owner/token/count0保持。目录确认的FOR UPDATE无法越过测试锁。

在锁仍持有时实际强制终止子JVM并waitFor确认退出，再rollback释放测试锁。确认事务没有半提交：search_version仍3，job finished_at为空且原租约保持。此故障窗口由真实行锁创造，不是直接改写任务状态或用mock跳过ES。

## 60秒后幂等恢复

终止后读取的最后heartbeat与lease_until相差精确60秒，job/Outbox一致。第二JVM原租约前ready，506次到期前检查不提前抢占；第二次真实商品Embedding到达不早于存储UTC期限，同Outbox/job换新owner/token，重试均1。

放行第二请求后自动完成SQL确认：search_version3→4，Outbox PUBLISHED、job SUCCEEDED，owner/token清空。实际ES文档仍外部5/源4，非空_seq_no、_primary_term及全部_source与崩溃前严格相同，证明没有再次改写ES文档。结合生产严格external版本冲突后精确read-back的代码，可确定对应幂等REPLAYED路径；测试未独立代理统计传输层409，不冒称直接观测该HTTP状态。

## 确认滞后时的读取边界

后台search_version是确认进度，当前读取逻辑并不以它或job状态作为上架授权。ES已有可搜索文档且实时SQL同SKU/状态/分类/价格等条件复核通过时，确认滞后窗口仍可返回真实卡片。本轮明确验证首轮确认前CANDIDATES、99元/正确SKU/站内主图，资料依据UNAVAILABLE；这与先前Embedding前尚无有效ES文档时0候选的场景不同。没有为方便测试新增读取门禁或改变生产逻辑。

恢复确认后第二轮仍正常卡片；再通过真实知识上传/索引/publish，第三轮生成1资料引用。回放/历史不增加模型调用，随后下架版本5由重启worker完成，当前0候选、旧计划保留。最终3 PUBLISHED商品事件、4 SUCCEEDED任务、总重试1、引用1，无重复事件/任务。

## 结果和证据

21:17首轮新1IT通过（98.777s），26应用HTTP（200×19、201×6、202×1），8Embedding/2Chat均本机合成。只有本轮测试源码新增，无本轮生产/默认配置/迁移修改；历史728单测/30分轮集成及旧进程用例未重复，不计入本轮。

product-postwrite-crash-{http,summary,manifest,integrity}-20261026.json保存最终JUnit/日志hash、两个子日志ready/hash、复制入口class hash、ES/SQL窗口与到期观测，归档1177声明Java/构建/迁移输入/2证据HASHES_MATCH。快照含并行模型预算新增11源及2既有源改动，不由本轮验收；收尾SOURCE_CHANGED仅并行ModelBudgetSettingsHttpIT，本轮测试/两证据仍匹配，详见同前缀closeout，历史快照不覆盖。初归档误把同前缀输出JSON当目录，修正仅筛目录后复用原HTTP文件，未重跑测试/覆盖历史，说明留在summary。

子进程清继承环境、仅复制启动入口+生产classpath，home/temp/合成配置/log均target内，只停止自建Process；JUnit清理通过，原始配置/日志正文/PID/token不归档。

本轮是一商品、一次受控post-ES/pre-SQL死亡、顺序重启和1s扫描/心跳；不证明同时多实例、任意迟到写入、反复崩溃、整个API故障、正式provider/资料/默认SLA/容量。hash匹配不等于系统Gate。接续回到P0矩阵B05的单品/全量重建执行缺口，先核对现有契约、版本代际、成本与并发边界；Day54/G4/P0仍部分完成。
