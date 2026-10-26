# CS-01 客服只读咨询队列

`GET /api/v1/admin/cs/conversations` 使用真实会话与最近一次可见 assistant 消息的观测事实。要求 JWT 登录及数据库 RBAC 权限 `cs-conversation:read`（已有 CUSTOMER_SERVICE、PLATFORM_ADMIN 授权）；响应为既有 ApiResponse 信封，附 `Cache-Control: no-store`。

这是一份 P0 会话队列契约，与前端现有 `/admin/cs/tickets` 接管工单 Mock 不同；不创建工单，不接管/回复/关闭，不为 P1 自动补造工单记录。前端尚须把只读队列接入本接口，不能将本轮计作 UI 整链验收。

| 参数 | 含义与限制 |
|---|---|
| from / to | 可选 ISO local date-time，按 UTC 数据库口径过滤 `last_message_at`，包含边界；from 不能晚于 to |
| intent | KNOWLEDGE / SEARCH / REALTIME_PRODUCT / ORDER / DELIVERY / MIXED / HUMAN / UNKNOWN |
| satisfaction | POSITIVE / NEGATIVE / UNRATED，最近一次可见 assistant 消息的反馈，不聚合整会话历史 |
| knowledgeHit | true / false；仅 trace 存在时按 evidence_count 判断，未知不匹配 false |
| toolFailed | true / false；MCP_ 前缀错误或工具调用审计非 SUCCESS 为 true；存在调用审计且全部成功为 false；未调用/无审计为未知，不匹配 false |
| status | ACTIVE / CLOSED；不允许查询 DELETED |
| page / size | 默认 1/20；page 1–10000、size 1–100，按 last_message_at DESC、session.id DESC 稳定排序 |

成功返回 `data.items/total/page/size`。每项为 `sessionNo/status/aiPaused/lastMessageAt/intent/traceStatus/satisfaction/knowledgeHit/toolFailed/maskedSummary`。未知可空字段由全局 NON_NULL JSON 策略省略；intent 无 trace 时为 UNKNOWN，未评价为 UNRATED。

摘要只拼接已限定的意图/会话状态/满意度类别，不截取或正则遮蔽原文。SQL 不读取 title、消息正文、用户 ID、guest key/hash、反馈原文、工具参数/结果或错误文本。只保留最近一次未软删的 assistant 消息，Trace 必须同时匹配 session、assistant_message_id 和 trace_id；没有关联事实时保留未知，不回退复用旧回答的 trace/反馈。

会话软删、DELETED 状态及 expires_at 已到期均从数据与 total 排除。已软删消息不可见；会话内仍有其他未删回答时以最近未删回答为准。未知布尔值不会被伪装成否定结果。列表与 count 在服务只读事务中执行，参数均绑定，不支持自由文本 q 搜索。数据库中断按既有脱敏 503 ERR-009、Retry-After/no-store 契约处理，不能用空列表伪装依赖失败。

返回码：匿名401、缺权限403、无匹配200空列表、无效筛选400、数据库不可用503。客服接管、完整消息详情、质量报表、MCP执行及真实数据容量验证仍为独立范围。
