# Mock 物流事件写后的当前授权

2026-11-02，延续 Mock 物流事件缺失查找口径。POST `/api/v1/admin/fulfillment/shipments/{shipmentId}/mock-events` 原先已独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，并在事件写入后再核同一 actor 当前 DB Mock 物流范围（PLATFORM_ADMIN + `fulfillment:manage`），但缺少写后独立提交撤权的 HTTP 围栏。本项补该围栏，不改生产语义。写后撤权 403 且同事务回滚 MOCK_LOGISTICS 事件。非法 shipmentId 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改商城物流事件/认领/发货路径语义。缺失查找 403 非 404 保持既有口径。

## 行为

既有 POST 保留已认领发货单追加 Mock 物流事件，来源 `MOCK_LOGISTICS`。路径 ID 与事件字段先规范化，非法字段 400。独立短事务在真实 `insertShipmentEvent` 后，再核同一 actor 当前 DB Mock 物流范围及目标仓。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 角色或权限不符仍 403。匿名 401。新建成功 201。重复回放 200。

新复核只收紧写后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖 Mock 入口授权与缺失查找；本项新增 `appendFromMockLogistics` 事务注解为 `REQUIRES_NEW`。单元本身不证明数据库隔离。既有缺失查找 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `insertShipmentEvent` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `fulfillment:manage`）。请求应 403 且事件行数仍 0；恢复权限后新建 201 且 source=`MOCK_LOGISTICS`。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 shipmentId 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2870/295 类通过，25.732 秒/18:45:27，零失败/错误/跳过；新增一 unit 事务注解。`MockShipmentEventFinalAuthorityHttpIT` 首轮 1/1 通过 16.71 秒/18:44:53。新行程 11 次=2 登录+9 应用。写后独立撤权 403 且事件行数 0；恢复后新建 201 且 MOCK_LOGISTICS。终态 userId 998391、orderId 998391100、warehouseId 998391050、shipmentId 998391400、eventId 2117206304011661313、eventType TRANSIT、source MOCK_LOGISTICS、writeAfterRevocation true，模型调用 0。

3 自有 Java（生产无语义改动、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `bbc302b5ad3912b6d08146bed7122c7ffcc783f4a60ef643f6f93bc2934be888`，证据 `evidence/mock-shipment-event-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
