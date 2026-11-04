# 导购回合受理投影围栏

2026-11-02，延续导购回合受理当前授权口径。登录顾客内部 `GuideTurnTransactionService.prepare` 原先在会话锁定之后先 `reconcile` 再核当前 DB 会话管理权限，二次受理撤权仍可能把已有 PENDING 写入 Redis。本项把同 actor 当前 DB 活跃 CUSTOMER + `ai-session:manage-own` 复核挪到 `reconcile` 之前：二次受理撤权 403 且首笔投影仍 PENDING、Redis 不 apply。恢复后先内部 project 再受理，不启动模型。游客 cookie 受理保持原归属校验，不套该围栏。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。未写入确认只用 SQL PENDING 与消息读。

## 行为

既有导购回合受理保留本人或游客写消息与 PENDING 受理行。登录顾客路径在真实 `findOwnedActiveSessionForUpdate` 后再核同一 actor 当前 DB 活跃用户 + 活跃 CUSTOMER 角色上的 `ai-session:manage-own`，再 `reconcile`，再 admit。撤权或身份改变 403 且不写入 Redis。缺失会话再核，撤权 403 非 404。依赖错误 503。无归属 401。平台管理员无 CUSTOMER 角色 403。非法会话号或消息 400。

新复核只缩小登录顾客受理投影窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有十一项加强：缺失主体、伪造授权、actor 不一致、受理后撤权、受理后身份改变、缺失后再撤权、非法号、授权库失败路径均 `never reconcile`；仍授权受理成功且 `reconcile` 一次。单元本身不证明数据库隔离。

新增 IT。先内部受理一笔 PENDING，仓储 spy 在二次 `findOwnedActiveSessionForUpdate` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销。二次受理应 403，首笔投影仍 PENDING；恢复权限后内部 project 再受理，投影 APPLIED 且消息 4。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/消息 400。HTTP 只用于登录/建会话/PUT 种子与 GET 确认，受理本身走服务调用以免启动模型。GET 导购状态会 reconcile，故撤权后未写入确认走消息读与 SQL PENDING。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2864/295 类通过，25.745 秒/18:06:22，零失败/错误/跳过；既有十一 unit 加强 never reconcile。`AssistantGuideTurnPrepareReconcileFenceHttpIT` 首轮 1/1 通过 16.93 秒/18:05:49。新行程 20 次=2 登录+18 应用。二次受理独立撤权 403 且首笔投影仍 PENDING；恢复后投影 APPLIED 且消息 4。匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法会话号/消息 400 保持。终态 sessionId `01M6DVHSJ9RDGQGYTRRCNTDSGB`、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `1dd03e6e1f25df8569dfdb12b268b1f81386077477cc06ed73e406635a7c613c`，证据 `evidence/assistant-guide-turn-prepare-reconcile-fence-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
