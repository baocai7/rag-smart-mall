# 导购回合受理写后当前授权

2026-11-02，延续导购状态内部推进口径。POST `/assistant/chat/stream` 带 `guideTurn` 的 SQL 受理（`GuideTurnTransactionService.prepare` / `prepareChat`）对登录顾客原先仅凭 JWT 解析出的会话归属写入用户消息、待助手消息与受理行，写入后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 在会话锁定与消息/受理写入前后复核：写后撤权 403 且消息与受理行不落。恢复后走内部 `prepare`，不启动模型生成。游客 cookie 受理保持原归属校验，不套顾客当前授权。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。

## 行为

既有导购回合受理保留本人或游客写入用户消息、待助手消息与 PENDING 受理行，且不是删除授权。登录顾客路径在真实 `findOwnedActiveSessionForUpdate` 后再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`，再追加消息并插入受理。撤权或身份改变 403 且不写入。缺失会话再核，撤权 403 非 404。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法会话号或空消息 400。

新复核只缩小登录顾客导购回合 SQL 受理写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在写入前拒绝；伪造会话管理授权在写入前拒绝；actor 与归属用户不一致拒绝；仍授权受理成功；游客受理不查当前顾客授权；写后撤权 403 且不追加消息；写后身份改变 403；缺失后再撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 或空消息 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有内部推进与提案路径保持。

新增 IT。仓储 spy 在 `findOwnedActiveSessionForUpdate` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销。HTTP POST 带 `guideTurn` 应 403，且消息数为 0；恢复权限后内部 prepare 写入两条消息。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/消息 400。HTTP 错误路径不发送 `Accept: text/event-stream`。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2831/292 类通过，27.368 秒/17:12:55，零失败/错误/跳过；新增十一 unit。`AssistantGuideTurnPrepareAuthorityHttpIT` 首轮 1/1 通过 13.29 秒/17:11:18。新行程 17 次=2 登录+15 应用。写后独立撤权 403 且消息仍 0；恢复后受理且消息 2。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/消息 400 保持。终态 sessionId `01M6DRDWHKD0W5M66Y8FP11D25`、writeAfterRevocation true，模型调用 0。

5 自有 Java（1 生产修改、4 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `7688ee14fbfddb71544d9b05b71677399bed74b94e38f03b38995c842d2c3da7`，证据 `evidence/assistant-guide-turn-prepare-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；导购消息追加/模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
