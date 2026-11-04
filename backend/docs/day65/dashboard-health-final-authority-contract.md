# 工作台健康读后的当前授权

2026-11-01，延续平台健康读后复核口径。GET `/api/v1/admin/dashboard?view=health` 原先只靠 JWT 角色声明的 `PLATFORM_ADMIN` 与 `health:read`，随后直接 `snapshot` 返回。探测完成后若另一事务提交撤权，自然重放仍可能把工作台健康投影交给已失权调用方。B21 管理 UI 接线保持既有口径。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B01 白名单投影、模型 NOT_PROBED、探测失败 200 UNAVAILABLE。筛选仍在服务前完成，非法 view 400 且不访问仓储。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：JWT 工作角色通过后，再核当前 DB `health:read`，执行真实 `snapshot`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回投影。最终授权依赖错误 503 脱敏。成功 no-store。JWT 角色不符仍 403，不调用探测。

成功角色范围保持当前 PLATFORM_ADMIN 且持有 `health:read`。新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：当前授权不足在探测前拒绝；`snapshot` 完成后撤权、改变身份；最终授权数据库失败；读后授权依赖失败；当前认证缺失；请求身份与当前主体不一致。检查异常分类。单元本身不证明数据库回滚。既有白名单脱敏与探测失败 200 项保持。

新增真实 HTTP IT。适配器 spy 委托真实 `snapshot`，在当前事务内完成后由另线程独立连接提交合成 `health:read` 撤销。请求应 403，不返回投影；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 view 400。既有 DashboardHealthHttpIT 池耗尽改为授权 503，与权限依赖故障口径一致。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1901/230 类通过，24.477 秒/20:33:47，零失败/错误/跳过；新增七 unit。`DashboardHealthAuthorityHttpIT` 首轮 1/1 通过 16.17 秒/20:32:51。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 view 400 保持。终态投影 status UNKNOWN（ES/MinIO 关闭），模型调用 0。

4 自有 Java（1 生产修改、3 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `6ab8499fa52abb76c35b5797e80a9daa0fbbe92ec89a84b44553db51de154228`，证据 `evidence/dashboard-health-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
