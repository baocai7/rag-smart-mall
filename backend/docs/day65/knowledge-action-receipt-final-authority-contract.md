# 知识动作回执读后的当前授权

2026-11-02，延续知识动作回执缺失查找口径。POST `/api/v1/admin/knowledge/versions/{versionId}/{operation}/result` 原先已在 `observe` 后再核同一 actor 当前 DB `knowledge:manage`（PLATFORM_ADMIN 或 PRODUCT_OPERATOR），服务层事务为 NEVER，但仓储读事务为 NEVER，也缺少读后独立提交撤权的后期风格 HTTP 围栏。本项补该围栏，事务无法开启时仍 503；读后撤权 403 且不返回观察结果。非法 expectedSourceVersion 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改发布/停用/来源 CRUD 语义。缺失查找 403 非 404 保持既有口径。

## 行为

既有 POST 保留核对本 actor 原始确认动作是否已提交，不执行该动作。路径 ID 与确认体先规范化，非法字段 400。独立只读短事务在真实版本查找后，再核同一 actor 当前 DB 活跃用户 + 活跃 PLATFORM_ADMIN/PRODUCT_OPERATOR 角色上的 `knowledge:manage`。撤权或身份改变 403 且不返回观察。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只收紧读后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权与缺失查找；本项新增仓储 `observe` 事务注解为 `REQUIRES_NEW` 只读。单元本身不证明数据库隔离。既有缺失查找 HTTP IT 保持。

新增真实 HTTP IT。仓储 JDBC spy 在版本查找后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `knowledge:manage`）。请求应 403；恢复权限后回执 200 且 UNCONFIRMED。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法确认体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2876/295 类通过，25.476 秒/19:13:34，零失败/错误/跳过；新增一 unit 事务注解。`KnowledgeActionReceiptFinalAuthorityHttpIT` 首轮 1/1 通过 16.41 秒/19:13:01。新行程 11 次=2 登录+9 应用。读后独立撤权 403；恢复后 200 且 UNCONFIRMED。终态 userId 998451、sourceId 998451100、versionId 998451200、observation UNCONFIRMED、observedVersionStatus ACTIVE、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `461bb25a720a70b5e8ab27330be81135e72578c9787fb09f00aac29b29d91413`，证据 `evidence/knowledge-action-receipt-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
