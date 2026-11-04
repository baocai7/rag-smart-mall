# 商品索引清理任务对账写后的当前授权（actor 角色撤销）

2026-11-02，延续商品索引清理任务对账既有写后围栏。POST `/api/v1/admin/catalog/index-cleanups/{taskId}/reconcile` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，对账服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销的后期风格 HTTP 围栏（既有对账 HTTP 仍全局剥离角色权限）。本项补该围栏，事务无法开启时仍 503；写后撤权 403 且同事务回滚，任务仍 REVIEW_REQUIRED。非法查询 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改详情/列表/领取/取消/恢复/受理语义。既有全局权限剥离 HTTP IT 保持。

## 行为

既有 POST 保留原 UUID 缺席确认。路径与请求体先规范化，非法字段或额外查询 400。独立短写事务在真实 `complete`/`audit` 后，再核同一 actor 当前 DB 活跃用户 + 活跃 PLATFORM_ADMIN 角色上的 `maintenance:manage`。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200 COMPLETED/ABSENT_CONFIRMED。缺失任务撤权时 403 非 404。

新复核只收紧写后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权与写后复核；本项新增 `reconcile` 事务注解为 `REQUIRES_NEW` 读写、READ_COMMITTED、十秒。单元本身不证明数据库隔离。生产事务语义保持。既有全局权限剥离 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `audit` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `maintenance:manage`）。请求应 403 且任务仍 REVIEW_REQUIRED；恢复权限后对账 200 COMPLETED/ABSENT_CONFIRMED。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。ES 库存观察打桩为缺席。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2889/295 类通过，32.295 秒/20:04:36，零失败/错误/跳过；新增一 unit 事务注解。`ProductCleanupReconcileFinalAuthorityHttpIT` 首轮 1/1 通过 19.66 秒/20:04:01。新行程 11 次=2 登录+9 应用。写后独立撤权 403 且任务仍 REVIEW_REQUIRED；恢复后 200 COMPLETED/ABSENT_CONFIRMED。终态 userId 998561、taskId 998561001、sourceJobId 998561000、status COMPLETED、outcome ABSENT_CONFIRMED、writeAfterRevocation true，模型调用 0。

3 自有 Java（生产无语义改动、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `d2a2f2b119ca2a5fce058b1c6eca2f173ef7488dce06bd8e5c31e684483afb9e`，证据 `evidence/product-cleanup-reconcile-actor-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
