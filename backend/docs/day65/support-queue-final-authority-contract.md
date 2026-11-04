# 客服队列读后的当前授权

2026-11-02，延续客服只读咨询队列当前授权口径。GET `/api/v1/admin/cs/conversations` 原先已在 `findPage` 前后核同一 actor 当前 DB `cs-conversation:read`，但只读事务未声明独立 `REQUIRES_NEW`，也缺少读后独立提交撤权的 HTTP 围栏。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，事务无法开启时 503；读后撤权 403 且不返回队列页。非法 intent 等筛选 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。

## 行为

既有 GET 保留脱敏结构化会话摘要分页。筛选与分页先规范化，非法字段 400。独立短事务在真实 `findPage` 后，再核同一 actor 当前 DB 活跃用户 + 活跃角色上的 `cs-conversation:read`。撤权或身份改变 403 且不返回行。依赖错误 503。JWT 权限不符仍 403。匿名 401。响应 `Cache-Control: no-store`。`findPage` 自身数据库失败仍按原全局处理泄漏，不改造成 503。

新复核只缩小队列读窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖缺失主体、伪造授权、读后撤权、授权库失败、空页再核、非法参数先校验；本项加强事务注解为 `REQUIRES_NEW`。单元本身不证明数据库隔离。

新增真实 HTTP IT。仓储 spy 在 `findPage` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `cs-conversation:read`）。请求应 403；恢复权限后列表 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 intent 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2864/295 类通过，26.659 秒/18:12:11，零失败/错误/跳过；既有事务注解加强 REQUIRES_NEW。`SupportQueueFinalAuthorityHttpIT` 首轮 1/1 通过 16.49 秒/18:11:32。新行程 11 次=2 登录+9 应用。读后独立撤权 403；恢复后列表 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 intent 400 保持。终态 userId 998321、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `355ce521ea980b87c7d9fb8611d280b7e13d2a750458f51f4cc9e03a3abb3c12`，证据 `evidence/support-queue-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
