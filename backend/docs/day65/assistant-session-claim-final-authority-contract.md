# 助手会话认领写后当前授权

2026-11-02，延续死代码助手清理口径。POST `/api/v1/assistant/sessions/{sessionId}/claim` 原先仅 JWT `isAuthenticated()`，认领游客会话后不再核当前 DB 会话管理权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核：写后撤权 403 且认领回滚，会话仍为游客。控制器 PreAuthorize 仍保持 `isAuthenticated()`，以免破坏既有仅 JWT 的应用测试。不触待批 Embedding。售后仍属 P1，本项不改售后路径语义。其它 RAG 归属写（列表/删除/反馈/追加）仍走既有 owner 校验，本项不扩。

## 行为

既有 POST 认领保留游客 cookie + 登录主体，且不是删除授权。独立短事务在真实 `claimGuestSession` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 未登录仍 401。平台管理员无 CUSTOMER 角色 403。非法会话号 400。仍授权的缺失会话 404。响应 `Cache-Control: no-store`。

新复核只缩小认领写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十项：缺失主体在认领前拒绝；伪造会话管理授权在认领前拒绝；actor 与认领用户不一致拒绝；仍授权认领成功；认领后撤权 403；认领后身份改变 403；缺失后再核，撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有会话创建/列表/消息路径保持。

新增真实 HTTP IT。仓储 spy 在 `claimGuestSession` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 CUSTOMER 或 `ai-session:manage-own`）。请求应 403，且 `ai_chat_session.user_id` 仍为空；恢复权限后认领 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400。认领请求携带游客 `rag_guest_key` cookie。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2682/278 类通过，27.128 秒/15:47:08，零失败/错误/跳过；新增十 unit。`AssistantSessionClaimAuthorityHttpIT` 首轮 1/1 通过 16.63 秒/15:46:30。新行程 13 次 HTTP=2 登录+11 应用。写后独立撤权 403 且会话仍为游客；恢复后认领 200，user_id=998051。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400 保持。终态 sessionId `01M6DKJK8ME2T0Z1F369V3B6X8`、writeAfterRevocation true，模型调用 0。

7 自有 Java（4 生产修改、3 测试）、当前 32 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `df1823aae99b939430ed09dacfcf1bd8b1a2007e6bd08baa6e456171d080a83c`，证据 `evidence/assistant-session-claim-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；其它 RAG 归属写或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
