# B07 知识清理删除许可审计后的当前授权

2026-11-01，延续清理领取的审计后复核。删除许可原先在次数/REVIEW 写入后、审计前复核权限；`KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED` 与 `KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED` 审计写入期间若另一事务提交撤权，原流程仍可能发出 DELETE。领取、完成、列表详情与存储事务外边界保持既有口径，本项只收紧删除许可审计之后的授权窗口。

## 行为

保留 reserveDelete 开始授权、写后/审计前复核，在真实 ATTEMPT 与 REVIEW_REQUIRED 审计写入完成后再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503；异常退出原许可事务，次数增加、REVIEW 状态与新审计一起回滚。已领取租约由 defer 释放为 PENDING，不授予新删除权，不伪造当前角色。HEAD 可能已发生，DELETE 不会发出。

成功角色范围、fingerprint/confirmation、静默期、预算 3、自然重放、no-store 与许可审计字段保持。恢复权限后仍可对同一失败文件明确 cleanup。新复核只缩小许可审计期间的授权窗口，不新增审计或改变操作结果。

许可仍为原 REQUIRES_NEW/READ_COMMITTED/五秒事务。最终复核之后到 commit/响应仍有窗口，不宣称撤权与提交全程永久互斥；列表详情读后授权、外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增许可两项各三参数化执行：ATTEMPT/REVIEW_REQUIRED 审计完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏与对应审计调用已执行。原许可单测补 ATTEMPT 后 mock 撤权/503。单元本身不证明数据库回滚。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增一次真实 HTTP 观察。仓储 spy 委托真实 SQL 写 `KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED`，在当前事务内先确认许可审计行已增加，再由另线程独立连接提交合成权限撤销。请求应 403，文件保持 FAILED、意图 PENDING、次数 0、对象仍在、无 DELETE；恢复权限后原删除确认 200。保留旧领取/完成审计后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务、回滚；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1720/228 类通过，25.197 秒/15:48:10，零失败/错误/跳过；新增八 unit（许可六参数化 + 原许可类两例）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 20.75 秒/15:48:35。清理旅程 69 次 HTTP=前阶段 68+本项 1，登记 41 不变。ATTEMPT 审计已写入后独立撤权 403，次数回滚为 0 且无 DELETE；恢复后原删除确认 200。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD35/DELETE11/实际委托删除 8，模型 0。

4 自有 Java（1 生产修改、3 测试扩展）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `705021273f695c0a4d3db677b673a2136f779ac18e6f69a0f69f3e8d889f981f`，证据 `evidence/knowledge-upload-cleanup-permit-audit-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/commit 响应窗口和许可 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理列表/详情读后授权或其它独立授权窗口，不触待批 Embedding，继续后端开发。
