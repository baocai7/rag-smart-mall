# B07 知识清理列表/详情读后的当前授权

2026-11-01，延续清理删除许可的审计后复核。列表与详情原先在读取前取当前权限，读完后直接返回；查询期间若另一事务提交撤权，仍可能把已读到的自有失败上传暴露出去。领取、删除许可、完成与存储事务外边界保持既有口径，本项只收紧列表/详情返回前的授权窗口。

## 行为

既有 GET `/admin/knowledge/uploads` 与 `/admin/knowledge/uploads/{fileId}` 保持 URL、分页、归属过滤、fingerprint 与 no-store。每条在读取前捕获授权身份，完成真实 `listOwned`/`findOwned` 及任务装配后再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503，不返回列表或详情内容。查无详情也先复核再 404，查询期间撤权不披露目标是否存在。

列表与详情改为独立只读 REQUIRES_NEW/READ_COMMITTED/五秒事务，复核看到已提交撤权；外层 REPEATABLE_READ 不把旧权限快照带进内部读取。内部只观察已提交事实。成功角色范围、静默期、清理写入与 HEAD/DELETE 事务外边界保持。新复核只缩小读后窗口，不新增审计或改变清理结果。

最终复核到响应仍有窗口，不宣称撤权与返回全程永久互斥；写入审计后窗口已另核，外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增列表、详情、缺失详情各三参数化执行：真实读取完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏，且读后复核已执行。单元本身不证明数据库回滚。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增三次真实 HTTP 观察。仓储 spy 委托真实 SQL `listOwned`/`findOwned`，在当前事务内先完成读取，再由另线程独立连接提交合成权限撤销。请求应 403，无列表/详情内容；缺失详情同样 403 而非 404。恢复权限后原 fingerprint 与后续清理旅程继续。保留旧领取/许可/完成审计后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1729/228 类通过，24.334 秒/15:51:38，零失败/错误/跳过；新增九 unit（列表/详情/缺失详情各三参数化）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 20.97 秒/15:52:08。清理旅程 72 次 HTTP=前阶段 69+本项 3，登记 41 不变。读后独立撤权三次均为 403；缺失详情不回 404。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD35/DELETE11/实际委托删除 8，模型 0。

3 自有 Java（1 生产修改、2 测试扩展）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `ca49b203edc90e15bcbe5bd7d4d0889fdb2fb80a833e4f6fecc913b1d126dd11`，证据 `evidence/knowledge-upload-cleanup-read-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和读事务 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
