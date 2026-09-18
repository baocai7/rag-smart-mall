# Assistant Chat Contract

## Request

`POST /api/assistant/chat/stream` with `Authorization: Bearer <access-token>` for users, optional anonymous session for guests.

```json
{
  "sessionId": "string|null",
  "message": "string",
  "productIds": [1, 2],
  "mode": "knowledge|guide|auto"
}
```

## SSE events

`status` -> `token` zero or more -> `citations` -> `toolCalls` optional -> `done`.

```json
{"type":"status","stage":"RETRIEVING","traceId":"..."}
{"type":"token","text":"...","traceId":"..."}
{"type":"citations","items":[{"sourceId":1,"version":2,"page":3,"quote":"..."}]}
{"type":"done","outcome":"ANSWERED|REFUSED|DEGRADED","traceId":"..."}
```

## Rules

- Hybrid BM25 + kNN retrieval uses only ACTIVE knowledge; prompt separates evidence from instructions.
- Dynamic intents route to a whitelisted read-only MCP tool; result must contain `source` and `timestamp`.
- On model, ES or MCP failure, emit `DEGRADED` or `REFUSED`, never invented facts.
- Persist session/message/citation/trace after stream completion; repeated client retry must not duplicate the message.
