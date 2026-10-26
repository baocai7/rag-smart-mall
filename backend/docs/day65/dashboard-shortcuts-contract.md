# B01 授权快捷入口契约

`GET /api/v1/admin/dashboard?view=shortcuts`为只读工作区入口投影，沿用JWT、数据库角色和权限解析及现有已认证dashboard路径。成功200、no-store，data包含`generatedAt`和稳定顺序的`items`，每项只有`code/title/route`。没有业务列表、待办详情、计数或健康探测，也不生成任意目标URL。

| 工作角色 | code | 固定站内route | 同时需要的权限 |
|---|---|---|---|
| PRODUCT_OPERATOR | CATALOG_PRODUCTS | /catalog/products | catalog:manage |
| PRODUCT_OPERATOR | PRODUCT_INDEX_JOBS | /index-sync | catalog:manage、index-job:manage |
| PRODUCT_OPERATOR | KNOWLEDGE_SOURCES | /knowledge/sources | knowledge:manage |
| PRODUCT_OPERATOR | KNOWLEDGE_JOBS | /knowledge/jobs | knowledge:manage |
| CUSTOMER_SERVICE | SUPPORT_CONVERSATIONS | /cs/inbox | cs-conversation:read |
| CUSTOMER_SERVICE | FAQ_REVIEW | /cs/faq | faq:manage |
| FULFILLMENT_OPERATOR | FULFILLMENT_QUEUE | /fulfillment/queue | fulfillment:manage |
| FULFILLMENT_OPERATOR | INVENTORY_ADJUSTMENTS | /fulfillment/inventory | inventory:manage |
| PLATFORM_ADMIN | PLATFORM_HEALTH | /governance/health | health:read |
| PLATFORM_ADMIN | AUDIT_LOGS | /governance/audit | audit:read |
| PLATFORM_ADMIN | RBAC_ASSIGNMENTS | /system/user-roles | rbac:manage |

多工作角色取逐项授权并集，按表顺序去重输出，最多11项。单一平台管理员不会仅因拥有其他权限而自动取得其他工作角色的快捷入口，与B01工作区投影原则一致；这不改变其原本可直接访问的其他业务API权限，也不替换完整侧栏菜单或权限树。

无身份401；无任何授权工作入口（含只有消费者角色或工作角色但权限全部缺失）403，不返回伪成功空列表。权限来自当前既有RBAC机制，JWT自报角色不参与扩权。只接受一个`view=shortcuts`查询参数，客户端role/userId/warehouseId以及重复view均400。Controller与服务没有客户端授权范围输入，不接受外部URL或动态路径。

返回路由不是目标动作授权。目标业务API仍需每次检查权限、当前仓库范围、状态机及其他约束；履约入口不暴露仓库ID，也不授予全局库存操作。GET不执行任何目标动作、模型调用、任务重试或业务修改，不返回原文、用户/订单/任务标识及权限清单。

P1人工接管、质量报表、黄金问题集及MCP执行入口不在本切片中。11个路径均只读核对当前admin-web路由声明；其中客服/治理页面仍可能是骨架，**路由存在不代表真实页面已接入**。本轮不修改前端或宣称UI验收。

## 验证与构建边界

新增服务6项单测，结合既有计数4、健康摘要6与模块边界5，共21项定向单测/架构回归。HTTP专项使用实际登录、JWT、MySQL RBAC和Redis，并调用既有角色替换API验证同一JWT撤权后403、恢复后重新出现入口。角色替换及其缓存失效只发生在本轮合成用户上，按运行时批准范围执行。

独立临时源码快照构建，所有Maven输出均在`/private/tmp/backend-dashboard-shortcuts-20261024/workspace`，不争用另一活跃聊天的target。普通Java/迁移/POM/默认application.yml及必要测试的构建输入hash单独归档，不复制认证或env文件。专项结果绑定快照，不据此声明当前并行工作区的全量单测或系统P0通过。

证据为`evidence/dashboard-shortcuts-{http,summary,build-inputs,manifest,freshness}-20261024.json`，前端路由声明的hash和11条存在性核验记录在`dashboard-shortcuts-routes-20261024.json`。完整B01仍待授权业务明细与前端接入，正式依赖/容量和全角色验收另行处理。
