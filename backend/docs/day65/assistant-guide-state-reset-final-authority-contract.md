# 导购状态重置写后当前授权

2026-11-02，延续导购状态写口径。POST `/api/v1/assistant/sessions/{sessionId}/guide-state/reset` 对登录顾客原先仅凭 JWT 解析出的会话归属写 Redis 空槽围栏，写入后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 在会话锁定与 `compareAndSet` 前后复核：写后撤权 403 且 Redis 不落。游客 cookie 重置保持原归属校验，不套顾客当前授权。安全匹配仍 permitAll。成功响应已有 `Cache-Control: no-store`。不触待批 Embedding。售后仍属 P1。提案本项不扩。

## 行为

既有 POST 重置保留本人或游客空槽围栏且不是删除授权。登录顾客路径在真实 `findOwnedActiveSessionForUpdate` 与 Redis 当前修订读后、以及 `compareAndSet` 后再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且不写入 Redis。缺失会话再核，撤权 403 非 404。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法会话号或 expectedRevision 400。

新复核只缩小登录顾客导购重置写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在写入前拒绝；伪造会话管理授权在写入前拒绝；actor 与归属用户不一致拒绝；仍授权重置成功；游客重置不查当前顾客授权；写后撤权 403 且不调用 compareAndSet；写后身份改变 403；缺失后再撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有 GET/PUT 路径保持。

新增真实 HTTP IT。仓储 spy 在 `findOwnedActiveSessionForUpdate` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403，且 GET 仍 `initialized=false`；恢复权限后重置 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/修订 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2776/287 类通过，28.325 秒/16:37:06，零失败/错误/跳过；新增十一 unit。`AssistantGuideStateResetAuthorityHttpIT` 首轮 1/1 通过 17.85 秒/16:36:27。新行程 15 次 HTTP=2 登录+13 应用。写后独立撤权 403 且 Redis 未写入；恢复后重置 200。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/修订 400 保持。终态 sessionId `01M6DPE5Y98QZT46MTKNBZY0GN`、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `fdd3f8757c128c8f1077aef99530bc167f2a7ddcbf90ff35eeb200f53b38c559`，证据 `evidence/assistant-guide-state-reset-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；提案或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
