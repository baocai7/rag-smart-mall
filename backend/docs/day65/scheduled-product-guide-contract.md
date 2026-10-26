# Day54 自动调度、续租到导购可见性（2026-10-26）

## 执行入口

ScheduledProductGuideHttpIT仅在测试属性启用生产ProductOutboxJobScheduler与KnowledgeIndexJobScheduler，扫描和心跳间隔1000ms、初始延迟0、任务上限30s。两类调度器Bean均真实加载；测试不注入租约/执行器，不调用poll/claim/execute/process，任务由Spring定时器领取并推进。

业务数据经真实商品/主图/SKU/状态、知识来源/TXT上传、MERGE确认与导购API创建，SQL只bootstrap身份/叶分类/Prompt。测试在任何业务写入前显式初始化一次商品物理索引/读alias，属于部署前置条件；后续不手动切alias，知识读alias由生产知识executor自动初始化。

生产代码、默认配置、迁移及部署均无修改。当前单JVM、单商品/知识版本、二维本地合成模型和1s测试配置不代表默认生产时序、吞吐或容量。

## 两道有界观测

本机模拟Embedding仅阻塞下一次请求，每次最多15s，测试finally主动放行；生产客户端超时20s。先暂停商品ON_SALE投影，再暂停上传知识的Embedding阶段：

| 阶段 | 自动执行与租约证据 | 对外可见性 |
| --- | --- | --- |
| 商品投影阻塞 | outbox owner为production scheduler生成的product-前缀；同owner下heartbeat_at与lease_until均推进 | 后台商品API仍响应、esVersion仍3，导购0候选 |
| 商品放行 | 自动完成版本4、outbox PUBLISHED且租约清空 | 导购得到实际创建SKU/99元/站内主图，暂无知识依据 |
| 知识Embedding阻塞 | knowledge- owner保持，heartbeat_at及lease_until推进；job API为RUNNING | 发布409，导购不得引用未完成资料 |
| 知识任务完成 | 自动SUCCEEDED、租约清空、alias可读；版本仍INDEXING | 完成索引不自动发布，导购仍无资料依据 |
| 明确发布 | publish接口复核当前sourceVersion及已验证索引 | 第五轮导购产生真实商品资料引用，回放/历史不再调用模型 |
| 商品下架 | 定时任务自动投影版本5/OFF_SALE | 新会话0候选 |

最终两道阻塞均确认主动释放，四个index jobs重试总数0，防止请求超时后异常重试悄悄掩盖观测。续租不仅检查心跳时间，也检查到期时间延长；原始owner UUID/租约token不归档，只保留前缀及校验结果。

await只在20s有界期限内轮询读取状态，100ms间隔；这不是固定sleep猜测完成，也不是延迟SLA。观测耗时仅为本次等待样本。

## 验证与范围

新1IT首轮通过，补强lease_until、主动释放和零重试断言后再次1/1通过；同一个JUnit用例不重复计数。34应用HTTP（200×25、201×7、202×1、409×1），9Embedding/4Chat本机HTTP、3商品PUBLISHED事件/4成功index jobs/1持久化引用。无额外直接存储GET计数；后台MinIO/ES调用未冒充应用HTTP。

只有测试源码新增，未重复跑此前全量697单测或旧集成；697为published-product-guide切片历史基线。两次成功日志hash、最终JUnit方法/时长/hash与HTTP观测独立保存。

证据scheduled-product-guide-{http,summary,manifest,integrity}-20261026.json，归档时1147声明Java/构建/迁移输入与2证据HASHES_MATCH；收尾复验SOURCE_CHANGED仅两份并行FailedProductMediaRepository/JDBC文件，本轮测试hash及2证据仍一致，差异见同前缀closeout。原快照保持不动，不声称当前全工作区已重构建或并行恢复已验收。下一项自动依赖故障/重试恢复验收；进程死亡、租约过期抢占、多实例、正式provider/资料/语义质量/UI/容量及全角色G4/P0继续待办。
