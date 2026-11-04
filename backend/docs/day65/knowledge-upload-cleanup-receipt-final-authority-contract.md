# B07 知识清理完成回执读取读后的当前授权

2026-11-01，延续清理 HEAD 校验的读后复核。完成回执 `completedIfRecorded()` 原先在读到 COMPLETED 后直接返回视图；读取期间若另一事务提交撤权，恢复路径仍可能把已完成清理结果交给已失权调用方。领取、删除许可、完成审计、列表详情、HEAD 校验与存储事务外边界保持既有口径，本项只收紧回执返回前的授权窗口。

## 行为

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。回执只读短事务在 COMPLETED 任务与完成校验装配完成后，再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503，不返回完成视图。未完成时仍返回 null，便于原 RUNNING 租约 defer。清理编排把回执路径上的 403 升为最终失败，不再被提交回执丢失的 503 盖住。

成功角色范围、fingerprint/confirmation、静默期、预算 3、自然重放、no-store 保持。恢复权限后仍可对同一已记录完成自然重放。新复核只缩小回执读后窗口，不新增审计或改变已提交完成结果。

回执仍为原 REQUIRES_NEW/READ_COMMITTED/五秒只读事务。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；领取已完成捷径、外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增回执一项三参数化执行：COMPLETED 读取完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏，且读后复核已执行。服务单测覆盖提交回执丢失后回执路径 403 升格。单元本身不证明数据库回滚。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增一次真实 HTTP 观察。完成事务实际提交后丢失确认，仓储 spy 仅在 `completedIfRecorded` 事务内对 COMPLETED `findTask` 加入独立撤权。请求应 403，完成意图/审计已提交，不返回完成视图；恢复权限后原丢失确认自然重放 200。保留旧领取/许可/完成审计后撤权与列表详情/校验读后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1736/228 类通过，25.112 秒/16:04:08，零失败/错误/跳过；新增四 unit（回执三参数化 + 服务升格一例）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 21.13 秒/16:04:40。清理旅程 75 次 HTTP=前阶段 73+本项 2，登记 41 不变。回执读后独立撤权 403，完成意图已提交；恢复后自然重放 200。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD35/DELETE11/实际委托删除 8，模型 0。

5 自有 Java（2 生产修改、3 测试扩展）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `5b95b5953f87c2c9929847acdebb4f64c07d242f359e5f77bd66c6134d580b94`，证据 `evidence/knowledge-upload-cleanup-receipt-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和回执 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对领取已完成捷径读后授权或其它独立窗口，不触待批 Embedding，继续后端开发。
