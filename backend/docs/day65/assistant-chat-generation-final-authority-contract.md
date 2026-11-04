# 普通聊天生成认领写后当前授权

2026-11-02，延续助手消息追加与导购生成认领口径。普通 `POST /assistant/chat/stream`（无 `guideTurn`）对登录顾客原先在追加消息后仅凭 JWT 归属把待助手消息从 PENDING 转为 STREAMING 并启动模型工人，状态转换与工人启动不再核当前 DB 会话管理权限。本项把普通生成认领改为独立 REQUIRES_NEW/READ_COMMITTED/十秒写事务，并以同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 在会话锁定与状态转换前后复核：写后撤权 403 且助手消息仍 PENDING，不启动模型工人。恢复后走内部 `claimOrdinaryGeneration`，不启动模型生成。游客 cookie 认领保持原归属校验，不套顾客当前授权。不触待批 Embedding。售后仍属 P1。导购 `guideTurn` 认领与商品索引清理本项不扩。

## 行为

既有普通聊天流保留本人或游客将 PENDING 助手消息转为 STREAMING 后再启动工人，且不是删除授权。登录顾客路径在真实 `findOwnedActiveSessionForUpdate` 后再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`，再转换状态。撤权或身份改变 403 且不写入。缺失会话再核，撤权 403 非 404。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法会话号或消息号 400。

新复核只缩小登录顾客普通生成认领写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十一项：缺失主体在写入前拒绝；伪造会话管理授权在写入前拒绝；actor 与归属用户不一致拒绝；仍授权认领成功；游客认领不查当前顾客授权；写后撤权 403 且不转换状态；写后身份改变 403；缺失后再撤权 403 非 404；仍授权缺失 404；非法 `NOT-AN-ID` 会话号或消息号 400 且在授权前；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有追加/导购认领路径保持。

新增 IT。仓储 spy 在 `findOwnedActiveSessionForUpdate` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销。内部 claimOrdinaryGeneration 应 403，且助手消息仍 PENDING；恢复权限后认领且状态 STREAMING。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/消息号 400。HTTP 只用于登录/建会话与 GET 确认，不启动模型。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

本并行窗口为避免与清理 later-style 窗口抢 `target/`，未跑全量单测。切片 `mvn -f backend/smart-mall-app/pom.xml -Dtest=AssistantChatGenerationAuthorityServiceTests,RagChatStreamServiceTests test` 20/2 类通过，0.684 秒/20:16:03，零失败/错误/跳过；新增十二 unit（十一认领分类 + 一流服务拒工人）。`AssistantChatGenerationAuthorityHttpIT` 首轮 1/1 通过 16.97 秒/20:16:26。新行程 15 次=2 登录+13 应用。写后独立撤权 403 且助手仍 PENDING；恢复后认领且 STREAMING。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/消息号 400 保持。终态 sessionId `01M6E30WQFYR2NSGD7611BE2HP`、writeAfterRevocation true，模型调用 0。

5 自有 Java（2 生产修改、3 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `3458b55c6756b805d5ca46d5c00f586e191663c7d3cb0d940aa9b5d4a863e621`，证据 `evidence/assistant-chat-generation-final-authority-*20261102.json`。未改计划/矩阵/公共 API/追踪，以免与清理窗口抢写。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding。
