# 助手会话删除写后当前授权

2026-11-02，延续助手会话认领口径。DELETE `/api/v1/assistant/sessions/{sessionId}` 对登录顾客原先仅凭 JWT 解析出的会话归属做软删，写入后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核：写后撤权 403 且删除回滚，会话仍为 ACTIVE。游客 cookie 删除保持原归属校验，不套顾客当前授权。安全匹配仍 permitAll，以免游客删除被 JWT 挡住。不触待批 Embedding。售后仍属 P1。其它 RAG 读/反馈/追加本项不扩。

## 行为

既有 DELETE 保留本人或游客归属软删，且不是删除授权码。登录顾客路径在真实 `softDeleteOwnedSession` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且同事务回滚。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法会话号 400。仍授权的缺失会话 404。成功响应 `Cache-Control: no-store`。

新复核只缩小登录顾客删除写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在删除前拒绝；伪造会话管理授权在删除前拒绝；actor 与归属用户不一致拒绝；仍授权删除成功；游客删除不查当前顾客授权；删除后撤权 403；删除后身份改变 403；缺失后再核，撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有认领路径保持。

新增真实 HTTP IT。仓储 spy 在 `softDeleteOwnedSession` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403，且会话 `status` 仍为 ACTIVE；恢复权限后删除 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2693/279 类通过，29.453 秒/15:52:38，零失败/错误/跳过；新增十一 unit。`AssistantSessionDeleteAuthorityHttpIT` 首轮 1/1 通过 18.53 秒/15:52:04。新行程 13 次 HTTP=2 登录+11 应用。写后独立撤权 403 且会话仍为 ACTIVE；恢复后删除 200，status=DELETED。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400 保持。终态 sessionId `01M6DKWTENDPEPJ7GT9F95GEN5`、writeAfterRevocation true，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `5571f64ca184b82558f20675b3be649d3b2292c905c6c8f2fba36b67f2303351`，证据 `evidence/assistant-session-delete-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；其它 RAG 归属写/读或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
