# 履约物流事件写后的当前授权

2026-11-02，延续履约物流事件缺失查找口径。POST `/api/v1/admin/fulfillment/shipments/{shipmentId}/events` 原先已在事件写入后再核同一 actor 当前 DB `fulfillment:manage`，但商城写事务未声明独立 `REQUIRES_NEW`，也缺少写后独立提交撤权的 HTTP 围栏。Mock 物流 `appendFromMockLogistics` 已独立 REQUIRES_NEW，本项不改其语义。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，事务无法开启时 503；写后撤权 403 且同事务回滚事件。非法 shipmentId 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改认领/发货路径语义。缺失查找 403 非 404 保持既有口径。

## 行为

既有 POST 保留已认领发货单追加商城物流事件。路径 ID 与事件字段先规范化，非法字段 400。独立短事务在真实 `insertShipmentEvent` 后，再核同一 actor 当前 DB 活跃用户 + 活跃角色上的 `fulfillment:manage` 及目标仓。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 权限不符仍 403。匿名 401。新建成功 201。重复回放 200。

新复核只缩小事件写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权、仓范围、重复回放；本项新增商城 `append` 事务注解为 `REQUIRES_NEW`。单元本身不证明数据库隔离。既有缺失查找 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `insertShipmentEvent` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `fulfillment:manage`）。请求应 403 且事件行数仍 0；恢复权限后新建 201。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 shipmentId 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2869/295 类通过，25.244 秒/18:40:33，零失败/错误/跳过；新增一 unit 事务注解。`ShipmentEventFinalAuthorityHttpIT` 首轮 1/1 通过 16.31 秒/18:40:01。新行程 11 次=2 登录+9 应用。写后独立撤权 403 且事件行数 0；恢复后新建 201。终态 userId 998381、orderId 998381100、warehouseId 998381050、shipmentId 998381400、eventId 2117205079446872066、eventType TRANSIT、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `01982b07bed3d3044b5fa912a6d105261e44fdb19aaeb664d0209c3af1ee5dc6`，证据 `evidence/shipment-event-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
