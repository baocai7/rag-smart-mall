# 库存调整写后的当前授权

2026-11-02，延续库存调整缺失查找口径。POST `/api/v1/admin/inventory/{inventoryId}/adjustments` 原先已在调整写入后再核同一 actor 当前 DB `inventory:manage`，写事务使用 TransactionTemplate / READ_COMMITTED / 五秒超时，但传播为默认 REQUIRED，也缺少写后独立提交撤权的 HTTP 围栏。本项改为独立 REQUIRES_NEW，事务无法开启时 503；写后撤权 403 且同事务回滚在手数量与 ADJUST 台账。非法 inventoryId 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改仓列表/库存列表/台账读路径语义。缺失查找 403 非 404 保持既有口径。

## 行为

既有 POST 保留库存在手调整。路径 ID 与 delta/version/reason/幂等键先规范化，非法字段 400。独立短事务在真实 `insertAdjustment` 后，再核同一 actor 当前 DB 活跃用户 + 活跃角色上的 `inventory:manage` 及目标仓。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只缩小调整写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权与缺失查找；本项新增 TransactionTemplate 传播为 `REQUIRES_NEW`。单元本身不证明数据库隔离。既有缺失查找 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `insertAdjustment` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `inventory:manage`）。请求应 403 且在手仍 10、ADJUST 行数 0；恢复权限后调整 200 且 afterOnHand=11。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 inventoryId 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2871/295 类通过，25.767 秒/18:50:48，零失败/错误/跳过；新增一 unit 事务传播。`InventoryAdjustmentFinalAuthorityHttpIT` 首轮 1/1 通过 16.45 秒/18:50:14。新行程 11 次=2 登录+9 应用。写后独立撤权 403 且在手仍 10；恢复后调整 200 且 afterOnHand 11。终态 userId 998401、warehouseId 998401050、inventoryId 998401070、ledgerId 2117207650878156801、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `b4472693aa109c36ee3057d5aabbe72ae854bc1c2b81555f238db71100119ac2`，证据 `evidence/inventory-adjustment-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
