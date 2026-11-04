# 工作台快捷入口读后的当前授权

2026-11-01，延续工作台任务读后复核口径。GET `/api/v1/admin/dashboard?view=shortcuts` 原先只靠 JWT 工作角色与对应权限声明过滤静态定义，随后直接返回入口列表。投影完成后若另一事务提交撤权，自然重放仍可能把工作区入口交给已失权调用方。商品重建剩余窗口与 B21 管理 UI 接线本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B01 工作区静态入口、JWT 工作角色过滤与空集合 403。筛选仍在服务前完成，非法查询参数 400 且不访问仓储。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：JWT 工作角色通过后，再核当前 DB 对本批入口代码的角色与权限，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回入口。最终授权依赖错误 503 脱敏。成功 no-store。JWT 角色不符仍 403，不调用授权 SQL。

成功角色范围保持现有工作区组合：PLATFORM_ADMIN 入口仍分别要求 `health:read`/`audit:read`/`rbac:manage`。新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：当前授权不足在返回前拒绝；投影完成后撤权、改变身份；最终授权数据库失败；读后授权依赖失败；当前认证缺失；请求身份与当前主体不一致。检查异常分类。单元本身不证明数据库回滚。既有工作区过滤项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `mayRead`，在当前事务内首次核权完成后由另线程独立连接提交合成 `health:read` 撤销。请求应 403，不返回入口；恢复权限后原快照 200。暖 JWT 403 同时撤 `health:read`/`audit:read`/`rbac:manage`，因为转换器会按剩余权限继续放出其它入口。保留匿名 401、错误角色 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1922/230 类通过，23.777 秒/20:51:09，零失败/错误/跳过；新增七 unit。`DashboardShortcutsAuthorityHttpIT` 首轮 1/1 通过 16.18 秒/20:49:28。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态入口 PLATFORM_HEALTH，模型调用 0。

5 自有 Java（3 生产修改、2 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `993df24abe67714d43d5e22ac0582da3f96fcc0a9a15439a385df07cc9c5db07`，证据 `evidence/dashboard-shortcuts-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对商品重建/清理/修复剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
