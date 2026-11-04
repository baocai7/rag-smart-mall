# 审计导出申请详情读后的当前授权

2026-11-01，延续审计日志列表读后复核口径。GET `/api/v1/admin/platform/audit-logs/export-requests/{requestId}` 原先只靠 JWT `@PreAuthorize("hasAuthority('audit:read')")`，解析编号后直接 `findExportRequest`，缺失即 404，无当前库复核；详情 SQL 完成后若另一事务提交撤权，自然重放仍可能把导出作业元数据交给已失权调用方。列表 GET 读后授权保持既有口径。POST 申请、PATCH 审批与 GET 下载仍仅 JWT 入口，本项只收紧导出详情返回前的授权窗口。

## 行为

既有 GET 保留编号、作业号、状态、进度、申请人、结果文件与时间字段。编号解析仍在授权前完成，非法参数 400 且不访问仓储。详情改为独立只读 REQUIRES_NEW/READ_COMMITTED/五秒短事务：当前 DB `audit:read`（ACTIVE 用户 + ACTIVE 角色，不额外过滤 role_code）通过后执行真实 `findExportRequest`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，最终授权依赖错误 503 脱敏，不返回已读详情。查无详情也先复核再 404。

成功角色范围、no-store 保持。新复核只缩小读后窗口，不新增路由/DDL/字段，不改变申请/审批/下载。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。

## 验证设计

新增六项：非法编号在查询前拒绝；缺认证与当前授权不足在查询前拒绝；`findExportRequest` 完成后撤权；缺失详情读后撤权须 403 而非 404；详情最终授权数据库失败。检查异常分类，且读后复核已执行。单元本身不证明数据库回滚。最终授权依赖失败包装为 503 脱敏。

在既有 AuditLogAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `findExportRequest`，在当前事务内完成读取后再由另线程独立连接提交合成权限撤销。已存在详情与缺失详情均应 403，不返回作业、也不用 404 泄露存在性；恢复权限后原详情 200。保留匿名 401、错误角色 403、非法编号 400。

只有新合成容器/账户/`sys_audit_log`/`ops_maintenance_job` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1772/228 类通过，32.162 秒/16:44:10，零失败/错误/跳过；新增六 unit。`AuditLogAuthorityHttpIT` 首轮 1/1 通过 15.84 秒/16:44:45。新行程 18 次 HTTP=2 登录+16 应用。导出详情与缺失详情读后独立撤权两次 403；恢复后 GET 200，匿名 401、错误角色 403、非法编号 400 保持。终态合成审计行 2、导出作业 1，模型 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `fb680a4a8915f45d1ea9872b637f35f30b53dc9f64f79ad4256ae1037cafa5ff`，证据 `evidence/audit-export-request-read-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和详情 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对审计导出申请写后授权或审批/下载或其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
