# SSE 重连与错误语义契约（v1.1）

## 1. 事件字段

每个事件包含 `id`、`type`、`seq`、`traceId` 和 `data`。`seq` 从 1 单调递增；事件顺序为 `status(RETRIEVING)`、`status(GENERATING)`、`token*`、`citations/toolCalls`、`done`。

## 2. 重连规则

- 客户端通过 `Last-Event-ID` 发送最后已收到的事件 ID。
- 服务端保留最近 5 分钟或最多 200 个事件，以先到者为准。
- 服务端按 `seq` 重放，客户端以 `event.id` 去重，不重复拼接 token。
- 客户端最多自动重连 3 次；窗口过期返回 `STREAM_REPLAY_EXPIRED`，前端显示“请重新提问”。
- `done` 只出现一次，结果为 `ANSWERED`、`REFUSED` 或 `DEGRADED`。

## 3. 错误语义

P0 对外订单资源采用统一资源隐藏策略；后台授权错误使用明确 `403`。ES 不可用时搜索返回 `DEPENDENCY_UNAVAILABLE`，不全表扫描；RAG 依赖失败返回 `DEGRADED`/`REFUSED`。
