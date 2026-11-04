# 用户角色替换缺失当前授权

2026-11-02，延续履约缺失运单口径。PUT `/api/v1/admin/users/{userId}/roles` 原先仅 JWT `rbac:manage`，空 `lockUser` 直接 404。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务，并以同 actor 当前 DB `rbac:manage` 复核：空用户撤权 403 非 404。字段仍先规范化。写后复核保持。不触待批 Embedding。本项不改角色矩阵种子或其它管理写路径语义。

## 行为

既有 PUT 保留用户角色替换且不是删除授权。userId 与 roleCodes 先规范化：非法字段 400，且不访问仓储/授权。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `rbac:manage` 通过后，真实 `lockUser` 为空再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失用户 404。JWT 角色不符仍 403。末位平台管理员保护与会话吊销保持。

新复核只缩小角色替换缺失用户窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增八项：缺失主体在查找前拒绝；伪造权限在查找前拒绝；空 roleCodes 在授权前拒绝；仍授权缺失 404；缺失后撤权 403 非 404；缺失后身份改变 403 非 404；actor 不符在查找前拒绝；成功替换写后复核并失效缓存。检查异常分类。单元本身不证明数据库隔离。既有 AdminRoleManagementIT 保持。

新增真实 HTTP IT。仓储 spy 在 `lockUser` 后由另线程独立连接提交合成 actor 角色撤销。请求应 403 非 404；恢复权限后缺失仍 404，存在目标替换 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2472/255 类通过，26.091 秒/11:15:16，零失败/错误/跳过；新增八 unit。`UserRoleReplaceMissingAuthorityHttpIT` 首轮通过（修齐后）1/1 12.13 秒/11:14:41。新行程 12 次 HTTP=2 登录+10 应用。缺失用户后独立撤权 403；恢复后缺失 404、目标替换 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 missingUserId 997831004、targetUserId 997833、authorizedMissing NOT_FOUND，模型调用 0。

5 自有 Java（2 生产修改、3 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `4dcb9b116ed13017f4ebd10ac3221e745df411274240d28829179e65b99f8d49`，证据 `evidence/user-role-replace-missing-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
