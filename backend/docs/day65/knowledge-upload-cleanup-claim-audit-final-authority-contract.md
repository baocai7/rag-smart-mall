# B07 知识清理领取审计后的当前授权

2026-11-01，延续清理完成的审计后复核。领取原先在意图插入/RUNNING 租约写入后、审计前复核权限；`KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED` 与 `KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED` 审计写入期间若另一事务提交撤权，原流程仍可能成功领取。删除许可、列表详情、完成与存储事务外边界保持既有口径，本项只收紧领取审计之后的授权窗口。

## 行为

保留 claim 开始授权、写后/审计前复核，在真实 REQUESTED 与 CLAIMED 审计写入完成后再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503；异常退出原领取事务，意图插入、RUNNING 租约与新审计一起回滚。未形成可 defer 的租约。HEAD/DELETE 不会开始。完成审计后窗口、删除许可审计后窗口不在本项范围。

成功角色范围、fingerprint/confirmation、静默期、预算 3、自然重放、no-store 与领取审计字段保持。恢复权限后仍可对同一失败文件明确 cleanup。新复核只缩小领取审计期间的授权窗口，不新增审计或改变操作结果。

领取仍为原 REQUIRES_NEW/READ_COMMITTED/五秒事务。最终复核之后到 commit/响应仍有窗口，不宣称撤权与提交全程永久互斥；删除许可审计后窗口、列表详情读后授权、外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增领取两项各三参数化执行：REQUESTED/CLAIMED 审计完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏与对应审计调用已执行；REQUESTED 失败不写 CLAIMED/租约。原领取单测补 CLAIMED 后 mock 撤权/503。单元本身不证明数据库回滚。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增一次真实 HTTP 观察。仓储 spy 委托真实 SQL 写 `KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED`，在当前事务内先确认领取审计行已增加，再由另线程独立连接提交合成权限撤销。请求应 403，文件保持 FAILED，无意图行、无 HEAD/DELETE；恢复权限后原缺失确认 200 继续。保留旧完成审计后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务、回滚；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1712/228 类通过，25.310 秒/15:45:05，零失败/错误/跳过；新增八 unit（领取六参数化 + 原领取类两例）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 20.63 秒/15:45:30。清理旅程 68 次 HTTP=前阶段 67+本项 1，登记 41 不变。CLAIMED 审计已写入后独立撤权 403，无意图残留且无存储调用；恢复后原缺失确认 200。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD34/DELETE11/实际委托删除 8，模型 0。

4 自有 Java（1 生产修改、3 测试扩展）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `ff6c46a4c1ffb2cf3c14d2d2395644c5ce7eda3024160cb6e65a3eebfecd4e06`，证据 `evidence/knowledge-upload-cleanup-claim-audit-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/commit 响应窗口和领取 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理删除许可审计后授权或其它独立授权窗口，不触待批 Embedding，继续后端开发。
