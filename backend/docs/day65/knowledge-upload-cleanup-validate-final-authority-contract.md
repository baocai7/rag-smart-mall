# B07 知识清理 HEAD 校验读后的当前授权

2026-11-01，延续清理列表/详情的读后复核。HEAD 校验 `validate()` 原先在锁定自有文件与 RUNNING 租约后直接返回对象地址；读取期间若另一事务提交撤权，仍可能发出 HEAD。领取、删除许可、完成、列表详情与存储事务外边界保持既有口径，本项只收紧校验返回前的授权窗口。

## 行为

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。校验短事务在 `findTask` 与围栏检查完成后，再复核同一 actor 当前权限。权限撤销或身份改变抛 403，最终授权依赖错误抛脱敏 503，不返回对象地址。已领取租约由 defer 释放为 PENDING，不开始 HEAD/DELETE。

成功角色范围、fingerprint/confirmation、静默期、预算 3、自然重放、no-store 保持。恢复权限后仍可对同一失败文件明确 cleanup。新复核只缩小校验读后窗口，不新增审计或改变清理结果。

校验仍为原 REQUIRES_NEW/READ_COMMITTED/五秒事务。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；完成回执读取、外部任意修改历史权限也不在本项范围。对象存储 HEAD/DELETE 仍在实际 SQL 事务外。

## 验证设计

新增校验一项三参数化执行：RUNNING 租约读取完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类/脱敏，且读后复核已执行。单元本身不证明数据库回滚。

在既有 OwnedKnowledgeUploadCleanupHttpScenario 增一次真实 HTTP 观察。仓储 spy 委托真实 SQL `findTask`，在当前事务内确认 RUNNING 后再由另线程独立连接提交合成权限撤销。请求应 403，文件保持 FAILED、意图 PENDING、次数 0、对象仍在、无 HEAD/DELETE；恢复权限后原删除确认 200。保留旧领取/许可/完成审计后撤权与列表详情读后撤权。

只有新合成容器/账户/TXT，真实 JWT、SQL、MinIO、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1732/228 类通过，24.483 秒/15:57:46，零失败/错误/跳过；新增三 unit（校验三参数化）。`KnowledgeUploadRegistrationHttpIT` 首轮 1/1 通过 21.12 秒/15:59:37。清理旅程 73 次 HTTP=前阶段 72+本项 1，登记 41 不变。校验读后独立撤权 403，无 HEAD/DELETE；恢复后原删除确认 200。终态 11 完成意图/11 完成审计/11 DELETED，4 已登记文件/对象保留，HEAD35/DELETE11/实际委托删除 8，模型 0。

3 自有 Java（1 生产修改、2 测试扩展）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全配置/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `4eb1b6c1ba87932662f427de88e6bafd363e44ac6dcde04bf4df4a7ea2f228ed`，证据 `evidence/knowledge-upload-cleanup-validate-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和校验 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理完成回执读取读后授权或其它独立窗口，不触待批 Embedding，继续后端开发。
