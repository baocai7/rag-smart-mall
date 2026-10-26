# B01 角色化待办计数

`GET /api/v1/admin/dashboard` 为角色化只读计数接口，使用JWT登录与数据库RBAC事实。成功响应采用现有ApiResponse信封，附`Cache-Control: no-store`；返回`generatedAt/degraded/metrics`，每项包含`code/count/status/errorCode`。空值按全局NON_NULL规则省略。

| 数据库工作角色 | 允许指标及所需权限 |
|---|---|
| CUSTOMER_SERVICE | SUPPORT_ACTIVE：cs-conversation:read |
| PRODUCT_OPERATOR | CATALOG_REVIEW：catalog:manage；PRODUCT_INDEX_FAILURES：另需index-job:manage；KNOWLEDGE_INDEX_FAILURES：knowledge:manage和index-job:manage |
| FULFILLMENT_OPERATOR | FULFILLMENT_WAITING：fulfillment:manage |
| PLATFORM_ADMIN | PLATFORM_ALERTS：health:read |
| CUSTOMER / 无工作角色 | 不提供工作台计数，403 |

多工作角色取允许指标并集，每项仍需对应权限。平台管理员角色本身展示系统告警待办，不能仅因拥有其他权限就自动取得其他工作角色的卡片；明确同时分配履约角色时，其仓库全局范围与现有履约权限规则一致。单一履约人员只能看到`sys_user_warehouse`当前授权仓库。客户端不能传入角色、用户或仓库范围来扩权，JWT中的角色声明也不能代替数据库角色事实。

## 计数口径

- CATALOG_REVIEW：未软删、状态PENDING_REVIEW的商品数。
- PRODUCT_INDEX_FAILURES：FAILED状态的PRODUCT_UPSERT/PRODUCT_DELETE任务数。
- KNOWLEDGE_INDEX_FAILURES：FAILED状态的KNOWLEDGE_INDEX/KNOWLEDGE_DELETE任务数。RETRY_WAIT和FULL_REBUILD不计入这两类失败指标。
- SUPPORT_ACTIVE：未软删、未过期且ACTIVE的会话数；不是人工接管等待数、满意度或问题已解决率。
- FULFILLMENT_WAITING：PAID/PICKING且paid_at存在、库存流水按订单/仓库汇总后剩余预占大于零、存在订单地址、仓库ENABLED且尚无该组shipment的订单/仓库组数。按当前仓库授权过滤，未授权仓库不计入；无授权但查询成功时为0。禁用仓库不计入本工作台待办。
- PLATFORM_ALERTS：OPEN/ACKNOWLEDGED告警数。它不代表依赖存活、实时健康状态或SLA；不得把零告警显示为“全部健康”。

角色与权限筛选在服务边界执行，SQL仅拼接服务端枚举对应的固定聚合子查询并绑定用户ID；一次数据库查询返回全部允许计数，不读取或输出商品标题、消息、用户身份、订单地址、告警原文或任务错误文本。不写入/修改任何业务记录，不查询真实模型或外部健康探针。

## 成功与降级

正常项为`status=AVAILABLE`并含真实`count`。数据库不可用时，本次允许的项返回`status=UNAVAILABLE/errorCode=ERR-009`且**省略count**，`degraded=true`，整体仍返回200，便于展示工作台各项的不可用状态；不能将其转换为0。其他未授权指标始终不出现。鉴权阶段数据库不可用仍遵循既有过滤链503契约，不生成无法确认权限的卡片。

例如已授权履约人员正常响应的`metrics`可为：

```json
[{"code":"FULFILLMENT_WAITING","count":1,"status":"AVAILABLE"}]
```

数据库故障时为：

```json
[{"code":"FULFILLMENT_WAITING","status":"UNAVAILABLE","errorCode":"ERR-009"}]
```

本切片只交付后端计数；前端Dashboard尚未接入，实时健康摘要、快捷入口、业务待办明细及整个B01仍需独立实现/验收。已有`/admin/platform/health`接口不因本计数接口而被替代。

2026-10-25查询契约补充：默认计数只接受无参数请求，role/warehouseId等此前忽略200的输入现在明确400。已同步原计数HTTP断言并回归22次请求；业务角色/仓库筛选及降级语义不变。见dashboard-query-contract.md及dashboard-query-closeout清单。
