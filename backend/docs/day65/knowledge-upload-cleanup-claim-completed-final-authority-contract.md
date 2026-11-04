# B07 知识清理领取已完成捷径读后的当前授权

2026-11-01，延续完成回执读取的读后复核。领取在发现已有 COMPLETED 意图时原先直接返回完成视图；读取期间若另一事务提交撤权，自然重放仍可能把已完成清理结果交给已失权调用方。领取审计、删除许可、完成、列表详情、HEAD 校验、回执恢复与存储事务外边界保持既有口径，本项只收紧已完成捷径返回前的授权窗口。

## 行为

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。领取短事务在 COMPLETED 锁定读取与完成校验装配完成后，再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503，不返回完成视图，不开始 HEAD/DELETE。未完成领取路径的审计后复核保持。

成功角色范围、fingerprint/confirmation、静默期、预算 3、自然重放、no-store 保持。恢复权限后仍可对同一已记录完成自然重放。新复核只缩小已完成捷径读后窗口，不新增审计或改变已提交完成结果。

领取仍为原 REQUIRES_NEW/READ_COMMITTED/五秒事务。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增已完成捷径一项三参数化执行：COMPLETED 锁定读取完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏，且读后复核已执行。单元本身不证明数据库回滚。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增一次真实 HTTP 观察。仓储 spy 委托真实 SQL `findTask`（lock 且 COMPLETED），在当前事务内完成读取后再由另线程独立连接提交合成权限撤销。请求应 403，完成意图保持、无额外 HEAD/DELETE；恢复权限后原自然重放 200。保留旧领取/许可/完成审计后撤权与列表详情/校验/回执读后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1739/228 类通过，25.735 秒/16:07:34，零失败/错误/跳过；新增三 unit（已完成捷径三参数化）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 23.80 秒/16:08:04。清理旅程 76 次 HTTP=前阶段 75+本项 1，登记 41 不变。捷径读后独立撤权 403，无额外存储调用；恢复后自然重放 200。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD35/DELETE11/实际委托删除 8，模型 0。

3 自有 Java（1 生产修改、2 测试扩展）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `c20a288b410f0e178ffa5beb6ff8d3ae4749d8f1a4dc419bb7783e87b539648a`，证据 `evidence/knowledge-upload-cleanup-claim-completed-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和领取 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
