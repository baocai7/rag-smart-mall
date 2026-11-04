# 导购提案签发写后当前授权

2026-11-02，延续导购提案确认口径。POST `/api/v1/assistant/sessions/{sessionId}/guide-proposals` 对登录顾客原先仅凭 JWT 解析出的会话归属签发 Redis 提案，写入后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 在会话锁定与 `issue`/`issueExplicit` 前后复核：写后撤权 403 且 Redis 不落。游客 cookie 签发保持原归属校验，不套顾客当前授权。安全匹配仍 permitAll。成功响应已有 `Cache-Control: no-store`。不触待批 Embedding。售后仍属 P1。check/snapshot 与模型 REPLACE 预览本项不扩。

## 行为

既有 POST 预览签发保留本人或游客待审提案且不是删除授权。登录顾客路径在真实 `findOwnedActiveSessionForUpdate` 与 Redis 读后、以及签发后再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且不写入 Redis。缺失会话再核，撤权 403 非 404。依赖错误 503。无归属 401。平台管理员无会话归属仍 404（check/snapshot 本项未改）。非法会话号或空消息 400。

新复核只缩小登录顾客提案签发写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在写入前拒绝；伪造会话管理授权在写入前拒绝；actor 与归属用户不一致拒绝；仍授权签发成功；游客签发不查当前顾客授权；写后撤权 403 且不调用 issueExplicit；写后身份改变 403；缺失后再撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有确认路径保持。

新增真实 HTTP IT。仓储 spy 在 `findOwnedActiveSessionForUpdate` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403，且 Redis 无提案键；恢复权限后签发 200。保留匿名 401、错误角色 404、暖 JWT 403、池满 503、缺失 404、非法会话号/消息 400。HTTP 用 PUT 空导购状态 + MERGE「仅看有货」显式编辑，不调用模型。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2798/289 类通过，29.358 秒/16:48:03，零失败/错误/跳过；新增十一 unit。`AssistantGuideProposalIssueAuthorityHttpIT` 首轮 1/1 通过 17.53 秒/16:47:22。新行程 17 次 HTTP=2 登录+15 应用。写后独立撤权 403 且 Redis 无提案键；恢复后签发 200。匿名 401、错误角色 404、暖 JWT 403、池满 503、缺失 404、非法会话号/消息 400 保持。终态 sessionId `01M6DQ257Y3YXMCR8GYB1N1PPY`、writeAfterRevocation true，模型调用 0。

4 自有 Java（1 生产修改、3 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `bb8db3169de32f856a6c55cefadf4c5ea4c24eeb4a4dede8ddddd5029003d259`，证据 `evidence/assistant-guide-proposal-issue-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；check/snapshot 或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
