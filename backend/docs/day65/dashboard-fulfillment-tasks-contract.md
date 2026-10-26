# B01 履约待办明细契约

`GET /api/v1/admin/dashboard?view=tasks&metric=FULFILLMENT_WAITING&page=1&size=10`返回当前工作范围的待履约“订单＋仓库”组，成功200/no-store。

## 授权与仓库范围

当前数据库身份必须同时具备FULFILLMENT_OPERATOR工作角色及fulfillment:manage权限。单一管理员即使拥有该权限也不能取得履约工作区；只有明确兼任PLATFORM_ADMIN和FULFILLMENT_OPERATOR才可全局读取。JWT角色声明不扩大范围，缺角色或权限403，无身份401。

普通履约人员每次从sys_user_warehouse核对当前仓库；不读取JWT中的仓库，也不缓存仓库关联。调仓提交后下一次请求直接使用新范围。total与当前页同一只读REPEATABLE_READ事务，从同一数据库视图读取仓库关联，事务间可见变化；不是全局授权撤销的分布式原子保证。无当前授权仓库时返回合法的total=0/空items。

不接受warehouseId/userId/role/allWarehouses/status等客户端范围参数，普通员工不能指定其他仓库；管理员也通过服务器实际角色决定范围。后台读取元数据不授予领取、发货、库存调整或订单消费者owner权限，目标业务API仍须独立鉴权与当前仓库检查。

## 待办口径与输出

B01计数和新明细共用DashboardTaskReadSql.fulfillmentFromWhere：

- 库存日志按order_id/warehouse_id聚合，SUM(delta_reserved)>0；关联订单为PAID或PICKING且paid_at非空。
- 仓库必须ENABLED，订单地址快照必须存在，该订单＋仓库不存在任何mall_shipment记录。
- 同一订单跨仓视为多个任务组。禁用仓库、已领取组、净剩余预占为0、缺地址、取消/未支付或缺付款时间均排除，与既有B01计数一致。

只读取组标识、订单状态和付款时间，不选择order_no、用户、地址密文/明文、商品标题/规格、库存流水reason或trace。地址表只用于存在性约束；不调用地址解密服务。

外层为generatedAt、metric、total、page、size、items。每项为：

| 字段 | 含义 |
|---|---|
| id | 字符串orderId:warehouseId，稳定标识分仓组 |
| resourceId | 字符串订单行ID |
| warehouseId | 字符串仓库ID，仅履约任务返回 |
| taskType | 固定FULFILLMENT_GROUP |
| status | PAID或PICKING |
| updatedAt | 此视图为付款时间paid_at，不是订单最近编辑时间 |
| route | 固定/fulfillment/queue，不编造尚未支持的深链 |

errorCode省略。其他任务视图warehouseId为空且省略，保持既有投影字段集合。

按paid_at ASC、order_id ASC、warehouse_id ASC，优先最早付款，分页顺序稳定。参数规则沿用原tasks入口：只接单个view/metric/page/size，page默认1范围1–200、size默认10范围1–50，未知/重复/非法数字/前导零和客户端范围均400。末页外200、空items并保留真实total。连接/查询或非法投影503/ERR-009，不伪装空成功。

本切片没有创建或领取订单、发货、改库存/迁移、前端接入或正式模型调用。原履约完整队列和业务动作API不改；B01采用其“订单＋仓库”剩余预占组边界，并保留已有工作台计数的ENABLED仓库筛选。

## 验证范围

当前共享根目录仍有另一聊天未完成的导购历史投影编译阻塞。专项采用04:39已通过兼容性依赖快照叠加当前B01变更，独立Maven输出及隔离合成MySQL/Redis；不能冒充当前根编译、全量或系统Gate。

HTTP验证当前仓库隔离、显式兼任全局、同JWT高角色声明不扩权、同JWT调仓不清缓存即可生效、分页、计数一致、排除夹具、权限及数据库故障恢复。调仓是隔离sys_user_warehouse更新，未验收仓库管理API；撤权为隔离权限码重命名并显式失效合成用户缓存，不是生产全局即时撤权；已领取变化为新增合成shipment，不是领取业务API验收。

实际数量及源码绑定见`evidence/dashboard-fulfillment-tasks-{http,regressions,summary,build-inputs,manifest,freshness}-20261025.json`。B01后端各项有分层证据后仍需当前根重集成、前端、正式数据及系统验收；不会据此关闭G4/P0。
