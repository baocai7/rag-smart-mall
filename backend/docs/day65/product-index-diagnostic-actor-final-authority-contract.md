# 商品索引诊断读后的当前授权（actor 角色撤销）

2026-11-02，延续商品索引诊断既有读后围栏。GET `/api/v1/admin/catalog/products/{productId}/index-diagnostic` 原先已在 `lastIncrementalSuccessAt` 后再核同一 actor 当前 DB `catalog:manage` 与 `index-job:manage`，快照服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销的后期风格 HTTP 围栏（既有诊断 HTTP 仍全局剥离角色权限）。本项补该围栏，并把快照读隔离从 REPEATABLE_READ 改为 READ_COMMITTED，使已提交的 actor `sys_user_role` 删除对同事务复核可见。事务无法开启时仍 503；读后撤权 403 且不返回诊断。非法查询 400。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改清理/修复/重建语义。既有全局权限剥离 HTTP IT 保持。

## 行为

既有 GET 保留诊断快照。路径与查询先规范化，非法字段或额外查询 400。独立短读事务先核当前 actor，真实商品/投影/路由/`lastIncremental` 后再核同一 actor 当前 DB 活跃用户 + 活跃 PRODUCT_OPERATOR/PLATFORM_ADMIN 角色上的 `catalog:manage` 与 `index-job:manage` COUNT DISTINCT=2。撤权或身份改变 403 且不返回诊断。依赖错误 503。JWT 未认证 401。成功 200。缺失商品撤权时 403 非 404。

新复核只收紧读后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权与读后复核；本项新增 `load` 事务注解为 `REQUIRES_NEW` 读 READ_COMMITTED。单元本身不证明数据库隔离。生产隔离从 REPEATABLE_READ 改为 READ_COMMITTED。既有全局权限剥离 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `lastIncrementalSuccessAt` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `catalog:manage`/`index-job:manage`）。因 `JdbcProductIndexDiagnosticRepository` 为 MANDATORY，spy 必须包在 TransactionTemplate 内。请求应 403 且不返回诊断；恢复权限后诊断 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。Elasticsearch 观察在 IT 中打桩。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2904/295 类通过，26.778 秒/21:14:54，零失败/错误/跳过；新增一 unit 事务注解。`ProductIndexDiagnosticFinalAuthorityHttpIT` 首轮 1/1 通过 17.06 秒/21:14:15。新行程 11 次=2 登录+9 应用。读后独立撤权 403 且不返回诊断；恢复后 200。终态 userId 998711、productId 998711001、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产隔离改动、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `de3976d3b297656814a2e3400b6a39521e166449c232ef8fa600b238636cd8a1`，证据 `evidence/product-index-diagnostic-actor-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
