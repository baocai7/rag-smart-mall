# MCP 工具列表读后的当前授权

2026-11-01，延续 Prompt 列表读后复核口径。GET `/api/v1/admin/mcp/tools` 原先只靠 JWT `@PreAuthorize("hasAuthority('config:manage')")`，解析 roleCode 后直接 `findActive` 返回。SQL 完成后若另一事务提交撤权，自然重放仍可能把工具注册表交给已失权调用方。Admin 健康与 B21 管理 UI 接线保持既有口径。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 roleCode 筛选与按工具聚合角色。筛选仍在授权前完成，非法参数 400 且不访问仓储。列表改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：当前 DB `config:manage`（ACTIVE 用户 + ACTIVE `PLATFORM_ADMIN`）通过后执行真实 `findActive`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回工具。最终授权依赖错误 503 脱敏。成功 no-store。

成功角色范围保持持有 `config:manage` 的当前 PLATFORM_ADMIN 关系。新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法筛选在查询前拒绝；缺认证与当前授权不足在查询前拒绝；`findActive` 完成后撤权、改变身份；带角色筛选读后撤权；列表最终授权数据库失败。检查异常分类。单元本身不证明数据库回滚。既有角色聚合与规范化项保持。

新增真实 HTTP IT。仓储 spy 委托真实 SQL `findActive`，在当前事务内完成后由另线程独立连接提交合成 `config:manage` 撤销。请求应 403，不返回工具；恢复权限后原列表 200。保留匿名 401、错误角色 403、非法 roleCode 400、池满 503。

只有新合成容器/账户与参考 `ai_mcp_tool` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1887/229 类通过，24.018 秒/20:22:42，零失败/错误/跳过；新增七 unit。`McpToolsAuthorityHttpIT` 首轮 1/1 通过 16.53 秒/20:22:11。新行程 11 次 HTTP=2 登录+9 应用。列表读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 roleCode 400 保持。终态参考工具 3，模型调用 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `1521bdc40dc057e14310e09f57dbe63b987926710b223eb0a1c30268794a5348`，证据 `evidence/mcp-tools-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
