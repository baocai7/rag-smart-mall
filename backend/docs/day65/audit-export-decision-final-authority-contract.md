# 审计导出审批写后的当前授权

2026-11-01，延续导出申请写后复核口径。PATCH `/api/v1/admin/platform/audit-logs/export-requests/{requestId}/decision` 原先只靠 JWT `@PreAuthorize("hasAuthority('audit:export')")`，校验编号与理由后直接 `decideExport`；审批写入完成后若另一事务提交撤权，自然重放仍可能把 APPROVED/REJECTED 交给已失权调用方。列表/详情 GET 与申请 POST 的当前授权保持既有口径。GET 下载仍仅 JWT 入口，本项只收紧审批返回前的授权窗口。

## 行为

既有 PATCH 保留批准/驳回、理由 5–500、申请人不得自审。编号与理由校验仍在授权前完成，非法参数 400 且不访问仓储。审批改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `audit:export`（ACTIVE 用户 + ACTIVE 角色）通过后执行真实 `findExportRequest`/`decideExport`，写入完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，作业状态与审批审计同事务回滚，不返回 APPROVED/REJECTED。查无申请也先复核再 404。最终授权依赖错误 503 脱敏。自审仍 422。

成功角色范围、no-store 保持。新复核只缩小写后窗口，不新增路由/DDL/字段，不改变下载。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。

## 验证设计

新增六项：非法编号/过短理由在查询前拒绝；缺认证与当前授权不足在写入前拒绝；`decideExport` 完成后撤权；缺失申请读后撤权须 403 而非 404；审批最终授权数据库失败。检查异常分类，且写后复核已执行。单元本身不证明数据库回滚。最终授权依赖失败包装为 503 脱敏。

在既有 AuditLogAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `decideExport`，在当前事务内完成写入后再由另线程独立连接提交合成 `audit:export` 撤销。请求应 403，不返回 APPROVED；恢复权限后原审批 200。保留匿名 401、错误角色 403、自审 422、过短理由 400。第二名平台管理员作为审批人，申请人不得自审。

只有新合成容器/账户/`sys_audit_log`/`ops_maintenance_job` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1783/228 类通过，31.225 秒/16:56:30，零失败/错误/跳过；新增六 unit。`AuditLogAuthorityHttpIT` 首轮 1/1 通过 16.52 秒/16:56:57。新行程 32 次 HTTP=3 登录+29 应用。审批写后独立撤权 403；恢复后 PATCH 200，匿名 401、错误角色 403、自审 422、过短理由 400 保持。终态合成审计行 2、导出作业 2、审批人 1，模型 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `a771d4d1622afe2d48e69f0f8d0ecd48e830484cecaff81d5025e3812ab64511`，证据 `evidence/audit-export-decision-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和审批 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对审计导出下载或其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
