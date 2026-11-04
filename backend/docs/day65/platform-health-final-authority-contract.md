# 平台健康读后的当前授权

2026-11-01，延续 MCP 工具列表读后复核口径。GET `/api/v1/admin/platform/health` 原先只靠 JWT `@PreAuthorize("hasAuthority('health:read')")`，随后直接 `snapshot`/`taskSnapshot` 返回。队列 SQL 完成后若另一事务提交撤权，自然重放仍可能把健康与失败任务交给已失权调用方。Dashboard 健康 JWT 窗口与 B21 管理 UI 接线保持既有口径。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 Actuator 组件、非敏感模型配置、队列积压与失败任务脱敏。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：当前 DB `health:read`（ACTIVE 用户 + ACTIVE 角色权限）通过后执行真实 `snapshot` 与 `taskSnapshot`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回健康。最终授权依赖错误 503 脱敏。成功 no-store。

成功角色范围保持当前持有 `health:read` 的关系。新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺认证与当前授权不足在探测前拒绝；`snapshot`/`taskSnapshot` 完成后撤权、改变身份；最终授权数据库失败；缺任务快照仍先复核再空集合。检查异常分类。单元本身不证明数据库回滚。既有控制器映射与脱敏项保持。

新增真实 HTTP IT。适配器 spy 委托真实 `taskSnapshot` SQL，在当前事务内完成后由另线程独立连接提交合成 `health:read` 撤销。请求应 403，不返回健康；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503。

只有新合成容器/账户与参考队列夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1894/230 类通过，24.340 秒/20:28:37，零失败/错误/跳过；新增七 unit。`AdminHealthAuthorityHttpIT` 首轮 1/1 通过 16.03 秒/20:28:07。新行程 10 次 HTTP=2 登录+8 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503 保持。终态参考队列 3，模型调用 0。

8 自有 Java（4 生产修改、4 测试）、当前 33 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `3991b62680488188f68379cdb5efde517f8d5a6dd44e717687252e68e385bde6`，证据 `evidence/platform-health-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对 Dashboard 健康当前授权或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
