# 审计导出下载写后的当前授权

2026-11-01，延续导出审批写后复核口径。GET `/api/v1/admin/platform/audit-logs/export-requests/{requestId}/download` 原先只靠 JWT `@PreAuthorize("hasAuthority('audit:export')")`，查到可下载对象后直接 `markDownloaded` 并返回流；标记写入完成后若另一事务提交撤权，自然重放仍可能把一次性下载交给已失权调用方。列表/详情 GET、申请 POST 与审批 PATCH 的当前授权保持既有口径。本项只收紧下载返回前的授权窗口。

## 行为

既有 GET 保留一次性下载、过期/已下载 409、CSV 附件与 no-store。编号校验仍在授权前完成，非法参数 400 且不访问仓储。下载改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `audit:export`（ACTIVE 用户 + ACTIVE 角色）通过后执行真实 `findExportDownload`/`markDownloaded`，标记完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，下载标记与下载审计同事务回滚，不返回文件流。查无可下载对象也先复核再 409。最终授权依赖错误 503 脱敏。对象存储 GET 仍在标记前发生，失败时关闭流。

成功角色范围、一次性下载与附件头保持。新复核只缩小写后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。

## 验证设计

新增六项：非法编号在查询前拒绝；缺认证与当前授权不足在查询前拒绝；`markDownloaded` 完成后撤权；缺失下载读后撤权须 403 而非 409；下载最终授权数据库失败。检查异常分类，且写后复核已执行。单元本身不证明数据库回滚。最终授权依赖失败包装为 503 脱敏。

在既有 AuditLogAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `markDownloaded`，在当前事务内完成写入后再由另线程独立连接提交合成 `audit:export` 撤销。请求应 403，不返回文件；恢复权限后原下载 200。对象存储 GET 由测试桩返回合成 CSV，不启动 MinIO。保留匿名 401、错误角色 403、非法编号 400。

只有新合成容器/账户/`sys_audit_log`/`ops_maintenance_job`/`sys_file_object` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1789/228 类通过，31.006 秒/17:01:28，零失败/错误/跳过；新增六 unit。`AuditLogAuthorityHttpIT` 首轮 1/1 通过 16.40 秒/17:01:54。新行程 38 次 HTTP=3 登录+35 应用。下载写后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、非法编号 400 保持。终态合成审计行 2、导出作业 2、可下载作业 2、审批人 1，模型 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `2bb7a2dbe7d1672b73c89991d11d8c15c1c902e10a33bc83e5e612fcc1d207d3`，证据 `evidence/audit-export-download-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和下载 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
