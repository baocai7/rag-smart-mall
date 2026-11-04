# 商品索引清理候选预览读后的当前授权（actor 角色撤销）

2026-11-02，延续商品索引清理候选预览既有列表读后围栏。GET `/api/v1/admin/catalog/index-cleanup-candidates` 原先已在快照 `load` 后再核同一 actor 当前 DB `maintenance:manage`，也已有确认阶段 later-style 围栏，但 `load` 事务为 REPEATABLE_READ，读后独立提交 actor 角色撤销会被同一事务快照挡住；既有预览 HTTP 仍全局剥离角色权限。本项把 `load` 改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务，补读后 actor 角色撤销后期风格 HTTP 围栏；撤权 403 且不返回页，事务无法开启 503。非法查询 400。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改确认/领取/取消/恢复/对账语义。既有全局权限剥离 HTTP IT 与确认 later-style HTTP IT 保持。`loadTarget`/`currentActor` 仍 REPEATABLE_READ。

## 行为

既有 GET 保留已知任务目标的有界预览，预览本身不能删除索引。查询字段先规范化，非法字段或额外查询 400。独立短读事务先核当前 actor，真实 `list` 后再核同一 actor 当前 DB 活跃用户 + 活跃 PLATFORM_ADMIN 角色上的 `maintenance:manage`。撤权或身份改变 403 且不返回页。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只收紧列表加载围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖加载前后授权；本项新增 `load` 事务注解为 `REQUIRES_NEW` 只读 READ_COMMITTED。单元本身不证明数据库隔离。既有全局权限剥离 HTTP IT 与确认 later-style HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `list` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `maintenance:manage`）。因 `JdbcProductRebuildRepository` 为 MANDATORY，spy 必须包在 TransactionTemplate 内。请求应 403 且不返回页；恢复权限后预览 200 且 itemCount 1。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。ES 库存观察打桩。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2891/295 类通过，33.341 秒/20:11:26，零失败/错误/跳过；新增一 unit 事务注解。`ProductCleanupPreviewFinalAuthorityHttpIT` 首轮 1/1 通过 19.18 秒/20:10:42。新行程 11 次=2 登录+9 应用。读后独立撤权 403；恢复后 200 且 itemCount 1。终态 userId 998581、sourceJobId 998581000、itemCount 1、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `bb9a01faad7d54a8664d57cf53920f031d43ebbede7da432796ab82b2bd6045b`，证据 `evidence/product-cleanup-preview-actor-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
