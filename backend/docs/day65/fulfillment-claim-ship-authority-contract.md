# 履约认领与发货：当前数据库授权及事务复核

2026-10-29。本切片修正已存在的认领、发货入口对缓存角色和权限的依赖，保留原业务状态机、库存与接口范围。本文记录实际实现及分阶段验证边界，不表示完整履约、前端或系统 Gate 已通过。

## 接口与源码范围

- `POST /api/v1/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim`：沿用成功 201 及既有 Location。
- `POST /api/v1/admin/fulfillment/shipments/{shipmentId}/ship`：沿用成功 200、承运商、运单号和期望版本请求。

Controller 原有 `fulfillment:manage` 与 `order:read-authorized` 双权限方法检查继续执行；本轮没有新增 URL matcher、工作角色白名单、配置、数据库迁移或独立审批机制。

五份生产源码为：

1. `fulfillment/domain/FulfillmentManagementAccess.java`：当前数据库授权范围端口。
2. `fulfillment/infrastructure/JdbcFulfillmentManagementAccess.java`：当前账户、角色、双权限与全仓身份的 SQL 查询。
3. `fulfillment/application/FulfillmentManagementAuthorization.java`：取得当前范围及写后复核。
4. `fulfillment/application/FulfillmentClaimService.java`：认领前后授权及目标仓复核。
5. `fulfillment/application/FulfillmentShipmentService.java`：发货前后授权及目标仓复核。

既有 `FulfillmentClaimRepository.canAccessWarehouse` 继续查询仓库及用户仓库关系；本轮没有修改该仓库判定 SQL。订单状态变更继续调用已有 `OrderLifecycleService`，没有修改 trade 核心。

## 当前权限与仓库范围

数据库查询只认可当前 `sys_user.status='ACTIVE'` 且 `deleted_at IS NULL` 的账户，并通过当前 `sys_user_role`、`sys_role.status='ACTIVE'`、`sys_role_permission`、`sys_permission` 取得授权。

账户的 ACTIVE 角色权限并集必须同时包含 `fulfillment:manage` 与 `order:read-authorized`。两个权限可以由同一角色或不同角色组合授予；任意自定义 ACTIVE 角色得到明确授权后均可参与该并集，不要求固定 `FULFILLMENT_OPERATOR` 角色，也没有新增管理员专属门槛。JWT 声明或 Redis 暖缓存中的角色、权限不替代本轮数据库判定。

满足双权限后，当前数据库角色中存在 ACTIVE `PLATFORM_ADMIN` 才返回 `allWarehouses=true`。缓存曾有管理员身份、当前数据库只剩普通授权角色时，范围为受分配仓库限制的范围。全仓身份仍要求目标 `mall_warehouse.status='ENABLED'`；非全仓身份还要求当前 `sys_user_warehouse` 对目标仓存在关系。

服务取得的 `WarehouseAccessScope` 包含当前 `userId` 与全仓标志。订单工作人员动作、库存扣减流水中的操作者取该 `userId`，不接受调用者另外传入的操作者或缓存角色推导。

写后 `recheck(admitted)` 再次执行当前身份及数据库权限查询，并要求新的 `userId`、全仓标志与入场范围相同。全仓标志在执行中增加或减少均拒绝本次成功返回；若仍为相同受限范围，另一次目标仓查询负责检查当前分仓关系及仓库启用状态。角色组合变化但最终仍满足双权限、相同范围及目标仓授权，不因角色名称不同而额外拒绝。

## 认领顺序与原业务行为

认领服务保留正整数 ID 校验。业务查询或订单变更前取得当前授权范围，并检查目标仓。其后沿用原 `startPickingByStaff`、已认领组检查、剩余预留明细查询，以及 shipment / shipment-item 写入。

`insertClaim` 完成后、返回 `FulfillmentClaimView` 前，必须重新读取当前授权范围并再次检查目标仓；复核拒绝抛出运行时 `ApiException`。在该服务开启的事务内，先前订单状态、版本、状态记录及认领事实随事务回滚，不留下成功认领。

原先 PAID / PICKING 条件、同订单同仓重复认领 409、无剩余预留的业务拒绝，以及单次订单进入 PICKING 的语义保持。不存在把认领改成可跳过预留库存的管理操作。

## 发货顺序与原业务行为

发货服务保留原请求规范化和版本校验；取得当前数据库范围后才查询 shipment reference，并保留初次目标仓检查。其后沿用订单及 shipment 锁定、PICKING / 版本判定、shipment lines、库存行锁和数量条件。

库存 `on_hand` / `reserved` 扣减、`SHIP_DEDUCT` 流水、订单项 `shipped_qty`、shipment 运单与版本、SHIPPED 物流事件仍在同一服务事务中完成。没有剩余订单预留组时，继续调用原订单 SHIPPED 迁移；仍有其他组时保留原订单状态、版本。

上述写入及可能的订单迁移全部完成后、返回 `FulfillmentShipmentView` 前，执行 `recheck(scope)`，再核对实际 shipment 的目标仓。复核拒绝时向外抛出运行时错误，使当前事务中库存、流水、订单项、shipment、事件及订单变更共同回滚。

保留原条件更新、shipment / inventory 版本冲突、库存数量限制、幂等扣减键和运单约束；`DuplicateKeyException` 在发货服务既有捕获范围内仍转换为 409，不把重复运单或重复库存扣减当成功。没有新发货重放接口，也未放宽订单、shipment 或库存状态机。

## 错误与事务界限

- 无有效当前身份：401 / `ERR-004`。
- 当前账户不可用、缺任一当前权限、入场范围变化或目标仓不再授权：403 / `ERR-003`。
- 当前授权查询的 `DataAccessException`：固定脱敏 503 / `ERR-009`，不降级使用缓存权限。
- 业务 SQL 连接或可恢复依赖故障：沿用全局异常映射的 503 / `ERR-009`，包括既有事务连接不可建立及 SQLSTATE 08 相关回滚异常识别。不是任意 SQL 异常都转换为 503；其他约束、业务及未知错误保留既有处理。
- ID / 请求校验、缺失资源、状态版本冲突和业务规则拒绝分别保留原 400 / 404 / 409 / 422 语义。

认领及发货均声明 `@Transactional(isolation=READ_COMMITTED, timeout=5)`，默认传播为 REQUIRED。正常由代理开启新事务时，末次查询可观察到已提交的权限或仓库变更；没有改成独立授权事务、分布式事务或全局锁。

若调用方已经开启外层事务，REQUIRED 会加入外层事务；隔离级别、超时及实际提交时点可能由该外层事务决定。因此本契约不保证任意外层 REPEATABLE_READ 事务都能按本轮 READ_COMMITTED 时序观察变化，也不把五秒声明当成整个请求的绝对墙钟上限。

末次授权、末次目标仓检查与事务提交之间仍有窗口。当前实现没有锁住所有授权记录直到提交，不声称撤权与业务提交在任意并发时序下线性化，也不保证之后永远保有权限。检查只确定本次观察时点的当前授权，不能撤回已提交事实。

## 本轮验证证据与限制

新增单测覆盖当前授权范围、缓存管理员降权、入口拒绝、认领 / 发货写后复核顺序、仓库关系变化、原版本及重复写冲突等。Mock 单测中的“写后拒绝”只证明调用顺序及抛错，不构成真实数据库回滚证据。

新增五项 `FulfillmentQueueIT` 场景使用实际签名 Bearer，经过 Spring Security JWT 验签、真实 RBAC / Redis 和隔离 MySQL：暖缓存下撤回任一权限、停用账户 / 角色，缓存管理员降权，自定义双授权角色，以及认领、发货写入后由独立连接提交撤权、最终 403 / 回滚和恢复。协调 spy 调用真实 JDBC 方法，独立连接只修改隔离合成权限码并在 finally 恢复；没有伪造业务 SQL 返回值。旧数据库场景继续回归原跨仓认领、发货、并发和连接故障行为。

这些集成测试经 MockMvc 调用应用链。新增签名 Bearer 不使用安全测试 `jwt()` 直接注入代替验签，但测试签发 token 仍不是调用真实登录接口；MockMvc 也不是经本机 TCP 发起的实际 HTTP。旧场景同时包含原有安全测试 principal，不将全部旧请求重新标成真实登录或实际网络 HTTP。

新增36项定向单测和18项启动检查通过；首轮26项IT也通过，随后五项架构检查中的一项发现新增IT直接依赖auth domain。改由`test/FulfillmentAuthorizationProbe`及既有`TestAccessTokens`合成缓存失效接口隔离测试依赖，未放宽断言。修正后五项架构检查全部通过，并复验同26项IT（21旧、5新）全部通过，最终命令18.068秒、2026-10-29 13:15:16结束。不同定向59、不同IT26，重复轮次不累加。

最终1025输入独立快照使用Git ef32ae7普通基线、前阶段自有库存/告警依赖及本轮代码，复制输入前后无漂移，11份本轮源码匹配。证据索引为`evidence/fulfillment-authority-validation-20261029.json`；不是当前共享根全量构建。首编译因快照漏已有TestAccessTokens而在测试前停止，补入已审查夹具；所有尝试原始日志及前后manifest保留。

本轮只覆盖认领与发货。队列读取、timeline、事件追加、mock-events、全角色 UI、正式数据、正式 provider、费用容量、多实例及系统 Gate 均不由本契约宣布完成，也不扩展既有跨聊天文件所有权或运行许可。
