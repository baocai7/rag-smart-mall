# 首批需求追踪种子

> 格式：需求 -> 页面 -> API -> 数据 -> 规则 -> 测试 -> Gate

| Trace ID | 需求/目标 | 页面 | API 基线 | 表/索引 | 权限/状态规则 | 测试种子 | Gate |
|---|---|---|---|---|---|---|---|
| TR-AUTH-001 | 注册、登录、刷新、登出 | C14/C15、B00 | `/api/v1/auth/**` | `sys_user`、会话/RBAC 表 | BCrypt、refresh 轮换、限流、默认拒绝 | TC-AUTH-LOGIN/REFRESH/DENY | G2 前置 |
| TR-CATALOG-001 | 公开商品浏览与详情 | C01-C04、B02-B04 | `/api/v1/categories`、`/brands`、`/products` | 分类、品牌、商品、SKU、媒体 | C 端只读 `ON_SALE`；后台按角色 | TC-CATALOG-PUBLIC/PUBLISH | G2 |
| TR-TRADE-001 | 加购到模拟支付 | C05-C09 | `/api/v1/cart`、`checkout-previews`、`orders`、`payments` | 购物车、订单、订单项、支付、库存 | owner 条件、服务端重算、固定锁序、幂等 hash | TC-ORDER-IDEMPOTENCY/STOCK/PAY | G2 |
| TR-SEARCH-001 | 商品检索 | C02-C04、B05/B26 | `/api/v1/search`、后台索引任务 | MySQL 商品事实、ES `product_v*`、Outbox | ES 故障返回 503，不静默全表扫 | TC-SEARCH-RRF/OUTBOX/DEGRADE | G3 |
| TR-KNOWLEDGE-001 | 文件上传、解析、版本发布 | B06-B08 | `/api/v1/admin/knowledge/**` | 文件、知识源、版本、分块、任务 | 私有桶；只有验证通过版本可 ACTIVE | TC-KB-UPLOAD/RETRY/PUBLISH | G3 |
| TR-RAG-001 | RAG/SSE/引用/拒答 | C11-C12、B14-B19 | `/api/v1/assistant/chat/stream` | 会话、消息、citation、trace、retrieval、ES knowledge index | POST SSE；单终态；引用来自本次候选；无证据拒答 | TC-RAG-SSE/CITATION/REFUSAL | G4 |
| TR-ADMIN-001 | 用户角色与最后管理员保护 | B20 | `/api/v1/admin/users/**`、`roles/**` | 用户、角色、授权、审计 | `@PreAuthorize`；锁角色行；至少保留一个管理员 | TC-ADMIN-RBAC/LAST-ADMIN | G5 |
| TR-OPS-001 | 健康、任务、审计 | B24-B25 | `/api/v1/admin/platform/health`、`/api/v1/admin/platform/audit-logs` | 任务、告警、审计 + Actuator | 敏感值不回显；审计追加写；导出先申请并留痕 | TC-OPS-HEALTH/RETRY/REDACTION | G5 |

这些编号是实现前的追踪种子，不替代 `prd-handoff-智能购物商城-v1/traceability-matrix.md`。后续 DTO、OpenAPI 和测试类落地时，应将实际标识回填，禁止只保留抽象占位。
