# 操作级权限矩阵（v1.1）

## 1. 判定规则

权限按 `permission_code -> action -> resource -> scope -> audit_required` 管理。多角色采用权限并集；显式拒绝优先；资源范围（本人、工单、商品、仓库、全平台）不能由前端参数决定。

## 2. 核心权限

| permission_code | action | resource | scope | 允许角色 | audit_required |
|---|---|---|---|---|---|
| CATALOG_READ | read | published_product | public | 游客/用户/客服/运营/管理员/AI | 否 |
| CATALOG_PUBLISH | publish/off_sale | product | assigned catalog | 商品运营/管理员 | 是 |
| ORDER_SELF | read/cancel/pay | order | ownerId=self | 用户 | 支付/取消需审计 |
| ORDER_FULFILL | read/update | shipment/inventory | assigned warehouse | 仓储/履约 | 是 |
| KNOWLEDGE_WRITE | create/edit | source/version/FAQ | assigned catalog | 内容运营/客服 | 是 |
| KNOWLEDGE_ACTIVATE | publish/rollback | knowledge_version | assigned catalog | 内容运营/管理员 | 是 |
| INDEX_REBUILD | rebuild/retry/cancel | index_job | platform | 管理员 | 是，需确认文本 |
| AI_CONFIG | read/write/activate | model/prompt/MCP policy | platform | 管理员 | 是 |
| AUDIT_READ | read/export | audit/trace/report | least privilege | 管理员/审计 | 是 |
| SUPPORT_TAKEOVER | takeover/reply/close | chat/ticket | assigned queue | 客服 | 是 |

## 3. 安全验收

- 普通用户调用后台管理接口返回 `403`，不依赖菜单隐藏。
- 用户请求他人订单时，对外统一采用资源隐藏策略；客服只能看到工单所需脱敏摘要。
- 仓储用户只能访问授权仓库；变更授权必须立即生效并写审计。
