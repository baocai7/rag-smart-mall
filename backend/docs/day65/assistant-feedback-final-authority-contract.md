# 助手反馈写后当前授权

2026-11-02，延续助手会话消息读口径。POST `/api/v1/assistant/feedback` 对登录顾客原先仅凭 JWT 解析出的消息归属写反馈，写入后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核：写后撤权 403 且反馈回滚。游客 cookie 反馈保持原归属校验，不套顾客当前授权。安全匹配仍 permitAll。不触待批 Embedding。售后仍属 P1。其它 RAG 追加/创建本项不扩。

## 行为

既有 POST 反馈保留本人或游客对已完成助手消息的评分，且不是删除授权。登录顾客路径在真实 `saveOwnedFeedback` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且同事务回滚。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法 messageId 400。仍授权的缺失消息 404。成功响应 `Cache-Control: no-store`。

新复核只缩小登录顾客反馈写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在写入前拒绝；伪造会话管理授权在写入前拒绝；actor 与归属用户不一致拒绝；仍授权写入成功；游客反馈不查当前顾客授权；写后撤权 403；写后身份改变 403；缺失后再核，撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有消息读路径保持。

新增真实 HTTP IT。仓储 spy 在 `saveOwnedFeedback` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403，且反馈行仍为 0；恢复权限后写入 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 messageId 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2723/282 类通过，30.105 秒/16:06:59，零失败/错误/跳过；新增十一 unit。`AssistantFeedbackAuthorityHttpIT` 首轮 1/1 通过 16.77 秒/16:06:22。新行程 13 次 HTTP=2 登录+11 应用。写后独立撤权 403 且反馈行 0；恢复后写入 200，行数 1。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 messageId 400 保持。终态 sessionId `01M6DMPZZNK3WTFEXX6K5TSTPJ`、messageId `01M6FEED000000000000000001`、writeAfterRevocation true，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `94abfb95cc4075cfe7ff202288d369f57c69c623f5a86cc641e5ab6629c8b6d2`，证据 `evidence/assistant-feedback-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；其它 RAG 创建/流读或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
