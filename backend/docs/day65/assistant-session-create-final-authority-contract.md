# 助手会话创建写后当前授权

2026-11-02，延续助手反馈口径。POST `/api/v1/assistant/sessions` 对登录顾客原先仅凭 JWT 解析出的归属创建会话，写入后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核：写后撤权 403 且创建回滚。游客创建保持 cookie 签发与归属写入，不套顾客当前授权。安全匹配仍 permitAll。成功 201 补 `Cache-Control: no-store`。不触待批 Embedding。售后仍属 P1。流读本项不扩。

## 行为

既有 POST 创建保留游客或登录顾客新开会话，且不是删除授权。登录顾客路径在真实 `createSession` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且同事务回滚。依赖错误 503。平台管理员无 CUSTOMER 角色 403。非法 productId 400。匿名游客仍 201。成功响应 `Cache-Control: no-store`。

新复核只缩小登录顾客创建写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增九项：缺失主体在写入前拒绝；伪造会话管理授权在写入前拒绝；actor 与归属用户不一致拒绝；仍授权创建成功；游客创建不查当前顾客授权；写后撤权 403；写后身份改变 403；非法 productId 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有反馈路径保持。

新增真实 HTTP IT。仓储 spy 在 `createSession` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403，且该顾客会话计数仍为 0；恢复权限后创建 201。保留匿名游客 201、错误角色 403、暖 JWT 403、池满 503、非法 productId 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2732/283 类通过，31.180 秒/16:11:40，零失败/错误/跳过；新增九 unit。`AssistantSessionCreateAuthorityHttpIT` 首轮 1/1 通过 17.56 秒/16:11:03。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且 ownedCount 0；恢复后创建 201，ownedCount 1。匿名 201、错误角色 403、暖 JWT 403、池满 503、非法 productId 400 保持。终态 sessionId `01M6DMZJQM1H8J74XWWS127EM9`、writeAfterRevocation true，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `4aa014659028139e7a7eb3c626b98ad9747db10ebf5ec9becf8a5fe747a25305`，证据 `evidence/assistant-session-create-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；流读或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
