# B01 平台告警待办明细契约

`GET /api/v1/admin/dashboard?view=tasks&metric=PLATFORM_ALERTS&page=1&size=10` 返回平台工作区的未关闭告警元数据，成功200/no-store。

当前数据库身份必须同时具有PLATFORM_ADMIN工作角色、health:read和alert:manage权限。health:read与既有B01计数一致；额外保留现有告警列表API的alert:manage门禁，只有计数权限不能借明细绕过告警读取权限。因此计数可见不保证明细可见。明确兼任其他工作角色不取消平台权限，其他单一工作角色、消费者或伪高JWT角色声明不能扩权。没有普通owner或仓库维度，平台告警为全局工作区；本口径不能套用于客服会话或履约仓库。

## 查询与响应

- 复用商品运营待办的严格参数入口：只接受单个view/metric/page/size，view为tasks、metric为精确大写值。page默认1，范围1–200；size默认10，范围1–50。重复、未知、前导零、越界、客户端userId/warehouseId/status等参数400。无身份401，角色或权限不足403。
- 计数与明细共用DashboardTaskReadSql，仅读取ops_alert_event中OPEN或ACKNOWLEDGED；CLOSED不计入。按updated_at DESC、id DESC稳定排序；total和当前页在同一只读REPEATABLE_READ事务查询。不同请求之间不冻结业务变化。
- 外层为generatedAt、metric、total、page、size、items。每项仅id、resourceId（同一告警ID）、固定taskType=PLATFORM_ALERT、status、updatedAt、固定route=/governance/health；errorCode省略。
- SQL不读取alert_code、severity、component、summary、trace_id、指标值/阈值、确认人等字段；返回站内入口，不编造当前前端未支持的告警深链。目标页面/API仍独立鉴权。
- 末页外200/空items且保留真实total。连接、查询或无效投影失败503/ERR-009，不伪装为零。授权检查先于明细查询。

本接口不确认、关闭、执行或重试告警，不改变现有告警管理接口。前端治理页面仍需接入，固定route不代表UI验收。未修改迁移、安全链、导购、知识、审计或前端文件。

## 验证边界

当前根工作区另一聊天未完成的导购历史投影仍有编译阻塞。本切片在保留的02:42商品待办兼容性依赖快照上叠加当前B01变更，使用独立Maven输出与隔离MySQL/Redis验证；不是当前共享工作区构建、全量单测或系统Gate通过。

HTTP专项覆盖真实登录、数据库角色/权限、稳定分页、CLOSED排除、原计数一致性、严格参数、同JWT逐项权限夹具变化以及暖/冷数据库故障恢复。权限变化是在隔离库临时重命名权限码，并显式失效合成用户缓存；不代表生产权限定义变更或全局即时撤权。关闭状态变化使用合成SQL夹具，不声称告警确认/关闭业务流程验收。

证据归档为`evidence/dashboard-platform-tasks-{http,product-regression,summary,build-inputs,manifest,freshness}-20261025.json`，实际测试数量与源码绑定以summary和manifest为准。商品三类待办另见dashboard-product-tasks-contract.md。客服活跃明细后续见dashboard-support-tasks-contract.md；履约后续见dashboard-fulfillment-tasks-contract.md；根重集成、前端、正式provider/索引数据与系统P0保持独立待办。
