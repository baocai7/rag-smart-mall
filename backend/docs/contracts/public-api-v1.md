# 公共 API v1 契约

> 状态：基础契约已冻结，业务端点按领域增量补充  
> 适用服务：`smart-mall-app`  
> 基础路径：`/api/v1`

## 1. 路径与 OpenAPI 分组

| 分组 | 路径范围 | OpenAPI 文档 |
|---|---|---|
| consumer | `/api/v1/**`，排除 admin/internal | `/v3/api-docs/consumer` |
| admin | `/api/v1/admin/**` | `/v3/api-docs/admin` |
| internal | `/api/v1/internal/**` | `/v3/api-docs/internal` |

`dev/test` 可以生成 OpenAPI；`staging/prod` 默认关闭 API docs 和 Swagger UI。生产环境不得为了调试临时公开内部契约。

## 2. 成功响应

普通 JSON 接口统一返回：

```json
{
  "code": "0",
  "message": "success",
  "data": {},
  "traceId": "01J00000000000000000000000",
  "timestamp": "2026-09-20T09:00:00Z"
}
```

约束：

- `code="0"` 是唯一成功码；
- `message="success"` 不作为页面展示文案的数据源；
- `traceId` 与响应头 `X-Trace-Id` 一致；
- 时间使用 ISO 8601，服务端基准为 UTC；
- 金额在外部 DTO 中使用两位小数字符串，禁止使用浮点数。

## 3. 错误响应

```json
{
  "code": "ERR-001",
  "message": "Request validation failed.",
  "fieldErrors": [
    {
      "field": "quantity",
      "message": "must be greater than 0"
    }
  ],
  "traceId": "01J00000000000000000000000",
  "timestamp": "2026-09-20T09:00:00Z"
}
```

已冻结的基础错误码：

| code | HTTP | 含义 |
|---|---:|---|
| `ERR-001` | 400 | Bean Validation 或参数约束失败 |
| `ERR-002` | 400 | JSON 无法读取 |
| `ERR-003` | 403 | 已认证但无权限 |
| `ERR-004` | 401 | 未认证或令牌无效 |
| `ERR-005` | 404 | 资源不存在或对当前主体不可见 |
| `ERR-006` | 409 | 状态、乐观锁或并发冲突 |
| `ERR-007` | 422 | 业务规则不满足 |
| `ERR-008` | 429 | 请求频率超过限制 |
| `ERR-009` | 503 | 外部依赖不可用 |
| `ERR-017` | 500 | 未分类服务端错误 |

商品、库存、订单、RAG 和 MCP 的细分错误在实现相应垂直切片时追加，但不得改变以上含义或复用已有 code 表达另一种语义。

## 4. 分页契约

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

- 页码从 `0` 开始；
- 默认 `size=20`，服务端最大值为 `200`；
- 排序字段必须由端点白名单映射，禁止把前端字符串直接拼入 SQL；
- 深分页由具体搜索契约改用 cursor/search-after，不复用普通 page。

## 5. 通用请求头

| 请求头 | 使用范围 | 规则 |
|---|---|---|
| `Authorization` | 私有 API | `Bearer <access-token>` |
| `X-Trace-Id` | 全部 API | 合法 ULID 可透传，非法值由服务端替换 |
| `Idempotency-Key` | 建单、支付、库存、高风险任务 | 业务范围内唯一，并与请求摘要绑定 |
| `X-CSRF-Token` | 后续 refresh/logout Cookie 端点 | 与 Origin/Referer 校验同时使用 |

当前注册和登录端点已实现并公开；refresh、logout、me 和其他业务请求仍默认拒绝。

### 5.1 注册

`POST /api/v1/auth/register` 为公开端点，请求结构：

```json
{
  "username": "alice_01",
  "phone": "13800138000",
  "password": "a-password-with-at-least-8-characters",
  "agree": true
}
```

约束：

- `username` 为 3-20 位字母、数字或下划线，服务端去除首尾空格并转为小写；
- `phone` 为 11 位中国大陆手机号，服务端使用 HMAC-SHA-256 做唯一查询、AES-256-GCM 保存密文；
- `password` 为 8-64 个字符，使用 BCrypt cost 12 保存；
- `agree` 必须为 `true`；
- 创建用户和绑定内置 `CUSTOMER` 角色在同一事务内完成；
- 成功返回 `201 Created` 和 `Location: /api/v1/users/me`；
- 用户名或手机号重复统一返回 `409 / ERR-006`，不暴露具体冲突字段；
- 当前响应只返回用户 ID、规范化用户名和角色，不返回手机号、密码、access token 或 refresh Cookie；自动登录将在 JWT/refresh 切片完成后接入。

### 5.2 登录

`POST /api/v1/auth/login` 为公开端点，请求结构：

```json
{
  "account": "alice_01",
  "password": "a-password-with-at-least-8-characters"
}
```

约束：

- `account` 接受用户名或 11 位手机号，用户名去除首尾空格并转为小写，手机号使用 HMAC-SHA-256 精确查询；
- 用户不存在、密码错误、账号锁定或账号不可用统一返回 `401 / ERR-004` 和 `Account or password is incorrect.`，不泄露账号状态；
- 同一账号在 15 分钟内失败 5 次后锁定 15 分钟；成功登录清零失败窗口并更新最后登录时间；
- 同一直接连接 IP 或账号标识在 5 分钟内最多请求 20 次，Redis Lua 原子计数；key 使用用途隔离 HMAC 摘要，超限返回 `429 / ERR-008` 和 `Retry-After`；
- 未配置可信反向代理时只使用连接地址，不直接读取客户端可伪造的 `X-Forwarded-For`；
- Redis 不可用时登录快速失败为 `503 / ERR-009`，不降级为无限放行；
- Day 12 成功响应只返回脱敏用户和角色，不签发 access token 或 refresh Cookie；凭据签发属于 Day 13。

## 6. SSE 事件契约

业务 SSE 数据统一使用以下外层结构：

```json
{
  "id": "event-id",
  "type": "token",
  "sequence": 3,
  "traceId": "01J00000000000000000000000",
  "data": {}
}
```

- `id`、`type`、`traceId` 必填；
- `sequence` 从 `0` 开始且只能单调递增；
- `data` 不得为 `null`；
- 同一次流只能产生一个终态：`done` 或 `error`；
- 事件重连、心跳、取消和重放上限在 RAG 垂直切片中按 `assistant-chat` 契约补充测试；
- SSE 不返回向量、密钥、完整 Prompt 或未脱敏工具参数。

## 7. CORS 与安全响应头

- CORS 只允许配置中的精确 origin，不支持通配符；
- 携带凭据时禁止 `Access-Control-Allow-Origin: *`；
- 当前允许方法为 `GET/POST/PUT/PATCH/DELETE/OPTIONS`；
- 对外暴露响应头仅包含 `X-Trace-Id`；
- 响应启用 `X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY` 和 `Referrer-Policy: no-referrer`；
- staging/prod 的 CORS origin 必须使用 HTTPS 且不能包含 path、query 或 fragment。

## 8. 变更规则

1. 增加可选字段属于兼容变更，但仍需更新 OpenAPI 和契约测试；
2. 删除字段、改类型、改枚举语义、改错误码含义属于破坏性变更；
3. 破坏性变更必须新增 API 版本，不能静默修改 `/api/v1`；
4. Controller、前端类型和 Mock 必须以同一份 OpenAPI 契约为准；
5. 当前文档冻结的是公共外层契约，不代表任何商品、订单、认证或 RAG 业务接口已经完成。
