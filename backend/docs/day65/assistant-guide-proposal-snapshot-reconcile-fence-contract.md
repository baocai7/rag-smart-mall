# 导购提案预检投影围栏

2026-11-02，延续导购提案预检当前授权口径。登录顾客 POST `/assistant/sessions/{sessionId}/guide-proposals` 的 snapshot/check 原先在会话锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 受理写入 Redis。本项把同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核挪到 `reconcile` 之前：预检撤权 403 且投影仍 PENDING、Redis 不落、不签发提案。恢复后先内部 project 再 MERGE「仅看有货」，不启动模型。游客 cookie 预检保持原归属校验，不套该围栏。管理员非归属保持 404。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。未写入确认只用 SQL PENDING 与消息读。

## 行为

既有导购提案预检保留本人或游客锁定当前修订。登录顾客路径在真实 `findOwnedActiveSessionForUpdate` 后再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`，再 `reconcile`。撤权或身份改变 403 且不写入 Redis。缺失会话仍 404。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色保持 404。非法会话号或修订 400。显式 MERGE「仅看有货」不调模型。

新复核只缩小登录顾客预检投影窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有十一项加强：缺失主体、伪造授权、actor 不一致、预检后撤权、预检后身份改变、缺失会话、非法号、授权库失败路径均 `never reconcile`；仍授权预检成功且 `reconcile` 一次。单元本身不证明数据库隔离。

新增 IT。仓储 spy 在 `findOwnedActiveSessionForUpdate` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销。POST 应 403，投影仍 PENDING、无提案键；恢复权限后内部 project 再 MERGE 200。保留匿名 401、错误角色 404、暖 JWT 403、池满 503、缺失 404、非法会话号/修订 400。HTTP 只用于登录/建会话/PUT 种子与 GET 确认，不启动模型。GET 导购状态会 reconcile，故撤权后未写入确认走消息读与 SQL PENDING。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2864/295 类通过，24.924 秒/17:45:07，零失败/错误/跳过；既有十一 unit 加强 never reconcile。`AssistantGuideProposalSnapshotReconcileFenceHttpIT` 首轮 1/1 通过 16.68 秒/17:44:34。新行程 20 次=2 登录+18 应用。写后独立撤权 403 且投影仍 PENDING、无提案键；恢复后投影 APPLIED 且 MERGE REVIEW_REQUIRED。匿名 401、错误角色 404、暖 JWT 403、池满 503、缺失 404、非法会话号/修订 400 保持。终态 sessionId `01M6DTAWAVPJ7HWV6TJS5GDD08`、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `a3e6d1943ac06d2c8550306c474c5dfd986cd2b554dd70872f9c52e82705dc76`，证据 `evidence/assistant-guide-proposal-snapshot-reconcile-fence-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
