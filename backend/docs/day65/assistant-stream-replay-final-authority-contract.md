# 助手流回放读当前授权

2026-11-02，延续助手会话创建口径。GET `/api/v1/assistant/chat/stream/{traceId}/replay` 对登录顾客原先仅凭 JWT 解析出的流归属回放，查找后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核：读后撤权 403。游客 cookie 回放保持原归属校验，不套顾客当前授权。空 Redis 回放窗口仍为 200 SSE。安全匹配仍 permitAll；控制器回放方法保持三参数，不补 `HttpServletResponse`/`Cache-Control: no-store`。不触待批 Embedding。售后仍属 P1。导购状态/提案/聊天 POST 本项不扩。

## 行为

既有 GET 回放保留本人或游客归属助手流且不是删除授权。登录顾客路径在真实 `findOwnedAssistantStream` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且不返回事件。缺失流再核，撤权 403 非 404。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法 traceId `NOT-AN-ID` 400。空 Redis 回放仍 200。

新复核只缩小登录顾客流回放读窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在查找前拒绝；伪造会话管理授权在查找前拒绝；actor 与归属用户不一致拒绝；仍授权回放成功；游客回放不查当前顾客授权；读后撤权 403；读后身份改变 403；缺失后再撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有创建/反馈路径保持。

新增真实 HTTP IT。仓储 spy 在 `findOwnedAssistantStream` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403；恢复权限后回放 200 SSE。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 traceId 400。成功回放仅在 200 时发送 `Accept: text/event-stream`，避免 SSE 内容协商把 JSON 错误落到 `/error` denyAll 成 403。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2743/284 类通过，32.834 秒/16:20:44，零失败/错误/跳过；新增十一 unit。`AssistantStreamReplayAuthorityHttpIT` 首轮 1/1 通过 18.94 秒/16:20:02。新行程 13 次 HTTP=2 登录+11 应用。读后独立撤权 403；恢复后回放 200。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 traceId 400 保持。终态 sessionId `01M6DNG04R23BDDDS4B24NH037`、traceId `01M6STRM000000000000000001`、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `8e75078235d7ecee976a91e63bd4b1c6ac35021197d24b2ac924bddc0c0ade10`，证据 `evidence/assistant-stream-replay-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；导购状态/提案或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
