# 履约队列与物流事件：当前数据库授权和返回前复核

2026-10-29。本切片延续认领 / 发货的当前数据库授权，补齐已有履约队列和两类物流事件入口。本文按当前源码区分查询范围、事件权限及复核窗口，不把单测、MockMvc 或待完成的数据库验证当作系统验收。

## 路径、权限与生产源码

| 既有路径 | 方法权限与当前数据库权限 | 成功响应 |
| --- | --- | --- |
| `GET /api/v1/admin/fulfillment/orders` | `fulfillment:manage` 与 `order:read-authorized` | 原分页 200 |
| `POST /api/v1/admin/fulfillment/shipments/{shipmentId}/events` | `fulfillment:manage` 与 `order:read-authorized` | 新事件 201；重复回放 200 |
| `POST /api/v1/admin/fulfillment/shipments/{shipmentId}/mock-events` | `PLATFORM_ADMIN` 与 `fulfillment:manage` | 新事件 201；重复回放 200 |

Controller 原方法权限继续执行。mock-events 沿用自己的管理员及履约权限规则，没有新增 `order:read-authorized` 要求；普通 events 也没有变成管理员专属接口。source 由不同服务入口固定为 `MALL` 或 `MOCK_LOGISTICS`，不由请求字段选择。

本轮五份生产源码为：

1. `fulfillment/application/FulfillmentQueueService.java`：当前范围查询及脱敏映射后的复核。
2. `fulfillment/application/ShipmentEventService.java`：两入口及三种成功返回分支的复核。
3. `fulfillment/application/FulfillmentManagementAuthorization.java`：普通双权限范围与 mock 专属范围。
4. `fulfillment/domain/FulfillmentManagementAccess.java`：两种当前数据库范围查询端口。
5. `fulfillment/infrastructure/JdbcFulfillmentManagementAccess.java`：账户、ACTIVE 角色、权限并集及 mock 管理员查询。

没有新增 URL matcher、迁移、配置或第三方调用；原队列 SQL、目标仓 SQL、事件持久化和顾客 timeline 均沿用既有实现。上一切片认领 / 发货行为见 `fulfillment-claim-ship-authority-contract.md`。

## 当前数据库范围

普通队列及 MALL 事件要求当前账户 ACTIVE、未软删除；当前 ACTIVE 角色的权限并集同时具有 `fulfillment:manage`、`order:read-authorized`。可由不同 ACTIVE 角色组合授予，也允许明确授权的自定义角色。缓存中的权限或角色只影响既有方法门禁，不替代本轮数据库查询。

满足双权限后，当前数据库角色中存在 ACTIVE `PLATFORM_ADMIN` 才得到 `allWarehouses=true`；其余为当前用户的受限仓库范围。缓存管理员在数据库降为普通授权角色后不能继续按全仓查询或追加普通事件。

mock 专属查询要求当前账户 ACTIVE、未软删除，当前数据库存在 ACTIVE `PLATFORM_ADMIN`，并且该账户 ACTIVE 角色权限并集中具有 `fulfillment:manage`。该权限可由管理员或另一 ACTIVE 角色授予；不查询或要求 `order:read-authorized`。成功范围为该当前管理员的全仓范围；失去数据库管理员身份时，即使旧 JWT / Redis 仍含管理员角色，也不能进入 mock 写入或回放。

`recheck` 与 `recheckMockLogistics` 分别重读对应范围，并要求新的 `userId` 与 `allWarehouses` 和入场范围相同。执行中身份或全仓标志变化会拒绝成功返回，而不是把新范围直接用于返回旧范围取得的数据。

## 队列查询和脱敏后的复核

`FulfillmentQueueService.list` 保留原参数校验：状态 ALL / PAID / PICKING、支付时间区间、正整数 warehouseId，页码默认 1 / 上限 10000，页大小默认 20 / 上限 100。有效业务查询前调用 `requireCurrentScope()`。

原 `JdbcFulfillmentQueueRepository` 继续按未认领的订单 / 仓库组投影：订单处于 PAID / PICKING、已支付、库存预留余额为正，且该订单同仓还没有 shipment。固定排序、筛选及商品行、订单版本字段保持原语义。

服务取得 page 后，调用原地址服务解出并映射脱敏收件信息，形成完整响应对象；所有 item 映射完成后、返回前再调用 `recheck(scope)`。因此在查询或脱敏期间已提交的账户停用、权限撤回或管理员范围变化，被末次当前授权观察到时整次响应拒绝，不返回已经准备好的行或地址。

此查询为 `@Transactional(readOnly=true, isolation=READ_COMMITTED, timeout=5)`，没有改成可重复读快照，也没有给计数和每行分仓关系加锁：

- total 与 headers 是不同 SQL；受限范围时两条 SQL 分别使用 `sys_user_warehouse` 的当前 EXISTS 条件，显式 warehouseId 只是额外筛选，不能绕过该条件。
- lines 查询按已选 headers 中的订单 / 仓库对读取；它不再单独读取当前分仓映射，也不重新读取完整权限。
- 最后 `recheck` 核对身份、双权限及全仓标志，不逐行重验已选 headers 的分仓关系。如果映射在 headers 读完后变化、但用户仍为相同受限范围，不能宣称所有先前选中行已被按新映射重新剔除。

因此 total、headers、lines 以及最终授权不是一次原子观察。并发订单、库存、认领或分仓变化时，total 与 items 可对应不同语句时点；本轮没有承诺分页的一致性快照、即时分仓撤回所有在途结果，或任意并发时序下的数据线性化。队列 SQL 也没有新增仓库 ENABLED 筛选；它不同于事件写入沿用的目标仓访问判断，不能把两者混成同一过滤规则。

## 物流事件入口及三种返回分支

`append` 与 `appendFromMockLogistics` 均声明 READ_COMMITTED / 五秒事务。原请求校验完成后，在任何 shipment 业务查询前取得对应的当前范围；随后按原 reference 检查目标仓访问，锁定 shipment。

目标仓判断仍由 `canAccessWarehouse` 执行：仓库须 ENABLED；受限用户还须有当前 `sys_user_warehouse` 关系。全仓身份不会跳过仓库启用状态要求。

以下三种路径都通过同一个 `authorizedResult`，在返回前重读对应当前权限并再次检查锁定 shipment 的目标仓：

1. 首次精确查重已存在事件：返回原事件及 `replayed=true` 前复核。
2. 新事件插入成功：返回新事件及 `replayed=false` 前复核。
3. 插入遇 `DuplicateKeyException`，随后精确查重命中：返回已有事件及 `replayed=true` 前复核。

普通入口始终使用 `requireCurrentScope` / `recheck`；mock 入口始终使用 `requireMockLogisticsScope` / `recheckMockLogistics`。检查不只覆盖新插入分支；暖缓存撤权后也不能靠旧重复事件回放取得成功。

新插入后的末次复核拒绝抛出运行时错误，在服务开启的事务中触发回滚，不保留本次新增事件。原事件回放被拒绝时不删除已有事件。若 DuplicateKey 后精确查重未命中，仍抛出原异常，不把任意约束错误伪装成成功重复回放。

## 保留的事件业务规则

- CREATED shipment 仍拒绝追加物流事件，必须先认领；没有扩展为新的订单 / shipment 状态迁移入口。
- eventType 仍只接受原 PICKED、SHIPPED、TRANSIT、DELIVERED、EXCEPTION 集合并规范化。
- 新事件时间不得早于最新 shipment event；相同时间仍允许。
- 精确查重仍在最新时间检查之前；一个已有事件即使后来存在更新事件，也可在当前授权通过后按原规则回放。
- 查重仍使用原 shipment、类型、时间、location、description、visibility、source 组合；字段边界、可见性及文本规范化保持。
- MALL 与 MOCK_LOGISTICS 的来源隔离保持，visibleToUser 按原请求传递；没有把内部事件自动公开，也没有新建通用后台审计或修改库存 / 订单状态。

## 错误、事务与提交窗口

缺失有效当前身份为 401 / `ERR-004`。当前账户、角色、权限或对应管理员条件不满足，以及最终范围或目标仓访问失效，为 403 / `ERR-003`。当前授权查询的 `DataAccessException` 固定转换为脱敏 503 / `ERR-009`，不回退到 Redis 缓存；其他业务 SQL 连接故障和未知异常保留全局现有分类，不承诺所有 SQL 异常均为 503。原校验、缺失资源及事件业务规则错误保持原契约。

三个公开服务方法均使用默认 REQUIRED 传播。由代理开启新事务时适用声明的 READ_COMMITTED 和五秒超时；若已有外层事务，则加入外层事务，实际隔离级别、超时和提交时点可由外层事务决定，不能保证任意外层可重复读事务都观察同样的撤权时序。五秒声明也不是整个请求绝对墙钟截止时间。

最终授权、最后仓库检查、方法返回及提交之间仍有窗口；没有对权限记录、分仓关系和所有业务事实建立全局提交锁。不能保证检查之后发生的撤权一定阻止本次提交，不能撤回已有事件，也不能由一次受控时序推断任意并发、多实例、迟到请求均受相同原子保证。

## 顾客 timeline 不套用员工门禁

`OrderController.detail` 继续先由 `orderReadService.getOwned(currentUserId(), orderId)` 验证顾客拥有订单，再调用 `ShipmentTimelineService.findLatestForOrder(order.id())`。顾客入口保留 CUSTOMER / `order:read-own` 及原可见事件投影，没有套用履约员工双权限或 mock 管理员 gate。本轮没有修改 timeline 服务或把它开放成绕过订单所有权的通用查询入口。

## 验证状态与证据范围

截至本文撰写，本阶段首轮 127 项非环境检查已通过：新增 68 项定向单测、受影响原 36 项单测、启动 18 项和架构 5 项。各组含义保持独立，不以总数冒充全应用或系统 Gate。mock 单测中的写后拒绝只证明调用、分支和抛错顺序，不单独证明数据库回滚。

隔离MySQL/Redis的30项`FulfillmentQueueIT`检查（原26、新4）首轮全部通过，命令17.896秒、2026-10-29 14:14:51结束。新增场景使用MockMvc和实际签名Bearer、真实验签/RBAC/Redis/SQL；spy委托真实JDBC，仅协调独立连接提交撤权。新写入及已有重放撤权有真实SQL证据，唯一键回退的最终授权顺序仅为单元分支证据。没有实际登录接口或本机TCP应用HTTP请求。

证据索引为`evidence/fulfillment-queue-event-validation-20261029.json`。Git ef32ae7普通基线、前阶段自有依赖和本轮代码组成1028输入独立快照，前后无漂移、9份本轮源码匹配；不是当前共享根全量。127定向与30IT不和旧阶段59/26或库存告警70/14合并成系统验收。

本切片不宣布 UI、正式数据、正式 provider、容量费用、多实例、完整角色验收或系统 Gate 完成；旧认领 / 发货证据和本阶段结果也不累加成新的独立系统验收。
