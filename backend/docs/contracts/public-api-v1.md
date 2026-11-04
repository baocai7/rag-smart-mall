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

Bearer JWT 校验通过后，若 RBAC 缓存未命中且数据库连接不可用或连接池耗尽，鉴权过滤链返回
`503 / ERR-009`、固定消息 `Authorization is temporarily unavailable. Please retry shortly.`、
`Retry-After: 1` 和 `Cache-Control: no-store`。客户端按依赖故障重试，无需因此清除已有 access token。
令牌缺失/无效保持 `401 / ERR-004`，已认证但权限不足保持 `403 / ERR-003`。
RBAC 和字典缓存命中时不申请数据库连接；需要读取业务数据库的请求仍受数据库可用性约束。

业务事务中的连接故障即使被回滚异常包装为 `TransactionSystemException`，仍返回脱敏
`503 / ERR-009`、`Retry-After: 1` 和 `Cache-Control: no-store`。识别保留的连接资源异常或
SQLState `08` 类故障；普通事务、完整性约束和序列化异常不因此统一变成依赖不可用。
503 本身不承诺事务未提交，尤其提交阶段断连时结果可能未知；交易重试沿用原幂等键，
或先查询订单/发货事实，不进行服务端盲目自动重放。

### 知识源创建

`POST /api/v1/admin/knowledge/sources` 要求 Bearer token 具有 `knowledge:manage` 权限。
请求体为 `sourceCode`（1-64 字符，字母开头，仅大写字母、数字、`_`、`-`；服务端会去空格并转大写）、
`sourceType`（`MANUAL`/`FAQ`/`PRODUCT_SPEC`/`AFTER_SALE_POLICY`/`OTHER`）、
`title`（1-255 字符）、可选 `description`（至多 1000 字符）和可选 `productId`（十进制正整数字符串，须指向未软删商品）。
成功返回 HTTP 201、`Location: /api/v1/admin/knowledge/sources/{sourceId}` 和统一 `data`，字段同知识源列表项；
默认状态 `ENABLED`，版本数为 0，创建者由令牌确定。重复编码（包括软删记录）返回 409，商品不存在返回 404，参数非法返回 400。
`GET /api/v1/admin/knowledge/sources/{sourceId}` 要求相同权限，返回单源及版本统计；
软删或不存在的来源返回 404，非法 ID 返回 400。列表可按状态或商品筛选查询。
`PUT /api/v1/admin/knowledge/sources/{sourceId}/product` 用请求体 `{"productId":"..."|null,"version":0}`
绑定或解绑商品；商品必须存在且未软删，`version` 必须匹配当前版本，成功后版本递增，冲突返回 409。
来源收到首个知识版本后不可改绑，返回 422，以免已生成的版本和索引改变商品归属。
`PATCH /api/v1/admin/knowledge/sources/{sourceId}` 修改 `sourceType`、`title`、`description` 和 `version`；
这四个字段均须显式提交，`description:null` 表示清空；仅允许尚未接收知识版本的来源，
成功后版本递增，版本冲突返回 409，已有版本返回 422。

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
| `X-CSRF-Token` | refresh/logout Cookie 端点 | 与 `smart_mall_csrf` Cookie、Origin/Referer 校验同时使用 |

注册、登录、refresh 和 logout 已实现并公开；`me` 需要 Bearer access token，其他业务请求仍默认拒绝。

认证成功响应的 `data` 结构统一为：

```json
{
  "user": {
    "id": "2100000000000000000",
    "username": "alice_01",
    "roles": ["CUSTOMER"],
    "permissions": []
  },
  "accessToken": "<RS256 JWT>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "csrfToken": "<opaque random value>"
}
```

- access token 只进入响应体并由前端保存在内存，禁止写入 localStorage/sessionStorage；
- access JWT 使用 RS256，默认 15 分钟；必须校验 `iss`、`aud`、`kid`、`nbf`、`exp` 和算法；
- refresh token 为 256-bit 随机值，只通过 `smart_mall_refresh` Cookie 返回，不进入 JSON、日志或数据库明文；
- CSRF token 通过响应体和可读 `smart_mall_csrf` Cookie 返回，用于双提交校验；
- 两个 Cookie 均为 `SameSite=Strict; Path=/api/v1/auth`；refresh Cookie 额外为 `HttpOnly`；staging/prod 强制 `Secure`，本地 HTTP dev 关闭 `Secure`。
- 注册、登录和 refresh 响应中的 `permissions` 暂为空；前端必须在取得 access token 后调用 `/api/v1/auth/me` 获取当前权威权限集合。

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
- 创建用户、绑定 `CUSTOMER` 角色和建立首个 refresh family 在同一事务内完成；
- 成功返回 `201 Created`、`Location: /api/v1/auth/me`、认证成功响应和两个 Cookie；
- 用户名或手机号重复统一返回 `409 / ERR-006`，不暴露具体冲突字段；
- 响应不返回手机号、密码或 refresh token 明文；注册成功即建立真实会话。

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
- 登录成功更新账号状态并建立 refresh family，在同一数据库事务内签发认证响应。

### 5.3 刷新、退出与当前用户

- `POST /api/v1/auth/refresh`：请求体为空，浏览器必须携带 refresh/CSRF Cookie、精确受信任 `Origin`（无 Origin 时校验 Referer origin）和匹配的 `X-CSRF-Token`；成功后旧记录变为 `ROTATED`，同 family 插入新 `ACTIVE` 记录并返回新 access/refresh/CSRF；
- 已轮换、已撤销或过期 refresh token 再次使用视为重放，整个 token family 变为 `REVOKED`，返回 `401 / ERR-004` 并清除 Cookie；
- `POST /api/v1/auth/logout`：使用同样的 Origin/CSRF 保护；存在 refresh 时撤销整个 family，无 Cookie 时保持幂等成功，并清除两个 Cookie；
- `GET /api/v1/auth/me`：要求 `Authorization: Bearer <access-token>` 和数据库当前有效角色所授予的 `catalog:read`；返回用户 ID、用户名、当前角色和权限点；无效、篡改、过期、账号不可用或错误 issuer/audience/kid 的 token 返回 `401 / ERR-004`，已认证但缺少权限返回 `403 / ERR-003`；
- 私有 API 的角色和权限以 MySQL 为事实源，经 Redis `smart-mall:rbac:v1:user:<userId>` 缓存 5 分钟；Redis 读取失败时回源 MySQL，权限写操作必须显式清除对应用户缓存；
- JWT 的 `roles` claim 只表示签发时快照，不直接转换成最终权限；每次 Bearer 认证均从 RBAC 快照生成 `ROLE_*` 和 permission-code authority，方法授权使用 `@PreAuthorize`；
- Spring Security 上下文通过 `CurrentPrincipalProvider` 转换为框架无关的 `CurrentPrincipal`，业务用例不得从请求体信任 `userId`；
- Cookie 端点缺少 CSRF、token 不匹配或 Origin/Referer 不可信时返回 `403 / ERR-003`，且不得轮换或撤销会话。

### 5.4 后台用户角色替换

`PUT /api/v1/admin/users/{userId}/roles` 需要 `rbac:manage` 权限，请求结构为：

```json
{
  "roleCodes": ["CUSTOMER_SERVICE"]
}
```

约束：

- 请求角色必须全部存在且为 `ACTIVE`；角色集合替换在一个数据库事务内完成；
- 事务先锁定目标用户，再锁定 `PLATFORM_ADMIN` 角色行并锁定当前有效管理员集合；并发降权最多一个请求成功；
- 不能移除最后一个 ACTIVE、未删除用户的 `PLATFORM_ADMIN` 角色，违反时返回 `409 / ERR-006`；
- 角色替换成功后撤销目标用户所有 `ACTIVE`/`ROTATED` refresh session，追加 `USER_ROLES_REPLACED` 脱敏审计（before/after 仅含角色代码），并清除目标用户 RBAC 缓存；
- 角色、会话、审计任一写入失败时整笔事务回滚，不产生部分变更；
- 成功响应为 `200`，返回目标用户 ID、排序后的角色代码和 `changed` 标识；提交相同角色集合为幂等 no-op。

### 5.5 本人资料

本人资料端点要求 Bearer JWT 和当前数据库角色 `CUSTOMER`，不得从路径、查询参数或请求体接收 `userId`：

| 方法与路径 | 结果 | 说明 |
|---|---:|---|
| `GET /api/v1/users/me` | 200 | 返回当前认证消费者的账号与展示资料。 |
| `PATCH /api/v1/users/me` | 200 | 只修改昵称，必须携带当前 `version`。 |

查询响应的 `data` 示例：

```json
{
  "id": "2100000000000000000",
  "username": "alice_01",
  "nickname": "Alice",
  "mobileMasked": "138****8000",
  "status": "ACTIVE",
  "version": 3
}
```

修改请求示例：

```json
{
  "nickname": "新的昵称",
  "version": 3
}
```

约束：

- `id` 只取自 `CurrentPrincipalProvider`，客户端不能指定或修改用户 ID；
- `nickname` 去除首尾空格后必须为 1-64 个字符；更新 SQL 同时限定当前用户、`ACTIVE`、未软删除和旧 `version`；
- 修改成功时 `version` 加 1；旧版本或并发覆盖返回 `409 / ERR-006`，不覆盖已提交的新资料；
- 手机号从 AES-256-GCM 密文解密后只返回脱敏值；响应不包含手机号明文、密文、hash 或密码字段；
- 账号不可用时认证阶段返回 `401 / ERR-004`；只有当前数据库角色为 `CUSTOMER` 的用户可访问；
- 本切片不开放用户名/手机号修改、头像上传、密码修改、数据导出或账户注销，未知请求字段不代表这些能力已实现。

### 5.6 本人收货地址

本人地址端点要求 Bearer JWT 和当前数据库角色 `CUSTOMER`，统一使用
`/api/v1/users/me/addresses`，不得从路径、查询参数或请求体接收 `userId`：

| 方法与路径 | 结果 | 说明 |
|---|---:|---|
| `GET /api/v1/users/me/addresses` | 200 | 默认地址优先，其余按最近更新时间倒序返回。 |
| `POST /api/v1/users/me/addresses` | 201 | 新增地址；首个有效地址自动成为默认地址。 |
| `PATCH /api/v1/users/me/addresses/{addressId}` | 200 | 完整替换地址内容，不改变默认状态。 |
| `PATCH /api/v1/users/me/addresses/{addressId}/default` | 200 | 在事务中切换默认地址。 |
| `DELETE /api/v1/users/me/addresses/{addressId}` | 204 | 软删除；删除默认地址时自动提升最近更新的剩余地址。 |

新增请求示例：

```json
{
  "receiver": "张三",
  "phone": "13800138000",
  "provinceCode": "110000",
  "cityCode": "110100",
  "districtCode": "110105",
  "detail": "建国路 88 号",
  "addressLabel": "家",
  "isDefault": true
}
```

`PATCH /{addressId}` 使用相同字段但不接收 `isDefault`；默认状态只能通过
`PATCH /{addressId}/default` 改变。响应不回显完整敏感信息：

```json
{
  "id": "2100000000000000001",
  "receiverMasked": "张*",
  "phoneMasked": "138****8000",
  "provinceCode": "110000",
  "cityCode": "110100",
  "districtCode": "110105",
  "detailMasked": "建国路***",
  "addressLabel": "家",
  "isDefault": true
}
```

约束：

- 收件人、手机号和详细地址使用带字段用途 AAD 的 AES-256-GCM 密文保存；手机号另存 HMAC-SHA-256 查询摘要；
- 修改时必须提交完整新值，不能把脱敏响应直接作为修改请求；
- 所有单地址 SQL 同时包含当前认证主体的 `user_id` 和 `deleted_at IS NULL`；地址不存在、已删除或属于他人均返回 `404 / ERR-005`；
- 每次写操作先锁定当前有效用户行，默认清除与设置在同一事务完成；数据库生成列唯一键继续作为最终一致性防线；
- 同一用户并发设置默认地址可以依次成功，但事务结束后只能保留一个有效默认地址；任一写入失败时整笔切换回滚；
- 收件人最长 50 字符、手机号为 11 位大陆手机号、地区代码仅允许 1-16 位字母/数字/下划线/连字符、详细地址最长 200 字符、标签最长 32 字符。

### 5.7 展示字典

`GET /api/v1/dictionaries/{typeCode}/items` 是公开只读端点，用于消费者端和管理端把稳定英文 code 映射为展示名称。一次请求只读取一个有界字典，因此不分页。

响应的 `data` 示例：

```json
{
  "typeCode": "PRODUCT_STATUS",
  "typeName": "Product status",
  "description": null,
  "items": [
    {"code": "DRAFT", "name": "Draft", "sortOrder": 10},
    {"code": "PENDING_REVIEW", "name": "Pending review", "sortOrder": 20}
  ]
}
```

约束：

- `typeCode` 为 1-64 位字母开头的字母、数字或下划线，服务端统一转为大写；
- 只返回 `enabled=1` 的字典类型和字典项，按 `sort_order`、`item_code`、`id` 稳定排序；
- 类型不存在或已停用统一返回 `404 / ERR-005`，停用项不进入响应，但不会改变历史业务记录中的 code；
- MySQL 是事实源，Redis key 为 `smart-mall:catalog:dictionary:v1:{typeCode}`，默认 TTL 10 分钟，可通过 `DICTIONARY_CACHE_TTL` 配置；
- Redis 缺失、内容损坏或读写异常时回源 MySQL；损坏缓存会被清理，缓存故障不改变 API 数据语义；
- 响应不暴露数据库 ID、启停标志或 `ext_json` 内部扩展配置；字典管理写接口和提交后失效在后续 Day 16 管理切片实现。

### 5.8 公开分类树

`GET /api/v1/categories` 是公开只读端点，返回消费者端目录导航使用的完整启用分类树。分类最多 5 层，数据量有界，因此不分页。

响应的 `data` 示例：

```json
[
  {
    "id": "2100000000000000000",
    "code": "DIGITAL",
    "name": "数码",
    "level": 1,
    "children": [
      {
        "id": "2100000000000000001",
        "code": "MOBILE_PHONE",
        "name": "手机",
        "level": 2,
        "children": []
      }
    ]
  }
]
```

约束：

- 只返回 `status='ENABLED'` 且 `deleted_at IS NULL` 的分类；
- 节点只有在从根到自身的完整祖先链均可见时才进入响应，停用或软删除父节点的后代不会被提升为根节点；
- 同级按 `sort_order`、`name`、`category_code`、`id` 稳定排序；
- 数据库 BIGINT ID 在 JSON 中使用字符串，避免 JavaScript 整数精度丢失；
- 响应不暴露 `path`、`sortOrder`、`status`、`version` 和删除时间；
- 空目录返回 `200` 和空数组；检测到重复 ID、循环或超过 5 层的数据损坏时返回 `500 / ERR-017`，且不会无限递归；
- MySQL 是事实源；本切片不引入缓存，后续分类管理写接口也不需要处理缓存失效。

### 5.9 后台分类列表

`GET /api/v1/admin/categories` 返回 B02 管理页使用的扁平分类列表，要求 Bearer JWT 和
`catalog:manage` 权限。未认证返回 `401 / ERR-004`，缺少权限返回 `403 / ERR-003`。

响应的 `data` 节点示例：

```json
{
  "id": "2100000000000000000",
  "parentId": null,
  "code": "DIGITAL",
  "name": "数码",
  "level": 1,
  "sort": 10,
  "enabled": true,
  "productCount": 12,
  "version": 3
}
```

约束：

- 返回启用和停用但未软删除的分类，供管理页展示和编辑；
- `productCount` 统计当前分类直接关联且未软删除的商品，不递归汇总子分类；
- `version` 是后续修改接口的乐观锁版本，前端不得自行递增；
- 按 `sort_order`、`name`、`category_code`、`id` 稳定排序；
- ID 使用字符串，`parentId` 对根分类为 `null`；

### 5.10 后台分类新增与修改

以下写接口要求 Bearer JWT 和 catalog:manage 权限。写接口不允许客户端直接设置
status，新分类默认 DISABLED，启停用留给后续状态切片。

#### 创建

POST /api/v1/admin/categories 成功返回 201，并通过 Location 返回新资源地址。

    {
      "code": "DIGITAL",
      "name": "数码",
      "parentId": null,
      "sort": 10
    }

- code trim 后转大写，必须匹配 [A-Z][A-Z0-9_]{0,63} 且全局唯一；
- name trim 后长度为 1-128；sort 缺省为 0 且必须为非负整数；
- parentId 为字符串 ID 或 null；父分类必须存在且未软删除；
- level 由父分类计算，根为 1，最大为 5；path 由服务端维护；
- 创建成功的 version 为 0、enabled 为 false。

#### 修改

PATCH /api/v1/admin/categories/{categoryId} 成功返回 200。请求必须携带旧
version，code 不可修改；name、sort 和 parentId 可选，至少提供一个可修改字段。
省略 parentId 表示保持原父级，显式传 null 表示移动到根。

    {
      "name": "智能数码",
      "parentId": "2100000000000000000",
      "sort": 20,
      "version": 3
    }

- 目标不存在返回 404 / ERR-005；
- 版本不匹配或唯一编码冲突返回 409 / ERR-006；
- 父级不存在返回 404 / ERR-005；自身或后代不能成为父级，层级超过 5 返回
  422 / ERR-007；
- 移动父级时在同一事务内重算所有后代的 level/path，并递增受影响后代的
  version；失败整体回滚；
- 业务状态、软删除和商品引用阻断不在本切片开放。

### 5.11 后台分类启停用与软删除

以下写接口要求 Bearer JWT 和 `catalog:manage` 权限，均使用 `version` 做乐观锁校验。

#### 启停用

`PATCH /api/v1/admin/categories/{categoryId}/status`

请求结构：

```json
{
  "enabled": true,
  "version": 3
}
```

- `enabled=true` 时，从根到当前节点的完整祖先链必须存在、未软删除且均为 `ENABLED`；否则返回 `422 / ERR-007`；
- 停用节点时，节点下不得存在仍为 `ENABLED` 的未软删除后代，必须先停用后代；
- 状态变更在事务内递增当前节点 `version`；版本不匹配返回 `409 / ERR-006`；
- 启停用不会自动级联改变子分类状态，避免未经确认的大范围目录变更。

#### 软删除

`DELETE /api/v1/admin/categories/{categoryId}?version=3`

- 只执行软删除（写入 `deleted_at` 并置为 `DISABLED`），成功返回 `204 No Content`；
- 目标必须已经停用；存在未软删除子分类或未软删除商品引用时返回 `422 / ERR-007`，前端应展示迁移/下架提示；
- 版本不匹配返回 `409 / ERR-006`，不存在或已软删除返回 `404 / ERR-005`；
- 不修改已发布 Flyway 迁移，数据库外键 `RESTRICT` 继续作为物理删除的最后防线。

### 5.12 后台品牌列表

`GET /api/v1/admin/brands` 返回 B02 品牌管理页使用的扁平品牌列表，要求 Bearer JWT 和
`catalog:manage` 权限。响应仍使用统一成功包装：

```json
{
  "code": "0",
  "message": "success",
  "data": [
    {
      "id": "9600001",
      "code": "TEST_BRAND_A",
      "name": "Alpha brand",
      "logoFileId": null,
      "description": "Alpha description",
      "sort": 10,
      "enabled": true,
      "productCount": 1,
      "version": 1
    }
  ]
}
```

约束：

- 只返回 `deleted_at IS NULL` 的品牌；停用品牌仍返回，`enabled=false`；
- `productCount` 只统计直接关联该品牌且 `deleted_at IS NULL` 的商品，不递归或按商品状态过滤；
- 排序固定为 `sort_order ASC, name ASC, brand_code ASC, id ASC`，不接受客户端排序字段；
- `id` 和非空 `logoFileId` 使用字符串，避免 BIGINT 在 JavaScript 中发生精度损失；
- 启停用和删除需在后续切片分别冻结权限、乐观锁和引用阻断规则。

### 5.13 后台品牌新增与修改

以下写接口要求 Bearer JWT 和 `catalog:manage` 权限。品牌编码是全局、永久业务标识，
创建后不可修改；软删除记录仍占用编码，避免订单快照、审计和搜索读模型产生歧义。

#### 新增品牌

`POST /api/v1/admin/brands`

```json
{
  "code": "ACME",
  "name": "Acme",
  "description": "Brand description",
  "sort": 10
}
```

- `code` 去除首尾空格并转为大写，必须匹配 `[A-Z][A-Z0-9_]{0,63}`；
- `name` 去除首尾空格后长度为 1 到 128；
- `description` 可省略或为 `null`，非空时去除首尾空格，最长 1000；空字符串按 `null` 保存；
- `sort` 可省略，默认 0，必须大于或等于 0；
- 新品牌默认 `DISABLED`、`version=0`，必须通过后续状态接口显式启用；
- 编码与现有或已软删除品牌冲突时返回 `409 / ERR-006`；
- 成功返回 `201 Created`，`Location` 指向 `/api/v1/admin/brands/{brandId}`。

#### 修改品牌

`PATCH /api/v1/admin/brands/{brandId}`

```json
{
  "name": "Acme updated",
  "description": null,
  "sort": 20,
  "version": 0
}
```

- `name`、`description`、`sort` 至少提供一项；`code`、状态和 logo 不在本接口修改；
- `description=null` 或空字符串用于清空简介，省略该字段则保持原值；
- `version` 必填并使用乐观锁，成功后递增 1；旧版本返回 `409 / ERR-006`；
- 不存在或已软删除的品牌返回 `404 / ERR-005`；非法 `brandId`、字段类型或长度返回 `400 / ERR-001`；
- `logoFileId` 暂不接受写入；待文件状态、用途和归属校验契约冻结后再开放，避免仅凭外键绕过文件生命周期。

### 5.14 后台品牌启停用与软删除

以下接口要求 Bearer JWT 和 `catalog:manage` 权限，并使用 `version` 做乐观锁校验。

#### 启停用

`PATCH /api/v1/admin/brands/{brandId}/status`

```json
{
  "enabled": false,
  "version": 0
}
```

- 启用只改变品牌状态，不自动修改商品状态；
- 停用时若存在未软删除且 `status='ON_SALE'` 的商品，返回 `422 / ERR-007`，必须先下架商品；草稿或已下架商品关联不阻断停用；
- 状态修改在事务内锁定品牌行并递增 `version`；版本不匹配返回 `409 / ERR-006`；
- 不存在或已软删除的品牌返回 `404 / ERR-005`。

#### 软删除

`DELETE /api/v1/admin/brands/{brandId}?version=3`

- 目标必须已经停用；
- 存在任意未软删除商品引用时返回 `422 / ERR-007`，必须先迁移商品或清理商品引用；
- 只写入 `deleted_at`、保持 `DISABLED` 并递增版本，成功返回 `204 No Content`；
- 版本不匹配返回 `409 / ERR-006`，不存在或已软删除返回 `404 / ERR-005`；
- 不执行物理删除，品牌编码继续永久占用，数据库外键 `RESTRICT` 作为最后防线。

### 5.15 后台属性字典

#### 5.15.1 属性列表

`GET /api/v1/admin/attributes` 返回 B02 属性管理使用的属性主数据列表，要求 Bearer JWT 和
`catalog:manage` 权限。响应使用统一成功包装：

```json
{
  "code": "0",
  "message": "success",
  "data": [
    {
      "id": "9700001",
      "code": "COLOR",
      "name": "Color",
      "valueType": "OPTION",
      "optionJson": ["Black", "Silver"],
      "enabled": true
    }
  ]
}
```

约束：

- 返回启用和停用属性，`enabled` 由 `mall_attribute.status` 映射；
- `valueType` 只可能为 `TEXT`、`NUMBER`、`BOOLEAN` 或 `OPTION`；
- `optionJson` 保持数据库 JSON 类型，不转换为 JSON 字符串；`unit` 或 `optionJson` 为空时按全局响应规则省略对应字段；
- 排序固定为 `attribute_code ASC, id ASC`，不接受客户端排序字段；
- `id` 使用字符串，避免 BIGINT 在 JavaScript 中发生精度损失；
- 本接口只返回属性主数据，不返回分类绑定中的 `required_flag`、`sku_flag` 和 `sort_order`；分类属性模板在独立契约中定义；
- 本列表不返回分类绑定标记，也不改变属性状态。

#### 5.15.2 新增属性

`POST /api/v1/admin/attributes` 要求 Bearer JWT 和 `catalog:manage` 权限。请求示例：

```json
{
  "code": "COLOR",
  "name": "Color",
  "valueType": "OPTION",
  "options": ["Black", "Silver"]
}
```

成功返回 `201 Created`，`Location` 指向 `/api/v1/admin/attributes/{attributeId}`，响应体为
5.15.1 中的属性响应结构。约束：

- `code` trim 后转大写，必须匹配 `[A-Z][A-Z0-9_]{0,63}`，且全局唯一；
- `name` trim 后长度为 1-128；`unit` 可省略，trim 后空字符串按 `null` 存储，最长 32；
- `valueType` 不区分大小写接收，存储为 `TEXT`、`NUMBER`、`BOOLEAN` 或 `OPTION`；
- `OPTION` 必须提供 1-100 个 `options`，每项 trim 后长度为 1-64，且 trim 后不得重复；
- 非 `OPTION` 不得提供非空 `options`；合法选项序列化至 `option_json`；
- 新建属性默认为 `ENABLED`；编码重复返回 `409 / ERR-006`，其他校验失败返回 `400 / ERR-001`；
- 本切片不实现属性修改、启停用或删除；这些操作需先解决并发版本和商品/SKU 引用阻断。

### 5.16 后台分类属性模板列表

`GET /api/v1/admin/categories/{categoryId}/attributes` 返回 B02 分类属性模板，要求 Bearer JWT 和
`catalog:manage` 权限。响应使用统一成功包装：

```json
{
  "code": "0",
  "message": "success",
  "data": [
    {
      "attributeId": "9710002",
      "code": "COLOR",
      "name": "Color",
      "valueType": "OPTION",
      "optionJson": ["Black", "Silver"],
      "required": true,
      "sku": true,
      "sortOrder": 20
    }
  ]
}
```

约束：

- 只返回指定分类的 `mall_category_attribute` 绑定；不递归读取父分类，也不返回未绑定属性；
- `required`、`sku` 和 `sortOrder` 分别映射 `required_flag`、`sku_flag` 和 `sort_order`；
- 排序固定为 `sort_order ASC, attribute_code ASC, attribute_id ASC`，不接受客户端排序字段；
- `attributeId` 使用字符串，`optionJson` 保持 JSON 数组/对象结构；空的可选字段按全局响应规则省略；
- 分类不存在或已软删除返回 `404 / ERR-005`，非法 `categoryId` 返回 `400 / ERR-001`；
- 本接口只读，不修改绑定、解绑，也不改变属性主数据状态。

### 5.16.2 新增分类属性模板绑定

`POST /api/v1/admin/categories/{categoryId}/attributes` 新增一个分类与属性的模板绑定，要求
Bearer JWT 和 `catalog:manage` 权限。请求示例：

```json
{
  "attributeId": "9710005",
  "required": true,
  "sku": false,
  "sortOrder": 30
}
```

成功返回 `201 Created`，`Location` 指向
`/api/v1/admin/categories/{categoryId}/attributes/{attributeId}`，响应体使用 5.16.1 的单项
属性模板结构。约束：

- `categoryId` 和 `attributeId` 必须是无符号整数；分类必须存在且未软删除，属性必须存在；
- `required`、`sku` 和 `sortOrder` 必填，`sortOrder` 必须为非负整数；
- 同一分类与属性的绑定已存在时返回 `409 / ERR-006`；数据库唯一键作为并发重复创建的最终兜底；
- 本接口只新增绑定，不覆盖已有绑定，不修改、不解绑、不审核，也不处理商品属性或 SKU 规格引用阻断；
- 绑定写入在单个事务中完成，创建后返回数据库中的完整绑定字段。

### 5.17 公开品牌筛选值

`GET /api/v1/brands` 匿名可访问，返回当前公开商品目录可使用的品牌名称：

```json
{
  "code": "0",
  "message": "success",
  "data": ["Apple", "Sony"]
}
```

约束：

- 只返回 `ENABLED`、未软删除且至少关联一个未软删除 `ON_SALE` 商品的品牌；
- 排序固定为 `sort_order ASC, name ASC, brand_code ASC, id ASC`，重复名称只返回一次；
- 无可用品牌时返回空数组，不返回停用、软删除或只有非在售商品的品牌；
- 本接口仅为当前 C 端品牌名称筛选契约，不返回后台管理字段，也不替代后续 Elasticsearch 聚合筛选。

### 5.18 公开商品媒体短时访问

`GET /api/v1/files/{fileId}/content` 匿名可访问，但只允许读取公开在售商品当前引用的有效媒体。
成功时返回 `307 Temporary Redirect`，`Location` 是有效期 5 分钟的 MinIO GET 预签名 URL，
并返回 `Cache-Control: no-store`。

约束：

- `fileId` 必须是无符号整数；非法值返回 `400 / ERR-001`；
- 文件必须为未软删除的 `ACTIVE / PRODUCT_MEDIA`，并由至少一个未软删除 `ON_SALE` 商品通过 `mall_product_media` 引用；
- 不满足公开可见性时统一返回 `404 / ERR-005`，不泄露文件是否存在、状态、bucket 或 object key；
- MinIO 未启用或签名失败时返回 `503 / ERR-009`，不返回数据库对象路径，也不降级为公开桶；
- 客户端不能提交 bucket、object key、有效期或响应头覆盖参数；本接口不提供任意文件下载；
- 本切片只提供公开商品媒体读取，不代表上传、知识文件、售后附件和删除生命周期已经完成。

### 5.19 公开商品详情

`GET /api/v1/products/{productId}` 匿名可访问。成功时返回与 C 端 `ProductDetail` 对齐的商品、
图片、参数、SKU、规格轴和库存提示聚合；不存在、已删除或非 `ON_SALE` 商品统一返回
`404 / ERR-005`。

关键口径：

- `productId` 必须是无符号整数；非法值返回 `400 / ERR-001`；
- 只返回未删除的 `ENABLED` SKU，详情展示价取这些 SKU 的最低 `sale_price`；
- SKU `stockHint` 为全部 `ENABLED` 仓库 `available_qty` 的求和，停用仓库不计入；该值仅为低时效公开提示，购物车、结算和建单必须重新读取 MySQL 并按履约规则校验；
- 图片只返回 `/api/v1/files/{fileId}/content` 受控路径，且只包含 `ACTIVE / PRODUCT_MEDIA / IMAGE`，不返回 bucket、object key 或预签名地址；
- `description` 当前承载数据库 `detail_html` 字符串，C 端按文本转义显示；后台商品写接口完成前，不宣称已落实富文本白名单入库清洗；
- `usageSummary` 当前返回空字符串，不从知识库或模型伪造使用说明；`servicePolicy` 只返回商品表已有字段；
- 属性、SKU、规格轴和图片均使用服务端固定排序，不接受客户端 SQL、排序表达式或库存范围参数。

### 5.20 公开商品目录分页

`GET /api/v1/products` 匿名可访问，用于首页和分类浏览的 MySQL 目录事实读取，不承担关键词、
相关性、联想或混合检索。成功响应示例：

```json
{
  "code": "0",
  "message": "success",
  "data": {
    "items": [
      {
        "id": "9740011",
        "title": "无线耳机",
        "brand": "Acme",
        "price": "899.00",
        "cover": "/api/v1/files/9740031/content",
        "onSale": true,
        "categoryId": "9740002",
        "categoryName": "耳机",
        "subtitle": "主动降噪",
        "defaultSkuId": "9740021"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 20
  }
}
```

查询参数与约束：

- `categoryId` 可选，必须是当前支持范围内的无符号整数；命中启用分类时包含该分类及其后代分类；不存在、停用或删除分类返回空页；
- `brand` 可选，去除首尾空格后按启用品牌名称精确匹配，最长 128 个字符；
- `minPrice`、`maxPrice` 可选，必须是非负且最多两位小数的十进制数，按商品有效 SKU 最低价筛选，且最小价不能大于最大价；
- `sort` 可选，只允许 `relevance`、`price_asc`、`price_desc`；目录场景中的 `relevance` 只是稳定默认目录顺序，不宣称为搜索相关性；
- `page` 从 1 开始，最大 10000，默认 1；`size` 范围 1 到 100，默认 20；
- `onSaleOnly` 仅为 C 端兼容参数，只允许省略、`true` 或 `1`；公开目录始终只返回在售商品；
- 非空 `q` 返回 `400 / ERR-001`，关键词检索必须使用 `GET /api/v1/search/products`，禁止静默降级为 MySQL 模糊搜索；
- 只返回未删除 `ON_SALE` 商品，商品所属分类必须启用且未删除，并且至少存在一个未删除 `ENABLED` SKU；
- `price` 为有效 SKU 最低售价；`defaultSkuId` 仅在某个有效 SKU 于启用仓库存在可用库存时返回；
- `cover` 只使用 `ACTIVE / PRODUCT_MEDIA / IMAGE` 文件并返回受控访问路径；没有有效图片时返回空字符串，不泄露对象存储元数据；
- 本接口不返回库存数量，加入购物车、结算和建单仍须读取 MySQL 实时库存；所有排序表达式由服务端固定映射，客户端值不会拼接到 SQL。

### 5.21 后台商品分页

`GET /api/v1/admin/products` 需要 Bearer JWT 和 `catalog:manage` 权限，用于 B03 商品列表。
成功响应的 `data` 结构如下：

```json
{
  "items": [
    {
      "id": "9750012",
      "productNo": "P202609270001",
      "title": "无线耳机",
      "brand": "Acme",
      "cover": "/api/v1/files/9750030/content",
      "categoryId": "9750002",
      "categoryName": "耳机",
      "skuCount": 2,
      "status": "ON_SALE",
      "mysqlVersion": 7,
      "esVersion": 5,
      "updatedAt": "2026-09-27T12:00:00",
      "price": "199.00"
    }
  ],
  "total": 1,
  "page": 1,
  "size": 20
}
```

查询参数与约束：

- `q` 可选，最长 200 个字符，在后台目录事实中匹配商品标题、商品编号、品牌名称或商品 ID；所有值均使用参数绑定；
- `categoryId` 可选，包含当前分类及后代分类；不存在或已删除分类返回空页；
- `status` 可选，只允许 `DRAFT`、`PENDING_REVIEW`、`ON_SALE`、`OFF_SALE`；
- `page` 从 1 开始，最大 10000，默认 1；`size` 范围 1 到 100，默认 20；
- 固定按 `updated_at DESC, id DESC` 排序，暂不接受客户端排序表达式；
- 后台列表可见所有未软删除商品状态，不要求分类或品牌处于启用状态；软删除商品不返回；
- `skuCount` 统计未软删除 SKU，`price` 是这些 SKU 的最低售价；无 SKU 时数量为 0、价格为 `0.00`；
- `mysqlVersion` 对应商品乐观锁 `version`，`esVersion` 对应 `search_version`，仅用于展示同步差异；
- `cover` 仅返回受权限保护的 `/api/v1/admin/files/{fileId}/content`，不返回 bucket、object key 或文件存储元数据；
- 本接口是后台目录管理查询，不替代公开的 Elasticsearch 商品搜索接口。

### 5.22 后台商品详情

`GET /api/v1/admin/products/{productId}` 需要 Bearer JWT 和 `catalog:manage` 权限，用于 B04
商品编辑初始化。不存在或已软删除商品返回 `404 / ERR-005`，非法 `productId` 返回
`400 / ERR-001`。

响应与管理端 `AdminProductDetail` 对齐，并额外保留后续写入所需的版本字段：

- 返回草稿、待审核、在售和下架商品，不要求关联分类或品牌处于启用状态；
- 基础信息包含商品编号、标题、副标题、品牌、分类、卖点、详情、服务政策、状态、发布时间、
  `mysqlVersion`、`esVersion` 和更新时间；
- `usageSummary` 当前固定为空字符串，不从知识库或模型伪造商品使用摘要；
- 返回全部未软删除 SKU，包括停用 SKU；每个 SKU 包含编码、条码、规格、售价、市场价、重量、
  启用状态、SKU 版本和库存提示；
- SKU `stockHint` 只汇总启用仓库的 `available_qty`，用于后台提示，不作为结算或建单库存事实；
- `specAxes` 从当前未软删除 SKU 的规格值按固定顺序装配；
- `media` 仅包含未删除的 `ACTIVE / PRODUCT_MEDIA` 关联，保留 fileId、类型、主图标记、排序和替代文本；
- `cover`、`images` 和 `media[].url` 均使用受保护的
  `/api/v1/admin/files/{fileId}/content`，不泄露 bucket、object key 或预签名 URL；
- `description` 当前承载 `detail_html` 字符串，管理端按文本编辑；富文本写入白名单清洗将在商品写接口切片落实。

### 5.23 后台商品媒体短时访问

`GET /api/v1/admin/files/{fileId}/content` 需要 Bearer JWT 和 `catalog:manage` 权限。仅允许访问
未软删除商品当前引用的未删除 `ACTIVE / PRODUCT_MEDIA` 文件；成功时返回
`307 Temporary Redirect`，`Location` 为有效期 5 分钟的 MinIO GET 预签名 URL，并返回
`Cache-Control: no-store`。

约束：

- 未登录返回 401，已登录但缺少 `catalog:manage` 返回 403；
- 非法 `fileId` 返回 `400 / ERR-001`，不存在、不可用、类型不符或未被有效商品引用统一返回
  `404 / ERR-005`；
- 草稿、待审核、在售和下架商品的有效媒体均可由授权商品运营访问；公开文件端点仍只允许在售商品媒体；
- MinIO 未启用或签名失败返回 `503 / ERR-009`，禁止降级为公开桶或返回数据库对象路径。

### 5.24 后台商品草稿创建

`POST /api/v1/admin/products` 需要 Bearer JWT 和 `catalog:manage` 权限，用于创建商品基础信息
草稿。操作者从 JWT subject 解析并写入 `created_by`、`updated_by`，客户端不能传入审计人。

请求体：

```json
{
  "productNo": "P202609280001",
  "categoryId": "9750002",
  "brandId": "9750003",
  "title": "无线耳机",
  "subtitle": "轻量降噪",
  "sellingPoints": ["主动降噪", "长续航"],
  "description": "纯文本商品详情",
  "servicePolicy": "七天无理由"
}
```

约束：

- `productNo` 去除首尾空格并转大写，格式为 `[A-Z0-9][A-Z0-9_-]{0,31}`，全局唯一；重复编号返回
  `409 / ERR-006`，软删除商品的编号也不会复用；
- `categoryId` 必须引用未软删除分类；`brandId` 可为空，非空时必须引用未软删除品牌；不存在或已删除
  的引用返回 `404 / ERR-005`；
- 标题为 1-200 个字符，副标题最多 255 个字符；卖点最多 20 个，每项去除首尾空格后必须为 1-200
  个字符且不能重复；
- `description` 和 `servicePolicy` 当前只接受纯文本，包含 `<` 或 `>` 返回 `400 / ERR-001`。富文本
  白名单清洗不在本切片宣称完成；
- 创建只产生 `DRAFT` 商品，`version=0`，不创建 SKU、媒体、审核记录或 Outbox 事件；
- 成功返回 `201`、`Location: /api/v1/admin/products/{productId}` 和完整后台详情 DTO。

### 5.25 后台商品基础信息更新

`PATCH /api/v1/admin/products/{productId}` 需要 Bearer JWT 和 `catalog:manage` 权限。请求必须携带
当前 `version`；成功后商品版本递增 1，响应返回更新后的完整后台详情 DTO。

可更新字段为 `categoryId`、`brandId`、`title`、`subtitle`、`sellingPoints`、`description` 和
`servicePolicy`。未提供的字段保持原值；`brandId`、`subtitle`、`sellingPoints`、`description`、
`servicePolicy` 可显式传 `null` 清空。`productNo`、`status`、SKU、媒体和 `search_version` 不在此接口修改。

约束：

- 版本不匹配或并发更新影响行数为 0 返回 `409 / ERR-006`，不会覆盖已提交的新值；
- 商品不存在或已软删除返回 `404 / ERR-005`；分类/品牌引用和文本字段遵循 5.24 的同一校验规则；
- 更新在一个事务内完成，`updated_by` 使用当前 JWT subject，`created_by`、商品编号和审核状态保持不变；
- 此切片不写商品属性、SKU 规格、媒体关联、审计或事务 Outbox，后续聚合保存切片必须明确更大的事务边界。

### 5.26 后台商品 SKU 写入

以下接口均需要 Bearer JWT 和 `catalog:manage` 权限：

```text
POST   /api/v1/admin/products/{productId}/skus
PUT    /api/v1/admin/products/{productId}/skus/{skuId}
DELETE /api/v1/admin/products/{productId}/skus/{skuId}?version=2&productVersion=7
```

创建请求示例：

```json
{
  "skuCode": "EARPHONE-BLACK",
  "barcode": "690000000001",
  "specs": [
    {"attributeId": 9780002, "value": "Black"},
    {"attributeId": 9780003, "value": "M"}
  ],
  "salePrice": "599.00",
  "marketPrice": "699.00",
  "weightGrams": 350,
  "enabled": true,
  "sort": 0,
  "productVersion": 7
}
```

`PUT` 是 SKU 全量替换，字段与创建相同，并额外要求 SKU 的 `version`；`enabled`、`sort`、
`version` 和 `productVersion` 在替换时必填。`barcode`、`marketPrice` 可为 `null`。创建成功返回
201 和 `Location`，替换成功返回 200；两者都返回更新后的完整后台商品详情，使客户端同时取得新的
商品版本和 SKU 版本。删除成功返回 204。

约束：

- 当前只允许修改 `DRAFT` 或 `OFF_SALE` 商品；`PENDING_REVIEW`、`ON_SALE` 返回
  `422 / ERR-007`，避免在状态机和事务 Outbox 完成前产生未同步的公开读模型；
- 商品写入先锁定商品行并校验 `productVersion`，更新 SKU 时再校验 SKU `version`；任一版本冲突
  返回 `409 / ERR-006`，整个事务回滚；
- `skuCode` 去除首尾空白并转大写，格式为 `[A-Z0-9][A-Z0-9_-]{0,63}`，全局唯一；非空条码
  同样全局唯一；软删除记录的编码和条码不复用；
- `salePrice` 必填，`marketPrice` 可空；价格使用十进制字符串，范围为
  `0..9999999999.99` 且最多两位小数，禁止使用浮点数计算；重量和排序必须为非负整数；
- 每个规格属性必须来自商品所属分类中 `sku_flag=1` 的属性模板，不能重复属性；模板中
  `required_flag=1` 的规格必须全部提交；单规格值最多 255 个字符；
- `OPTION` 值必须属于属性选项，`NUMBER` 和 `BOOLEAN` 按类型规范化；规格按模板顺序和属性 ID
  生成稳定 JSON，再以 SHA-256 生成 `spec_hash`；同一商品的重复规格组合返回 `409 / ERR-006`；
- 创建、替换和删除均在一个事务中更新 SKU、`mall_sku_spec` 和商品聚合版本；操作者从 JWT
  subject 写入商品 `updated_by`；
- 删除前 SKU 必须已停用；被 `mall_order_item` 引用的 SKU 禁止删除并返回 `422 / ERR-007`，
  只能保持 `DISABLED`；未交易 SKU 使用软删除，历史 SKU 编码、条码和规格组合继续保留；
- 本切片不创建库存、不修改媒体、不推进商品状态，也不写审计或事务 Outbox。

### 5.27 后台商品媒体关联写入

以下接口均需要 Bearer JWT 和 `catalog:manage` 权限：

```text
POST   /api/v1/admin/products/{productId}/media
PUT    /api/v1/admin/products/{productId}/media/{fileId}
DELETE /api/v1/admin/products/{productId}/media/{fileId}?productVersion=8
```

创建请求示例：

```json
{
  "fileId": "9790021",
  "mediaType": "IMAGE",
  "main": true,
  "sort": 0,
  "altText": "Black wireless earphone",
  "productVersion": 7
}
```

`PUT` 是当前文件关联的全量替换，请求字段与创建相同但不再提交 `fileId`。创建成功返回 201 和
`Location`；替换成功返回 200；两者均返回更新后的完整后台商品详情，使客户端取得新的商品版本。
解除关联成功返回 204。

约束：

- 当前只允许修改 `DRAFT` 或 `OFF_SALE` 商品；`PENDING_REVIEW`、`ON_SALE` 返回
  `422 / ERR-007`，避免绕过后续发布状态机和事务 Outbox；
- 每次写入先锁定商品聚合并校验 `productVersion`；版本冲突返回 `409 / ERR-006`，关联、主图
  切换和商品版本更新在同一数据库事务内完成；
- `fileId` 必须指向未软删除的 `ACTIVE / PRODUCT_MEDIA` 文件；不存在、未激活、业务类型不符或
  已删除统一返回 `404 / ERR-005`；同一文件不能重复绑定到同一商品；
- `mediaType` 只接受 `IMAGE`、`VIDEO`、`DOCUMENT`，并必须与文件 `content_type` 一致：图片为
  `image/*`，视频为 `video/*`，文档当前仅接受 `application/pdf`；
- 只有 `IMAGE` 可以成为主媒体；切换主图时在同一事务内清除旧主图并设置新主图，数据库生成列
  唯一索引继续作为并发兜底，保证每个商品至多一张主图；
- `sort` 必须为非负整数，`altText` 去除首尾空白后最长 255 个字符，空白值按 `null` 保存；
- 解除关联只删除 `mall_product_media` 记录，不直接删除 `sys_file_object` 或 MinIO 对象，避免文件
  同时被其他商品引用或数据库回滚后对象已丢失；孤儿文件回收由后续独立生命周期任务负责；
- 本切片只绑定已经 ACTIVE 的文件；MinIO 上传、扩展名/MIME/大小/内容签名/hash 校验和失败补偿
  属于紧随其后的独立上传切片。

### 5.28 后台商品媒体私有上传

`POST /api/v1/admin/files/product-media` 需要 Bearer JWT 和 `catalog:manage` 权限，请求类型为
`multipart/form-data`，文件字段固定为 `file`。成功返回 201：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "fileId": "198000000000000001",
    "originalName": "earphone-cover.png",
    "contentType": "image/png",
    "sizeBytes": 58231,
    "sha256": "2b7d...64位小写十六进制",
    "status": "ACTIVE"
  }
}
```

约束：

- 单文件最大 10 MiB，只接受 PNG、JPEG、WebP、MP4 和 PDF；SVG、HTML、脚本及其他格式拒绝；
- 服务端联合校验原始文件名、扩展名、请求声明 MIME、实际字节数和文件头内容签名，任一不一致返回
  `422 / ERR-007`；缺少 `file` 字段返回 `400 / ERR-001`；
- 原始文件名最长 255 个字符，禁止路径分隔符和控制字符；MinIO 对象键由服务端使用 UTC 年月和
  随机 UUID 生成，客户端不能提交 bucket 或 object key；
- 文件流先写入受控临时文件，同时按实际字节计算 SHA-256；响应和数据库只返回/保存 hash，不把
  文件转为 Base64，也不在日志中输出内容、对象键或存储凭证；
- 元数据先以 `UPLOADING / PRODUCT_MEDIA` 写入数据库，再上传私有 MinIO 桶；对象写入成功后状态
  转为 `ACTIVE`，只有 ACTIVE 文件可以绑定商品；
- MinIO 写入失败时元数据转为 `FAILED` 并返回 `503 / ERR-009`；对象写入成功但数据库激活失败时
  尝试删除对象并保留 FAILED 元数据，补偿失败写错误日志供后续对账；
- 数据库和对象存储无法组成原子事务，进程在两个步骤之间崩溃仍可能留下 `UPLOADING` 元数据或
  孤儿对象；后续生命周期任务必须按超时状态和对象清单对账，不能删除已被业务引用的 ACTIVE 文件；
- 上传成功不等于公开可访问。文件必须再通过 5.27 绑定到商品；公开内容端点仍只允许在售商品
  当前引用的 ACTIVE 媒体。

### 5.30 后台商品状态流转与发布门禁

`PATCH /api/v1/admin/products/{productId}/status` 需要 Bearer JWT 和 `catalog:manage` 权限。
请求必须携带目标状态和当前商品版本：

```json
{
  "status": "PENDING_REVIEW",
  "version": 8
}
```

成功返回 `200`，`data.product` 为状态变更后的完整后台商品详情，`data.outboxEventId` 为本次
事务写入的 ULID 事件标识：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "product": {
      "id": "198000000000000001",
      "status": "PENDING_REVIEW",
      "mysqlVersion": 9
    },
    "outboxEventId": "01K6B2J7AJ7FQBRF8QKH8R0PNT"
  }
}
```

只允许以下单向迁移：

| 当前状态 | 唯一允许的目标状态 | 业务动作 |
|---|---|---|
| `DRAFT` | `PENDING_REVIEW` | 提交审核 |
| `PENDING_REVIEW` | `ON_SALE` | 发布上架 |
| `ON_SALE` | `OFF_SALE` | 下架 |
| `OFF_SALE` | `PENDING_REVIEW` | 重新提交审核 |

约束：

- `status` 不区分大小写并去除首尾空白，但只接受上述四个状态；非法值返回
  `400 / ERR-001`；非法状态迁移返回 `422 / ERR-007`；
- 商品不存在或已软删除返回 `404 / ERR-005`；`version` 与当前版本不一致返回
  `409 / ERR-006`，不会覆盖并发请求已经提交的结果；
- 发布为 `ON_SALE` 前，商品分类必须未删除且为 `ENABLED`，必须存在一个未删除的
  `ENABLED` SKU，并且必须存在关联的 ACTIVE / PRODUCT_MEDIA / IMAGE 主图；任一门禁不满足
  返回 `422 / ERR-007`，商品状态、版本、Outbox 和审计均不改变；
- 状态变更使用数据库行锁和乐观版本条件，成功后商品 `version` 递增 1，`updated_by` 使用当前
  JWT subject；首次发布写入 `published_at`，后续重新发布保留首次发布时间；
- 每次成功迁移都在同一 MySQL 事务写入一条 `ops_outbox_event` 和一条
  `PRODUCT_STATUS_CHANGED` 审计。上架事件类型为 `PRODUCT_UPSERT`，其他目标状态为
  `PRODUCT_DELETE`；`aggregate_version` 和 payload 的 `targetVersion` 均为变更后的商品版本；
- Outbox 或审计写入失败时，商品状态和版本必须一起回滚。接口只保证事件已持久化为 `NEW`，
  不保证 Elasticsearch 已同步；Outbox worker、乱序防旧写、重试和死信可见性属于 Day33
  搜索索引切片，不在本接口内同步调用 Elasticsearch。

### 5.31 当前用户购物车

以下接口需要 Bearer JWT、`CUSTOMER` 角色和 `cart:manage-own` 权限：

```text
GET  /api/v1/cart
POST /api/v1/cart/items
PATCH /api/v1/cart/items/{skuId}
DELETE /api/v1/cart/items/{skuId}
```

`POST` 请求体：

```json
{
  "skuId": 88020001,
  "quantity": 2
}
```

`skuId` 和 `quantity` 必填，`skuId` 必须为正整数，单次加购数量只接受 `1..99`。
首次生成该 SKU 购物车行时返回 `201` 并携带
`Location: /api/v1/cart/items/{skuId}`；同 SKU 已存在时按增量合并并返回 `200`。

`PATCH` 请求体：

```json
{
  "quantity": 3,
  "selected": false
}
```

`quantity` 和 `selected` 至少提供一个；`quantity` 是替换后的绝对数量，只接受
`1..99`，`selected` 只接受布尔值。请求体不接受价格、行金额、汇总金额或用户 ID 等
额外字段，出现未知字段返回 `400 / ERR-002`。

查询和所有写操作成功均返回服务端重新查询 MySQL 后的当前完整购物车，`PATCH` 和
`DELETE` 返回 `200`：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "items": [
      {
        "productId": "88010001",
        "skuId": "88020001",
        "title": "Wireless Headphones",
        "skuCode": "DEMO-HEADPHONE-BLACK",
        "specs": {"Color": "Black"},
        "cover": "/api/v1/files/88030001/content",
        "quantity": 2,
        "selected": true,
        "currentPrice": "89.90",
        "availableQuantity": 120,
        "lineAmount": "179.80",
        "valid": true,
        "validity": "VALID"
      }
    ],
    "summary": {
      "lineCount": 1,
      "totalQuantity": 2,
      "selectedQuantity": 2,
      "selectedAmount": "179.80",
      "hasInvalidSelectedItems": false
    }
  }
}
```

约束：

- 用户 ID 只取自 JWT subject，不接受客户端 `userId`；读取空购物车返回空列表，
  不因 GET 创建数据库行；
- 每个用户只允许一个 `ACTIVE` 购物车；加购事务先锁定当前活跃用户，再获取或创建购物车并锁定
  同 SKU 购物车行，并发请求仍由数据库唯一约束兜底；
- 改量、选择和删除同样按“当前活跃用户 -> ACTIVE 购物车 -> 同 SKU 购物车行”顺序加锁；
  目标行不存在、购物车为空或目标行属于其他用户时统一返回 `404 / ERR-005`，不泄露归属信息；
- 加购前必须重新查询 MySQL：分类未删除且已启用、商品未删除且为 `ON_SALE`、
  SKU 未删除且为 `ENABLED`，所有启用仓库 `available_qty` 合计不小于合并后数量；
- 改量以及从未选中改为选中时执行同样的实时可售和库存校验；失效行允许取消选择和删除，
  但不得重新选中或改量，失败返回 `409 / ERR-006` 且原行不被静默删除；
- SKU 不存在返回 `404 / ERR-005`；下架、停用、缺货或库存不足返回
  `409 / ERR-006`；合并后数量超过 99 返回 `422 / ERR-007`，所有失败均回滚本次事务；
- 购物车读取不信任历史展示事实，每次都重新计算当前价格、库存和有效性。稳定有效性为
  `VALID`、`PRODUCT_OFF_SALE`、`SKU_DISABLED`、`OUT_OF_STOCK`、
  `INSUFFICIENT_STOCK`；失效行仍返回，但不计入 `selectedAmount`；
- 价格和金额以两位小数字符串返回，不使用浮点数；封面只返回受控文件内容路径，不暴露
  MinIO bucket、object key 或预签名 URL；
- Day21-Day22 提供登录用户购物车查询、加购、改量、选择和删除。结算预览、
  `previewToken`、建单和库存预占属于 Day23-Day24；游客购物车合并仍为 P1。

### 5.32 结算预览

`POST /api/v1/checkout-previews` 需要 Bearer JWT、`CUSTOMER` 角色和 `order:create` 权限。
请求体只接受本人收货地址 ID：

```json
{
  "addressId": "88100001"
}
```

成功时按选中购物车行重新校验地址归属、SKU/价格/库存，并返回：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "ready": true,
    "previewToken": "url-safe-random-token",
    "expiresAt": "2026-09-29T06:10:00Z",
    "addressId": "88100001",
    "goodsAmount": "179.80",
    "freightAmount": "0.00",
    "payAmount": "179.80",
    "items": [
      {
        "productId": "88010001",
        "skuId": "88020001",
        "title": "Wireless Headphones",
        "cover": "/api/v1/files/88030001/content",
        "specsText": "Color: Black",
        "unitPrice": "89.90",
        "quantity": 2,
        "amount": "179.80",
        "availableQuantity": 120,
        "validity": "VALID"
      }
    ],
    "invalidLines": []
  }
}
```

约束：

- `addressId` 必填且必须为正整数字符串；未知字段返回 `400 / ERR-002`；
- 地址必须属于当前 JWT subject 且未删除，否则统一 `404 / ERR-005`；
- 无选中购物车行返回 `409 / ERR-006`；
- 选中行存在失效项时仍返回 `200`，但 `ready=false`、不签发 `previewToken`，并在
  `invalidLines` 中说明原因；
- 全部可结算时签发短期 `previewToken`（默认 TTL 10 分钟，上限 15 分钟），快照写入 Redis，
  键为 token 的 SHA-256，不落明文 token；运费本切片固定 `0.00`；
- `requireValid(userId, token)` 供后续建单切片校验归属与过期；游客合并、建单落库与库存
  预占不属于本切片。

### 5.33 幂等建单

POST /api/v1/orders 需要 Bearer JWT、CUSTOMER 角色、order:create 权限和
Idempotency-Key 请求头。请求体只携带结算预览令牌、本人地址 ID 和可选备注。

服务端处理顺序固定为：先按当前用户和 Idempotency-Key 查找已存在订单，再校验
previewToken；这样同键同请求重试即使预览已在首次成功后删除，也能返回原订单。
新订单在同一 MySQL 事务中完成地址、SKU、价格、库存二次校验、订单项和地址快照、状态日志、
按 warehouse_id、sku_id 排序锁定库存行、库存预占、库存流水、ORDER_CREATED Outbox
事件和已选购物车行删除。

约束：

- Idempotency-Key 必填，去除首尾空白后长度为 1..64；请求字段未知时返回 400 / ERR-002；
- 地址必须属于当前用户且仍为活动地址；预览地址或地址更新时间变化返回
  409 / ERR-006，地址资源本身不存在仍返回 404 / ERR-005；
- 建单重新读取 MySQL 当前商品、SKU、价格和可售库存，不信任 preview 快照金额；
- 任一 SKU 库存不足时整个事务回滚，不产生订单、订单项、库存预占、库存流水或 Outbox；
- 同一用户同一幂等键且 request hash 相同返回 200，并带
  Idempotent-Replayed: true；同键不同 hash 返回 409 / ERR-006；
- 首次成功返回 201，订单初始状态为 PENDING_PAYMENT，并删除已结算的购物车行；
- previewToken 只持久化 SHA-256 摘要；订单快照包含地址密文、SKU/商品展示事实和金额，
  不依赖后续地址或商品修改；
- 建单响应中的 `addressSnapshot` 始终解密订单地址快照；本人地址后续编辑或软删除不得改变历史订单；
- V6 新迁移扩展 ops_outbox_event 的合法聚合类型和事件类型，V1-V5 保持不变；
- Redis 60 秒锁只用于削峰，MySQL 唯一键和 request hash 才是幂等事实源。

### 5.34 本人订单列表与详情

`GET /api/v1/orders` 和 `GET /api/v1/orders/{orderId}` 需要 Bearer JWT、`CUSTOMER`
角色和 `order:read-own` 权限。查询始终以 JWT subject 作为 `user_id`，不接受客户端
传入 ownerId；订单不存在或不属于当前用户统一返回 `404 / ERR-005`。

列表支持 `status`、`page`、`size` 查询参数：页码从 0 开始，默认 `page=0,size=20`，
`size` 最大 200；`status` 省略或 `ALL` 表示全部，否则只能使用订单状态枚举。排序固定为
`created_at DESC, id DESC`，响应使用标准 `PageResponse`，列表项只包含订单金额、状态和
商品快照摘要，不暴露地址或幂等请求摘要。

详情返回订单金额、商品快照、地址快照和已接受状态时间线；地址、商品名称、规格、单价和
金额均来自订单创建时的不可变快照，不随主数据后续修改。订单状态只允许状态机定义的边：
`PENDING_PAYMENT → PAID/CANCELLED`、`PAID → PICKING/SHIPPED/AFTER_SALE`、
`PICKING → SHIPPED`、`SHIPPED → COMPLETED/AFTER_SALE`、
`AFTER_SALE → COMPLETED/CANCELLED`；查询切片不执行状态变更。

当订单存在已发货的非 `CREATED` 发货单时，详情额外返回消费者可见的 `shipment`；尚未发货
或没有消费者可见物流事件时为 `null`。当前版本只返回订单最新的非 `CREATED` 发货单，事件按
`event_time DESC, id DESC` 排序，并且只包含 `visible_to_user = 1` 的记录：

```json
{
  "shipment": {
    "company": "顺丰速运",
    "trackingNo": "TRACK-FQ-B",
    "events": [
      {
        "status": "SHIPPED",
        "label": "Shipment handed to 顺丰速运",
        "at": "2026-10-07T03:00:54.515Z",
        "actor": "MALL"
      }
    ]
  }
}
```

`actor` 是公开来源标识（例如 `MALL`、`MOCK_LOGISTICS`、`MCP`），数据库内部的物流来源、
备注和不可见事件不直接暴露。该字段只在当前用户通过 `order:read-own` 的 owner 校验后返回；
客服或后台查询使用各自的脱敏管理端契约，不能通过本接口读取他人订单。

### 5.34.1 后台追加物流事件

`POST /api/v1/admin/fulfillment/shipments/{shipmentId}/events` 需要后台 Bearer JWT、
`fulfillment:manage` 和 `order:read-authorized` 权限，并且当前账号必须被授权访问该
发货单所属仓库。发货单必须已经领取（状态不能为 `CREATED`）。请求体如下：

```json
{
  "eventType": "TRANSIT",
  "eventTime": "2026-10-07T04:00:00Z",
  "location": "深圳转运中心",
  "description": "已到达转运中心",
  "visibleToUser": true
}
```

`eventType` 只接受 `PICKED`、`SHIPPED`、`TRANSIT`、`DELIVERED`、`EXCEPTION`；
`eventTime` 不得早于该发货单最新事件，服务端按 `event_time DESC, id DESC` 保持稳定顺序。
`visibleToUser=false` 用于后台内部备注，消费者订单详情不会返回该事件。后台写入的
`source` 固定为 `MALL`，客户端不能伪造物流来源。

首次追加返回 `201 Created`，同一发货单、事件类型、时间、位置、描述、可见性组成的
自然键重复提交返回 `200 OK` 且 `data.replayed=true`，不会产生第二条事件。越权返回
`403 / ERR-003`，时间倒退或未领取发货单返回 `422 / ERR-007`。事件表继续只追加，
本切片不修改 Flyway 迁移，也不推进发货单或订单状态；状态推进由发货事务和后续物流
Mock 切片负责。

### 5.34.2 演示用 Mock 物流事件

`POST /api/v1/admin/fulfillment/shipments/{shipmentId}/mock-events` 仅用于开发/验收演示，
要求 `PLATFORM_ADMIN` 角色和 `fulfillment:manage` 权限。请求体与 5.34.1 相同，服务端将
`source` 固定为 `MOCK_LOGISTICS`，仍执行发货单仓库范围、事件 Schema、时间顺序和自然键
去重校验。普通履约人员、消费者和任意外部 URL 均不能调用该路径；该路径不代表真实物流
供应商接入，也不推进发货单或订单状态。

### 5.35 本人订单模拟支付

`POST /api/v1/payments/mock-pay` 需要 Bearer JWT、`CUSTOMER` 角色、
`order:pay-own` 权限和 `Idempotency-Key` 请求头。请求体只接受本人订单 ID
和模拟结果：

```json
{
  "orderId": "9820000000000101",
  "result": "SUCCESS"
}
```

`result` 只接受 `SUCCESS`、`FAILED`、`CANCELLED`。首次创建支付尝试返回
`201`、`Idempotent-Replayed: false` 和
`Location: /api/v1/orders/{orderId}/payment`；相同幂等键与相同请求摘要
重放返回 `200` 和 `Idempotent-Replayed: true`。

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "id": "9820000000000201",
    "paymentNo": "P9820000000000201",
    "orderId": "9820000000000101",
    "method": "MOCK",
    "status": "SUCCESS",
    "amount": "99.90",
    "externalTxnNo": "MOCK-P9820000000000201",
    "responseCode": "MOCK_SUCCESS",
    "paidAt": "2026-10-01T10:00:00Z",
    "createdAt": "2026-10-01T10:00:00Z",
    "updatedAt": "2026-10-01T10:00:00Z"
  }
}
```

`GET /api/v1/orders/{orderId}/payment` 需要 `CUSTOMER` 角色和 `order:read-own`
权限，返回本人订单最新一次支付尝试。订单不存在、不属于当前用户或尚无
支付记录时统一返回 `404 / ERR-005`。

约束：

- 用户 ID 只取自 JWT subject，客户端不得传入 ownerId；支付金额只从订单
  `payable_amount` 读取，不接受客户端金额、支付单号或外部流水号；
- `Idempotency-Key` 去除首尾空白后长度必须为 `1..64`；同键不同 request hash
  或被其他用户使用时返回 `409 / ERR-006`，不泄露原请求内容；
- 创建尝试时先锁定本人订单。只有 `PENDING_PAYMENT` 可支付；非法状态
  返回 `409 / ERR-006`；
- `SUCCESS` 在同一 MySQL 事务中写入支付记录，执行
  `PENDING_PAYMENT → PAID`，以订单版本作并发条件，更新 `paid_amount`、
  `paid_at`、`version` 并写入已接受状态日志；任一写入失败整体回滚；
- `FAILED` 和 `CANCELLED` 只写可审计的支付尝试，不改变订单状态且
  `paidAt` 为 `null`；
- 数据库唯一键保证每个幂等键只有一条记录，并保证同一订单至多一条
  `SUCCESS` 支付；支付和后续取消/超时竞态的完整验收属于 Day27。

### 5.36 本人订单取消与确认收货

```text
POST /api/v1/orders/{orderId}/cancel
POST /api/v1/orders/{orderId}/confirm
```

取消接口需要 Bearer JWT、`CUSTOMER` 角色和 `order:cancel-own` 权限；
确认收货接口需要 `CUSTOMER` 角色和 `order:confirm-own` 权限。两个接口都只允许
操作 JWT subject 所属订单，订单不存在或不属于当前用户统一返回
`404 / ERR-005`。

取消请求体可省略，或提供最长 255 字符的原因：

```json
{
  "reason": "Changed my mind"
}
```

两个操作成功都返回 `200` 和最新状态摘要。首次合法转换带
`Idempotent-Replayed: false`；目标状态已达成时按幂等重放处理，返回
`Idempotent-Replayed: true`，不重复释放库存或追加状态日志。

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "orderId": "9821000000000201",
    "status": "CANCELLED",
    "version": 1,
    "cancelReason": "Changed my mind",
    "completedAt": null
  }
}
```

约束：

- 用户取消只允许 `PENDING_PAYMENT → CANCELLED`；已支付、拣货、已发货或其他
  状态返回 `409 / ERR-006`；
- 取消事务先锁定订单聚合行，再按 `warehouse_id, sku_id` 顺序锁定本订单
  的库存预占，将 `reserved_qty` 按原预占数量释放，追加 `RELEASE` 库存流水，
  然后推进订单状态和日志；任一步失败整体回滚；
- 库存释放流水使用每订单/仓库/SKU 唯一幂等键，重复取消不会二次减少
  `reserved_qty`；
- 确认收货只允许 `SHIPPED → COMPLETED`，在同一事务写入 `completed_at`、
  版本和已接受状态日志；其他状态返回 `409 / ERR-006`；
- 支付和用户取消使用同一订单行锁与状态条件，先提交的合法转换获胜：
  取消先成功则后续支付 409，支付先成功则后续取消 409；
- 30 分钟超时扫描使用同一订单锁序和 `SYSTEM` actor；开发、预发布和生产配置默认
  开启，基础配置与测试默认关闭，均可通过 `ORDER_TIMEOUT_ENABLED` 显式控制。超时任务
  按创建时间升序分批扫描，单笔失败记录日志并继续处理下一单。

### 5.37 待支付订单超时取消

超时任务每批读取一次当前支付保留参数，以 `created_at <= scanNow - retention` 选择
`PENDING_PAYMENT` 订单，部署默认 30 分钟，管理发布范围 5..120 整分钟，详见 §7.46。
参数作用于该批所有仍待支付订单，包括发布前已创建订单；发布本身不扫描，在途批次保持原 cutoff。
任务逐单锁定订单后再次校验状态和
创建时间，随后复用 5.36 的库存释放事务。系统取消写入：

- `mall_order.status = CANCELLED`、`cancel_reason = Payment timeout`；
- `mall_order_status_log.actor_type = SYSTEM`、`actor_user_id = NULL`；
- 每个订单/仓库/SKU 一条 `RELEASE` 库存流水，幂等键与用户取消共用。

任务与支付并发时，订单行锁决定唯一胜者：超时取消先提交则支付返回
`409 / ERR-006`，支付先提交则超时任务跳过该订单。任务不会把已支付或已取消订单
重复释放库存。

### 5.38 后台仓库、库存余额与库存流水查询

```text
GET /api/v1/admin/warehouses
GET /api/v1/admin/inventory
GET /api/v1/admin/inventory/{inventoryId}/logs
```

三个接口都需要 Bearer JWT 和 `inventory:manage` 权限。`PLATFORM_ADMIN` 可读取全部
仓库；其他具备该权限的账号只能读取 `sys_user_warehouse` 中授予当前 JWT subject 的仓库。
仓库范围在 SQL 查询中强制生效，不能由前端传入角色、userId 或 warehouseIds 扩大。

仓库列表返回仓库 ID、编码、名称、区域和状态，固定按名称、ID 升序。库存余额列表支持
`warehouseId`、`skuId`、`q`、`page`、`size`：页码从 1 开始，默认
`page=1,size=20`，`size` 最大 100；`q` 最长 200 字符，可匹配仓库、SKU、商品编号、
商品标题及相关 ID。排序固定为仓库名称、仓库 ID、SKU 编码、SKU ID 升序，不接受客户端
排序字段。

库存余额响应必须直接返回数据库事实：`onHandQuantity`、`reservedQuantity`、
`availableQuantity` 和 `version`。`availableQuantity` 来自 MySQL 生成列，前端不得自行推导
或覆盖。

库存流水按 `created_at DESC, id DESC` 固定排序，支持相同的 1 起始分页规则，返回业务类型、
现存/预占增量、变更前后值、原因、操作者、traceId 和创建时间。无权读取的库存 ID 与不存在
的库存 ID 统一返回 `404 / ERR-005`，不泄露其他仓库是否存在该库存。

约束：

- 未认证返回 `401 / ERR-004`，缺少 `inventory:manage` 返回 `403 / ERR-003`；
- 仓储人员指定未授权 `warehouseId` 时返回空列表，不扩大仓库范围；
- 所有筛选值均使用参数绑定，客户端关键字不进入 SQL 结构；
- 本切片为只读查询，不包含库存调整；调整原因、幂等键、负库存阻断和 `version` 乐观锁在
  Day28B 单独实现；
- 不修改已发布 Flyway V1-V7，直接复用现有仓库授权、库存余额和追加式库存流水表。

### 5.39 后台库存调整

```text
POST /api/v1/admin/inventory/{inventoryId}/adjustments
Idempotency-Key: inventory-adjustment-20261002-001
```

接口需要 Bearer JWT 和 `inventory:manage` 权限。`PLATFORM_ADMIN` 可调整任意仓库的库存；
其他具备该权限的账号只能调整 `sys_user_warehouse` 当前仍授权的仓库。目标库存不存在或不在
当前仓库范围内统一返回 `404 / ERR-005`，包括对历史成功请求的幂等重放。

请求体：

```json
{
  "deltaOnHand": -3,
  "version": 4,
  "reason": "Damaged units"
}
```

成功响应为 `200`，首次执行返回 `Idempotent-Replayed: false`；相同账号使用相同幂等键和
相同规范化请求重试时返回原流水，并设置 `Idempotent-Replayed: true`。

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "ledgerId": "9829000000000040",
    "inventoryId": "9829000000000030",
    "deltaOnHand": -3,
    "beforeOnHand": 20,
    "afterOnHand": 17,
    "reservedQuantity": 5,
    "version": 5,
    "reason": "Damaged units",
    "actorUserId": "9829000000000001",
    "traceId": "01K6HT00000000000000000000",
    "createdAt": "2026-10-02T13:00:00"
  }
}
```

约束：

- `Idempotency-Key` 必填，去除首尾空白后长度为 `1..64`；同键不同规范化请求、不同账号
  复用或并发冲突返回 `409 / ERR-006`；
- `deltaOnHand` 必填且不能为 0；本接口只调整现存量，不直接修改预占量；
- `version` 必须为 `0..2147483646`，服务端锁定库存行并校验当前版本；旧版本或并发更新返回
  `409 / ERR-006`；
- `reason` 去除首尾空白后必填且最长 500 字符，原样写入追加式库存流水；
- 调整后的 `on_hand_qty` 必须大于等于 `reserved_qty`，也不能超过有符号整型上限；违反时返回
  `422 / ERR-007`，库存和流水均不写入；
- 库存更新和 `ADJUST` 流水插入处于同一 MySQL 事务。流水保存 request hash、调整前后数量、
  调整前后版本、操作者和 traceId；任一步失败整体回滚；
- V8 仅向 `mall_inventory_log` 添加重放证据列和检查约束；V1-V7 校验和保持不变，不删除或
  重写既有库存流水。

### 5.40 后台待履约队列

```text
GET /api/v1/admin/fulfillment/orders
```

接口需要 Bearer JWT，同时具备 `fulfillment:manage` 和 `order:read-authorized`。
`PLATFORM_ADMIN` 可查看全部仓库；其他账号只能查看 `sys_user_warehouse` 当前授权仓库。
队列单位为“订单 + 仓库”，同一订单由两个仓库履约时返回两行，各行只包含该仓库尚未释放或
扣减的预占商品。

查询参数：

- `warehouseId`：可选正整数；指定未授权仓库时返回空页，不扩大权限；
- `status`：可选 `ALL`、`PAID` 或 `PICKING`，默认 `ALL`；
- `paidFrom`、`paidTo`：可选 ISO-8601 UTC instant，均为闭区间；
- `page`、`size`：从 1 开始，默认 `1/20`，`size` 最大 100。

响应按 `paid_at ASC, order_id ASC, warehouse_id ASC` 固定排序：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "items": [
      {
        "orderId": "9829100000000030",
        "orderNo": "FQ-ORDER-1",
        "status": "PAID",
        "paidAt": "2026-10-02T10:00:00Z",
        "createdAt": "2026-10-02T09:55:00Z",
        "version": 2,
        "warehouse": {
          "id": "9829100000000020",
          "code": "FQ-WH-A",
          "name": "Queue warehouse A"
        },
        "recipient": {
          "receiver": "李**",
          "phone": "138****8000",
          "provinceCode": "440000",
          "cityCode": "440300",
          "districtCode": "440305",
          "detail": "科技园***"
        },
        "lines": [
          {
            "orderItemId": "9829100000000040",
            "skuId": "9829100000000012",
            "skuCode": "FQ-SKU-1",
            "title": "Queue item one",
            "specJson": "{\"color\": \"test\"}",
            "orderedQuantity": 2,
            "remainingQuantity": 2
          }
        ]
      }
    ],
    "total": 1,
    "page": 1,
    "size": 20
  }
}
```

约束：

- 只返回订单状态为 `PAID/PICKING`、`paid_at` 非空且当前库存流水预占净额大于 0 的仓库组；
- 已生成 `mall_shipment` 拣货任务的“订单 + 仓库”组不再出现在未领取队列；跨仓订单中尚未
  领取的其他仓库组仍可继续显示；
- 仓库范围直接写入 SQL，客户端不能提交 userId、角色或 warehouseIds 扩大可见范围；
- 收件人、手机号和详细地址由服务端解密后立即脱敏，响应和日志不出现完整 PII；
- 当前预占数量按追加式库存流水 `SUM(delta_reserved)` 计算，不能仅使用初始订单数量；
- 支付时间、订单和仓库构成固定 FIFO 排序，不接受客户端排序表达式；
- 文档虽提出“优先级筛选”，但当前需求未定义优先级枚举、计算规则或数据库事实源；本版本不
  虚构 `priority`。规则冻结后再以兼容字段或前向迁移加入；
- 原子领取和 `PAID -> PICKING` 状态转换属于 Day29B，不在本只读切片中执行；本切片不新增
  或修改 Flyway 迁移。

### 5.41 后台领取履约组

```text
POST /api/v1/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim
```

接口需要 Bearer JWT，同时具备 `fulfillment:manage` 和 `order:read-authorized`。请求体为空；
`orderId`、`warehouseId` 必须为正整数。普通履约人员只能领取 `sys_user_warehouse` 授权仓库，
平台管理员可领取任意启用仓库。

首次领取成功返回 `201 Created`，并在 `Location` 返回后续发货单资源地址：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "shipmentId": "9829200000000050",
    "shipmentNo": "SHP-2AOBR7K3TME",
    "shipmentStatus": "PICKING",
    "orderId": "9829100000000030",
    "orderStatus": "PICKING",
    "orderVersion": 3,
    "warehouseId": "9829100000000020",
    "claimedAt": "2026-10-02T13:00:00Z",
    "lines": [
      {
        "orderItemId": "9829100000000040",
        "quantity": 2
      }
    ]
  }
}
```

事务约束：

- 领取单位是“订单 + 仓库”，跨仓订单允许各授权仓库分别生成一个 `PICKING` 发货单；
- 事务先校验仓库范围，再锁定订单行；只有 `PAID/PICKING` 可领取；
- 第一个成功领取者将订单从 `PAID` 原子推进为 `PICKING`、版本加一，并追加一条
  `actor_type=STAFF` 的订单状态流水；后续其他仓库领取不重复写全局状态流水；
- 发货单明细数量来自该订单、仓库、SKU 的库存流水 `SUM(delta_reserved)` 正净额，不能信任
  客户端提交数量；
- 同一订单与仓库的并发领取由订单行锁串行化，只有一个请求创建发货单，后到请求返回
  `409 / ERR-006`；
- 未授权或停用仓库返回 `403 / ERR-003`；订单不存在返回 `404 / ERR-005`；订单状态冲突或
  重复领取返回 `409 / ERR-006`；没有待履约预占返回 `422 / ERR-007`；
- 领取成功后该仓库组从 5.40 的未领取队列移除；本切片复用 V1 已存在的 shipment 与状态
  流水表，不新增或修改 Flyway 迁移。

### 5.42 后台发货

```text
POST /api/v1/admin/fulfillment/shipments/{shipmentId}/ship
```

接口需要 Bearer JWT，同时具备 `fulfillment:manage` 和 `order:read-authorized`。普通履约人员
只能发出 `sys_user_warehouse` 当前授权且启用仓库的发货单，平台管理员可操作任意启用仓库。
发货必须基于 5.41 已创建的 `PICKING` 发货单，客户端不能提交商品或数量。

请求体：

```json
{
  "carrierCode": "SF",
  "carrierName": "顺丰速运",
  "trackingNo": "TRACK-001",
  "version": 0
}
```

成功返回 `200 OK`：

```json
{
  "code": "OK",
  "message": "success",
  "data": {
    "shipmentId": "9829200000000050",
    "shipmentStatus": "SHIPPED",
    "shipmentVersion": 1,
    "orderId": "9829100000000030",
    "orderStatus": "PICKING",
    "orderVersion": 3,
    "warehouseId": "9829100000000020",
    "carrierCode": "SF",
    "carrierName": "顺丰速运",
    "trackingNo": "TRACK-001",
    "shippedAt": "2026-10-02T13:00:00Z",
    "inventoryChanges": [
      {
        "skuId": "9829100000000012",
        "quantity": 2,
        "beforeOnHand": 10,
        "afterOnHand": 8,
        "beforeReserved": 3,
        "afterReserved": 1,
        "version": 1
      }
    ]
  }
}
```

事务约束：

- `shipmentId` 必须为正整数；`version` 必须为 `0..2147483646`，并与当前发货单版本一致；
- `carrierCode` 和 `trackingNo` 只接受字母、数字、下划线与连字符，最长分别为 32、64；
  `carrierName` 去除首尾空白后必填且最长 64；承运商编码统一保存为大写；
- 事务按“订单 → 发货单 → 按 SKU 排序的库存”顺序加锁，降低同订单和多 SKU 并发死锁风险；
- 每个发货明细必须同时具备足够的现存量与预占量；服务端原子扣减 `on_hand_qty` 和
  `reserved_qty`，库存版本加一，并追加 `SHIP_DEDUCT` 流水；
- 服务端按发货单明细增加 `mall_order_item.shipped_qty`，任何明细超过订购数量时整个事务
  回滚；
- 发货单原子进入 `SHIPPED`，保存承运商、唯一运单号和发货时间，并追加一条用户可见的
  `mall_shipment_event(event_type=SHIPPED, source=MALL)`；
- 跨仓订单发出部分仓库时保持 `PICKING`；仅当该订单所有仓库和 SKU 的库存流水预占净额均
  不再大于 0 时，才原子执行全局 `PICKING → SHIPPED`、订单版本加一并追加 STAFF 状态流水；
- 重复发货、旧版本、并发失败或运单号冲突返回 `409 / ERR-006`，不能重复扣减库存；库存不足、
  发货单无明细或已发数量越界返回 `422 / ERR-007`；越权仓库返回 `403 / ERR-003`；
- 库存、订单明细、发货单、物流事件和订单状态变更处于同一 MySQL 事务，任一步失败全部回滚；
  本切片复用 V1-V8 既有表和约束，不新增或修改已发布 Flyway 迁移。

### 5.42 后台知识索引任务详情

`GET /api/v1/admin/knowledge/jobs/{jobId}` 需要 Bearer JWT 和 `knowledge:manage` 权限，
同时逐次复核当前DB ACTIVE用户、ACTIVE客服/运营/管理员角色及当前knowledge:manage；默认FAQ权限不自动扩权。成功no-store，详见7.32。
用于 B07 任务进度轮询和失败摘要展示。服务端只返回 `job_type=KNOWLEDGE_INDEX` 且所属知识源未删除的任务，
不会把商品索引任务或已删除知识源暴露给管理端。

成功响应的 `data` 结构与 5.41 列表项一致：

```json
{
  "id": "88146004",
  "jobNo": "KB-QUERY-IT-004",
  "versionId": "88042002",
  "stage": "PARSE",
  "status": "FAILED",
  "progressPercent": 20,
  "retryCount": 1,
  "maxRetry": 3,
  "errorCode": "DOCUMENT_PARSE_FAILED",
  "errorMessage": "Knowledge document could not be parsed.",
  "startedAt": null,
  "finishedAt": null,
  "createdAt": "2026-10-10T02:00:00",
  "updatedAt": "2026-10-10T02:01:00"
}
```

不存在、类型不匹配或所属知识源已删除时返回 `404 / ERR-005`；非法 `jobId` 返回
`400 / ERR-001`。该查询只读 `ops_index_job`，不触发解析、Embedding、Elasticsearch 写入或重试。

知识 Worker 遇到 MinIO 文件读取暂不可用或 Embedding 的网络/429/5xx 瞬时错误时，在请求级
重试耗尽后，按任务预算进入 `RETRY_WAIT`。每次任务重试原子增加 `retryCount`，从 30 秒开始
指数退避，最多 15 分钟；保留当前阶段并释放租约，未到期不得被领取。`retryCount` 达到
`maxRetry` 后进入 `FAILED`；租约过期或已转交的 Worker 无权安排重试或写失败结果。
任务错误码分别为 `KNOWLEDGE_DEPENDENCY_UNAVAILABLE`、`EMBEDDING_UNAVAILABLE`，错误消息
使用固定本地文本。等待期间知识版本保持 `FAILED`，不会被检索；领取后解析/索引重新进入
`PARSING`/`INDEXING`，仍须通过既有验证与发布门禁才能成为 `ACTIVE`。
额度耗尽、每日调用上限、向量维度错误、文档损坏不触发此自动重试路径。

### 5.43 公开商品关键词与混合搜索

`GET /api/v1/search/products` 匿名可访问，复用 C 端商品卡字段。该接口只读已发布的
`<环境前缀>_product_read` alias，不创建索引、切换 alias 或触发全量重建。

| 参数 | 约束 |
|---|---|
| `q` | 必填，去除首尾空格后非空，最多 200 字符 |
| `categoryId` | 可选，正十进制 Long ID；按索引中的分类祖先路径匹配 |
| `brand` | 可选，去除首尾空格，最多 128 字符；按 ES keyword 品牌名精确匹配，区分大小写，不做模糊搜索 |
| `minPrice` / `maxPrice` | 可选，非负十进制金额，最多两位小数，上限 9999999999.99；包含边界，按有效 SKU 最低价投影过滤；最小价不得大于最大价 |
| `onSaleOnly` | 只允许省略、`true` 或 `1`；始终只检索在售商品 |
| `onlyInStock` | 默认 false，允许 `true/false/1/0`；库存来自 ES 提示，不保证结算时仍可售 |
| `sort` | 默认 relevance，仅允许 `relevance / price_asc / price_desc` |
| `page` / `size` | 从 1 开始，默认 1 / 20；size 范围 1–100；BM25 要求 page × size ≤ 10000，hybrid 要求 ≤ 100；不支持深分页 |
| `mode` | 可选，仅允许 `bm25 / hybrid`；默认随服务端混合开关决定 |

`PRODUCT_HYBRID_SEARCH_ENABLED` 默认 false：省略 mode 使用 BM25，不调用 Embedding；显式请求
hybrid 使用前 100 个关键词候选降级，返回 `BM25_FALLBACK / EMBEDDING_UNAVAILABLE`。
只有真实模型、维度、调用上限和正式索引发布验收后才开启该开关。开关为 true 时，省略 mode 使用
混合检索；显式 bm25 始终不调用模型。

成功响应 `data` 示例（外层统一响应省略）：

```json
{
  "items": [{
    "id": "9740011", "title": "无线耳机", "brand": "Acme", "price": "899.00",
    "cover": "/api/v1/files/9740031/content", "onSale": true,
    "categoryId": "9740002", "categoryName": "耳机", "subtitle": "主动降噪",
    "defaultSkuId": "9740021", "stockAvailable": true
  }],
  "total": 1, "totalIsExact": true, "page": 1, "size": 20, "hasNext": false,
  "mode": "BM25", "degraded": false, "message": "", "degradationReason": null,
  "indexStale": false
}
```

- `items` 兼容 §5.20 商品卡；`price` 为 ES 最低价提示，固定两位小数，不是交易金额；交易链路仍读取 MySQL。
- ES 检索成功后，仅按本页至多 100 个命中 ID，通过 catalog 应用层一次查询补齐当前标题、封面、分类名与默认 SKU。
  过滤已经下架、删除、所属分类停用或无有效 SKU 的商品；不补查其他商品，不改变 ES 顺序。
- 索引存在失效 ID 时可能出现短页/空页，`indexStale=true / totalIsExact=false`；total 与 hasNext 保持
  原检索集合含义，不伪造当前 MySQL 事实总数，也不从目录补齐页面。
- BM25 单路按完整关键词命中集排序后分页，正常 total 精确。混合检索两路各取前 100 条，RRF（k=60）
  去重截取前 100 个候选；混合 total 是候选总数，totalIsExact 始终 false，不是所有相关商品总数。
  混合价格排序只对该融合候选集合进行，不宣称全库语义结果的全局价格排序。
- `mode` 为 `BM25 / HYBRID / BM25_FALLBACK`；降级理由为 `EMBEDDING_UNAVAILABLE / EMBEDDING_QUOTA_EXHAUSTED /
  EMBEDDING_DIMENSION_MISMATCH`。无结果仍为 200、items 为空；语义故障与 ES 故障不同。
- ES 故障、alias 未发布、超时/线程池饱和、投影损坏或卡片补全依赖不可用时返回
  `503 / ERR-009`、`Retry-After: 5`，不返回成功空页，不执行 MySQL 关键词兜底。
  所有检索使用共同截止时间和有界线程池；返回安全提示，不暴露上游响应、索引名或异常堆栈。
- 非法参数返回 `400 / ERR-001`；200/503 使用 `Cache-Control: no-store`。匿名许可仅覆盖此路径的 GET，
  不放开其他方法、子路径、索引管理或诊断入口。
- 公开搜索在参数校验后、ES/模型/卡片查询前进行 Redis 原子固定窗口限流；默认每个可信客户端地址
  60 次/1 分钟，通过 `PUBLIC_SEARCH_RATE_MAX_REQUESTS`（1–10000）和 `PUBLIC_SEARCH_RATE_WINDOW`（1 秒–1 小时）配置，
  没有关闭保护的开关。计数键仅保存用途隔离的 HMAC 地址指纹，窗口到期自动释放；拒绝请求不递增计数或延长窗口。
- 超限返回 `429 / ERR-008`、剩余窗口秒数 `Retry-After` 和 `Cache-Control: no-store`；不调用 ES/Embedding/MySQL。
  Redis 不可用、脚本结果异常或无可信地址时返回安全 `503 / ERR-009`，不无条件放行；参数错误不消耗计数。
- 地址只取 Servlet `remoteAddr`，不直接读取客户端 `X-Forwarded-For / Forwarded`。
  反向代理未配置可信边界时所有用户可能共享代理地址限额；部署前需确认代理覆写转发头、拒绝直连源站以及可信代理范围，
  不可仅开启全网信任的转发头解析。该限流防止单地址突发，不替代全局日调用额度、费用预算或网关防护。
- 搜索遥测已追加写入现有 `mall_search_log`：`query_text`/`normalized_query` 仅保存用途隔离的 HMAC 指纹，品牌筛选同样只保存 HMAC 指纹；结构化过滤、模式、结果数量、耗时、traceId 和当前展示页最多 20 条商品结果快照写入 JSON 字段。
- 遥测不保存原始 query、邮箱、手机号、地址、品牌原文、向量、模型正文、上游响应或凭证；写入失败只记录安全事件，不影响搜索响应。结果快照仅用于当前展示页观测，不代表完整可重放结果集。
- `B05` 后台搜索分析、每日模型调用数/费用预算、正式商品索引数据与 alias 发布、数据保留清理策略和正式 C 端故障联调仍属于后续切片，不能因此标记 Day34–35 整体完成。
  商品索引 **任务列表/详情/重试**（`/admin/catalog/index-jobs`）已另见 5.44，不等于搜索分析或全量重建已完成。

### 5.44 后台商品索引任务

旧商品任务API需要Bearer JWT和index-job:manage入口权限；服务层逐次复核当前DB ACTIVE商品运营/管理员角色与catalog:manage/index-job:manage双权限，成功JSON/no-store，缓存grant不能替代当前授权。
服务端只返回 `job_type IN (PRODUCT_UPSERT, PRODUCT_DELETE)` 的任务，不混入知识索引任务。

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` | `/api/v1/admin/catalog/index-jobs` | 列表；可选 `productId` / `jobType` / `status` / `stage`；`page` 从 1 起，默认 `size=20`，最大 100 |
| `GET` | `/api/v1/admin/catalog/index-jobs/{jobId}` | 详情 |
| `POST` | `/api/v1/admin/catalog/index-jobs/{jobId}/retry` | 受理重试，成功 **202**，`data.status=RETRY_WAIT` 并返回 `nextRetryAt` |

成功列表/详情项字段：

```json
{
  "id": "88146004",
  "jobNo": "PI-IT-004",
  "jobType": "PRODUCT_UPSERT",
  "productId": "88001001",
  "outboxEventId": "88002001",
  "stage": "WRITE_ES",
  "status": "FAILED",
  "progressPercent": 70,
  "retryCount": 1,
  "maxRetry": 3,
  "targetVersion": "12",
  "errorCode": "INDEX_UNAVAILABLE",
  "errorMessage": "Search index service is currently unavailable.",
  "startedAt": null,
  "finishedAt": null,
  "createdAt": "2026-10-13T08:00:00",
  "updatedAt": "2026-10-13T08:01:00"
}
```

重试门禁：FAILED、正确关联DEAD且retryCount<maxRetry；核对类型/商品/目标版本/计数后，在READ_COMMITTED短事务更新两队列、再次授权并写PRODUCT_INDEX_JOB_RETRY_REQUESTED审计，同提交为RETRY_WAIT。审计失败或更新后已提交撤权使两队列一起回滚。
不满足时返回 `409 / ERR-006`。不存在或不属于商品索引类型时返回 `404 / ERR-005`；非法 ID/筛选返回 `400 / ERR-001`。
本接口不触发 Outbox worker、Embedding 或 alias 切换；仅登记可再次领取的排队状态。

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
- 成功流的 `done.data.durationMs` 为 RAG worker 开始执行至完成答案持久化后的实际单调时钟耗时，单位毫秒；排队、HTTP admission 和网络耗时应由客户端另测。小于 1ms 可为 0，超过 `Integer.MAX_VALUE` 时截断。
- 成功 trace 的 `first_token_ms` 从 worker 开始到首个非空内容 delta（不计 role/空 delta），`generation_ms` 为 provider 流调用起止耗时，`total_ms` 为进入完成持久化前的 worker 总耗时；因此 trace 总耗时不包含完成事务提交，`done.durationMs` 则包含。服务端数值不代替客户端首内容 token/完成事件延迟。
- RAG 重连使用 `GET /api/v1/assistant/chat/stream/{traceId}/replay` 和 `Last-Event-ID`；服务端先校验当前 owner，再返回该事件之后仍保留的事件，且不会重新生成回答或把重放事件再次写回 Redis；
- `Last-Event-ID` 必须是合法 ULID，否则返回 `400 / ERR-001`；owner 已授权但该 ID 已被 200 条窗口裁剪、5 分钟 TTL 淘汰或从未属于当前窗口时，返回 `409 / ERR-006`，客户端应重新加载 MySQL 会话事实；Redis 不可用或窗口数据损坏返回 `503 / ERR-009`；
- SSE comment 心跳默认 10 秒；生成 timeout、客户端断开和取消会结束上游工作，Redis 仅保留最多 5 分钟或 200 条事件；
- SSE 不返回向量、密钥、完整 Prompt 或未脱敏工具参数。

引用中的知识分块身份使用真实数据库 `ai_knowledge_chunk.id`。检索层的 ES 文档 ID（例如 `versionId:chunkNo`）是索引定位符，不能直接当作数据库 ID 或从冒号片段猜测分块 ID。候选须按文档 ID 查回当前 ACTIVE 版本、ENABLED 来源和 INDEXED 分块，并验证来源/版本/hash/页码后再进入 Prompt 与引用链；缺失或不匹配时 fail-closed。知识索引任务成功不等于 ACTIVE 发布，停用后的旧 ES 文档不能恢复检索权限。

## 7. CORS 与安全响应头

- CORS 只允许配置中的精确 origin，不支持通配符；
- 携带凭据时禁止 `Access-Control-Allow-Origin: *`；
- 当前允许方法为 `GET/POST/PUT/PATCH/DELETE/OPTIONS`；
- 对外暴露响应头仅包含 `X-Trace-Id`、`Idempotent-Replayed` 和 `Retry-After`；
- 响应启用 `X-Content-Type-Options: nosniff`、`X-Frame-Options: DENY` 和 `Referrer-Policy: no-referrer`；
- staging/prod 的 CORS origin 必须使用 HTTPS 且不能包含 path、query 或 fragment。

### 7.5 客服只读咨询队列（CS-01）

`GET /api/v1/admin/cs/conversations` 由 JWT 与 `cs-conversation:read` 保护，返回脱敏结构化会话摘要及 `items/total/page/size`。支持 `from/to`、`intent`、`satisfaction`、`knowledgeHit`、`toolFailed`、`status` 和有界分页；成功响应 `Cache-Control: no-store`。已删除/过期会话隐藏，最近一次可见 assistant 消息决定 trace 与反馈，未知布尔字段省略，不能当作 false；不读取/输出标题、原文、用户身份或游客凭据。

完整字段、筛选与错误语义见 `backend/docs/day65/support-queue-contract.md`。本接口为 P0 只读会话队列；前端现有 `/admin/cs/tickets` 接管 Mock 尚未接入，P1 工单创建/接管/回复不在本接口范围。

### 7.6 角色化工作台待办计数（B01切片）

`GET /api/v1/admin/dashboard` 使用JWT与数据库RBAC，按工作角色及各项权限返回 `generatedAt/degraded/metrics`。每项包含 `code/count/status/errorCode`，空值省略；成功响应 `Cache-Control: no-store`。多工作角色取授权指标并集，履约计数按当前仓库授权，客户端角色/仓库参数不能扩权。无授权工作区域403；计数查询故障时相应指标 `UNAVAILABLE/ERR-009`、省略 `count` 且 `degraded=true`，不能作为零待办处理。

完整角色权限表与计数口径见 `backend/docs/day65/dashboard-counts-contract.md`。这是只读计数投影；活跃会话不等于未解决工单，未关闭告警不等于实时健康，完整B01与前端接入仍待补齐。

### 7.7 会话下的显式短期导购状态（Day54切片）

`GET/PUT /api/v1/assistant/sessions/{sessionId}/guide-state`及`POST`同路径`/reset`使用当前登录JWT或已有游客cookie，每次核验MySQL当前会话归属/有效期。非owner（含管理员）404，缺owner401；游客写入必须有配置允许的Origin，否则403。成功200、no-store，返回 `revision/guideRound/guideSlots/initialized`。PUT完整替换显式槽位，body为`expectedRevision`与`guideSlots`；reset仅接受`expectedRevision`，写新revision的空状态和轮次0。客户端不能传guideRound，未知字段按既有严格JSON契约400拒绝。

Redis缺失/过期返回initialized=false及空槽位/轮次0，revision省略；reset后为initialized=true的空记录。当前revision不匹配409，坏缓存/依赖失败503且不伪装空成功。默认TTL30分钟，读不续期、写受会话剩余寿命限制；认领后不自动导入旧游客状态。完整Schema、内部轮次上限与未知写入结果重试语义见`backend/docs/day65/guide-state-contract.md`。后续消息快照、幂等聊天及槽位候选/选题式追问已有独立接线，见后续契约；RAG理由、实际搜索回退和完整导购仍待验。

### 7.8 导购预览与明确确认（Day54切片）

`POST /api/v1/assistant/sessions/{sessionId}/guide-proposals`接收`message/expectedRevision`；成功返回服务器保存的待确认槽位、opaque proposalToken、用于确认的expectedRevision及有效毫秒数，或无令牌的SEARCH_FALLBACK决策。初次成功预览会建立空revision屏障，不应用提案槽位；后续成功预览替换旧令牌。模型调用前后均核验当前owner/revision，模型调用不持有归属锁。

同路径`POST /confirm`仅接收`proposalToken/expectedRevision/confirmed`，confirmed必须为JSON布尔true，未知guideSlots/guideRound等字段400。重新核对当前目录指纹后，由Redis双key Lua应用服务端槽位、消费提案并保留当前轮次；重复确认在状态未变化时返回同一revision，重置/编辑/过期后不得重放恢复。提案最长3分钟且受当前状态/会话寿命约束，不读续期。缺owner401、游客缺可信Origin403、非owner/令牌失效404、状态或目录变化409、坏缓存/依赖故障503，成功200/no-store。

完整协议与未知应用结果的重试语义见`backend/docs/day65/guide-confirmation-contract.md`。没有聊天轮次递增、消息metadata或完整导购验收；目录一致性视图、MySQL/Redis分布式边界及后续候选当前事实复核仍须按契约处理。

2026-10-24接续：已实现独立SQL轮次提交/消息快照及post-commit Redis协调，见`backend/docs/day65/guide-turn-commit-contract.md`。现有guide-state/提案操作会先协调当前owner已提交待投影记录，协调故障503而不返回旧轮次；确认本身仍保持guideRound且不写消息。

`POST /api/v1/assistant/chat/stream`现增加可选`guideTurn: {"requestId":"<小写UUID>","expectedRevision":"<当前已初始化revision>"}`。使用已存在owner，游客需可信Origin；客户端不能传槽位或轮次。该模式原子接收消息/快照并推进轮次，再以SQL助手消息PENDING→STREAMING领取唯一逻辑生成启动权。幂等域为session+owner，完整message/revision/productId/constraints相同才回放当前有限事件窗口，不重复启动；同ID不同输入409。缺owner401、非owner404、游客缺可信Origin403、旧状态/上限/无可回放事件409、依赖503。正常流/回放200，返回no-store及CORS可读的X-Assistant-Message-Id/X-Assistant-Trace-Id；领取已完成但尚无事件或窗口已过时409且保留这两项标识。

生成前及答案完成事务持锁期间复核当前归属/状态；reset/认领使旧轮次取消，已发送token不可撤回。领取后的不确定启动不会自动重领，stale恢复可将其FAILED。轮次按已接收用户请求计，失败也占轮；无guideTurn的原路径保留。购物候选/追问现已接线，仍不能解释为完整导购或provider HTTP恰好一次。详细重试、回放、限流与崩溃边界见`backend/docs/day65/guide-chat-admission-contract.md`。

### 7.9 槽位候选与模型选题式追问

带有效guideTurn的购物搜索及简短偏好续答使用已接收的服务端槽位快照，明确保修/说明书等知识问题仍走RAG。聊天文字不会直接应用槽位，须先完成现有明确确认或完整PUT。候选保留预算、同SKU规格、排除品牌与库存条件，经真实Embedding/ES及当前SQL事实复核；count只计重验后的top-100窗口，不是全目录总数。缺品类不查询；缺项/>20项/满窗口最多问2题，第5轮不再追问，充分时返回前3卡片。

正常SSE序列仍为accepted/status/retrieval/status/token/done，候选计划不发citation。retrieval增加queryPerformed/countScope。done.guide含outcome、reason、guideRound、candidateCount、queryPerformed、countScope、windowFull、indexStale、questions及products；产品项为`{product: PublicProductCard, matchingPrice: decimal}`，价格与defaultSkuId是同一匹配SKU。CLARIFY的问题只由模型从允许主题选择，服务器渲染固定文案，Prompt须ENABLED/ACTIVE/hash有效；非法输出不显示自由文本。

SEARCH_FALLBACK追加fallbackAction=ORDINARY_SEARCH且done.status=DEGRADED，目前仅返回动作、未执行普通搜索。缺alias/ES/Embedding/SQL依赖故障发GUIDE_DEPENDENCY_UNAVAILABLE；目录已变更发GUIDE_PREFERENCES_STALE、retryable=false，不冒充0候选。当前候选模式查询最多200字符，超长或另传productId/constraints时明确回退，不静默截断或丢弃范围。金额回放按BigDecimal保留精度与scale。

计划保存在消息metadata.guidePlan，成功事务持锁校验后再输出；后续消息列表已有owner限定的历史投影，见7.10。商品专属摘录引用及实际BM25回退已接入，见7.11–7.12；增量自然语言槽位合并见7.13，有界场景依据/展示价格比较见7.14。开放语义适配、综合优劣理由与UI仍待。完整决策、边界和证据见`backend/docs/day65/guide-shopping-orchestration-contract.md`。

### 7.10 导购计划历史读取

`GET /api/v1/assistant/sessions/{sessionId}/messages`新增每条消息的guidePlanState：合法完成助手计划为AVAILABLE，附guidePlan及guidePlanHistorical=true；无计划/非完成助手为NONE；声明过但坏/超界/未知/不一致的计划为UNAVAILABLE，不返回原始内容或解析错误，原消息及citations保留。成功no-store，limit仍1–100及原有lookahead/hasMore，无新cursor。

SQL只选计划子路径和轮次，16000字符上限，解析有深度/数字/严格类型及字段白名单；最多2题/3推荐卡片，独立ordinarySearch最多10卡片；金额BigDecimal统一两位且不舍入。不会返回raw metadata、guideSlots或额外认证/Prompt字段。卡片是历史事实，不随当前改价下架重写，也不恢复Redis状态或调用模型。

沿用消息接口归属语义：缺已有owner401；非owner（包括管理员）、无此或失效会话200空items/hasMore=false，不能据此判断资源存在。认领后新owner可读已认领历史、旧游客为空；不迁移游客槽位。坏单行明确UNAVAILABLE，SQL资源故障仍503而非空成功。回放窗口过期不影响有效会话历史读取；完整规则见`backend/docs/day65/guide-plan-history-contract.md`。

### 7.11 导购商品资料摘录依据

CANDIDATES 的 products 每项新增可选 recommendation：AVAILABLE/EXACT_PRODUCT_QUOTE 包含最多500字符的原样 quote 和连续 citationOrdinal；UNAVAILABLE 包含 NO_PRODUCT_EVIDENCE、INVALID_EVIDENCE 或 RETRIEVAL_UNAVAILABLE 原因，不含摘录/序号。只使用已发布、已登记、通过hash/页码/分数验证且 MySQL 与 ES 商品归属一致的商品专属资料；通用资料不会作为该商品的理由。不调用 Chat 生成适配性或优劣结论，不改变向量商品顺序。

回答、计划、trace、hits、citations 同事务落库后按 token→citation→done 发送；失败回滚并 error。历史摘录还须匹配同消息已持久化引用的商品、序号和原文，否则计划标记 UNAVAILABLE，保留正文/正常引用。旧历史没有 recommendation 时仍兼容；历史来源后续停用不改写原快照。详细边界及证据见 [guide-recommendation-evidence-contract.md](../day65/guide-recommendation-evidence-contract.md)。

### 7.12 实际普通搜索回退

SEARCH_FALLBACK 新增可选 ordinarySearch，保留原fallbackAction和向量窗口计数。EXECUTED/RESULTS或NO_CANDIDATES_IN_WINDOW为实际BM25＋同SKU MySQL条件复核，最多显示10项；candidateCount只统计前100召回窗口，countScope=REVALIDATED_BM25_TOP_100_WINDOW，filtered表示复核移除，windowFull表示召回窗口受限。每项含商品卡片和两位matchingPrice，不包含摘录理由。

NOT_EXECUTED 表示 UNSUPPORTED_QUERY_LENGTH 或 UNSUPPORTED_REQUEST_SCOPE，未执行搜索；UNAVAILABLE/DEPENDENCY_UNAVAILABLE 表示依赖失败，不是成功的空结果。两者无产品，计数/耗时0为占位。回退不新增模型调用、不放宽已确认预算/规格/排除品牌/库存条件，长查询不截断，未确认productId/constraints不忽略。done仍DEGRADED，实际搜索事实与历史一起持久化；旧动作型历史兼容。详见 [guide-ordinary-search-fallback-contract.md](../day65/guide-ordinary-search-fallback-contract.md)。

### 7.13 自然语言增量提案与明确确认

guide-proposals预览新增可选updateMode=REPLACE|MERGE，缺省/null保持REPLACE，非字符串/未知/大小写错误400。响应附updateMode。MERGE从当前owner/revision读取基线，模型V1路径只提取当前消息，服务端保留未提及条件、分别更新预算边界、按规格code更新/新增并追加排除品牌；该模型路径的onlyInStock保留，显式清空/删除/库存命令另见7.15。成功仍返回完整proposedSlots供审阅，必须JSON布尔true确认，预览不推进轮次或写消息。

预算/数量冲突MERGED_SLOTS_INVALID、继承目录不合法MERGED_CATALOG_REVIEW_REQUIRED、无语义变化NO_SLOT_CHANGES均不签发token；空值不代表清除，模糊取消仍阻断。模型调用期间不持owner锁，签发前/确认时重验归属、revision和目录，不能覆盖并发编辑。原REPLACE语义、确认幂等、过期/reset/claim边界保持。完整规则见 [guide-incremental-confirmation-contract.md](../day65/guide-incremental-confirmation-contract.md)。

确认不会推进guideRound；公开导购聊天接收会推进revision，即使槽位未变也使先前尚未确认的提案失效409，调用端须根据当前状态重新预览。之后确认的槽位仅影响未来聊天，messages中的历史计划保留原结果与引用，不重新搜索。真实HTTP整链及边界见 [guide-incremental-shopping-journey-contract.md](../day65/guide-incremental-shopping-journey-contract.md)。

### 7.14 导购候选的证据约束说明与展示价格比较

CANDIDATES可附assessment：basis=CURRENT_CATALOG_SAME_SKU，constraints包含确认分类/预算、已匹配规格和排除品牌数量、有货要求；scenario为当前明确场景。scenarioMatches与展示商品同序，只有精确商品引用的原文具有明确肯定场景表述、且无已知否定/疑问/条件/指令特征时AVAILABLE并复用citationOrdinal；其他为UNAVAILABLE且无序号，reason区分NO_PRODUCT_EVIDENCE、NO_EXPLICIT_SCENARIO_STATEMENT、AMBIGUOUS_SOURCE_STATEMENT。否定/不确定资料提示需核对，不渲染为肯定适配。

priceComparisons按展示顺序输出全部唯一配对，comparisonScope=DISPLAYED_MATCHING_SKUS；leftProductId/rightProductId、LESS/EQUAL/GREATER及两位difference由本轮目录复核的匹配SKU价格计算，不采用旧索引最低价或改变排序。说明正文固定模板生成，无新模型调用；这是有界来源归因和展示价格比较，不证明开放场景语义、综合排名或性价比。

旧历史无assessment仍兼容；新字段严格校验并复算场景状态/引用和全部价格配对，缺失primitive/未知结论/跨商品引用/差额不符均使计划UNAVAILABLE，正文与已有引用保留。CLARIFY/SEARCH_FALLBACK不能携带assessment。完整规则见 [guide-candidate-assessment-contract.md](../day65/guide-candidate-assessment-contract.md)。

assessment.scenarioPolicy新增生成规则版本，新结果GUIDE_SCENARIO_LITERAL_V2；缺省/null旧历史归一为GUIDE_SCENARIO_LITERAL_V1，未知版本不可用。V2增加语句边界/当前商品主体及不确定、条件、转述/广告、指令阻断。历史无论声明哪个版本都按当前规则复核，旧误判不能借V1标签继续成为肯定依据；若不成立则计划UNAVAILABLE，历史正文和引用保留且不重新生成。68条合成开发参考样本及规则局限见 [guide-scenario-quality-contract.md](../day65/guide-scenario-quality-contract.md)，不据此宣称开放语义准确率或正式推荐质量。

### 7.15 导购偏好的显式清空、删除与库存开关

既有guide-proposals的MERGE支持最多10条完整受控中文命令，以逗号/分号组合。例如message="取消预算上限，删除规格「颜色」，不限库存"。也支持清空预算/下限/场景/分类/规格/排除品牌/全部偏好、取消排除品牌「品牌A」、明确删除规格代码「color」、仅看有货等，完整语法见契约。整条消息先解析，未知/否定/模糊或混合赋值与编辑为SEMANTIC_REVIEW_REQUIRED；重复/相反/重叠操作CONFLICTING_EXPLICIT_EDITS；均不签发部分提案。

响应新增服务器只读proposalSource=MODEL_SLOT_EXTRACTION|EXPLICIT_SLOT_EDIT。显式操作无promptVersionId/promptVersion、不调用Chat或要求抽取模板启用；成功仍为REVIEW_REQUIRED、完整proposedSlots和requiresConfirmation=true。客户端不能提交proposalSource，仍返回未知字段400。归属/Origin/revision、当前完整目录指纹、token确认幂等/TTL/reset边界不变。

清空分类不推断清空规格；可明确组合“清空分类，清空规格”。规格名称/别名须唯一，明确代码才可移除失效旧轴；剩余结果仍通过目录复核。未提及字段保留，无变化NO_SLOT_CHANGES且不续TTL。清空全部偏好只清槽位，不重置guideRound；新聊天才按原流程推进轮次。关闭库存限制允许缺货候选参与检索，不代表可下单。

旧模型提案缓存JSON字节保持兼容；新显式提案保存来源且不能借用模型Prompt元数据，旧二进制消费新格式/多版本发布未验收。本轮未部署。契约与证据见 [guide-explicit-slot-edit-contract.md](../day65/guide-explicit-slot-edit-contract.md)。

### 7.16 导购商品主图与真实发布链路

导购向量候选和普通回退的同SKU当前目录投影现在保留有效主图，媒体筛选与公开卡片一致：IMAGE、ACTIVE/PRODUCT_MEDIA且未删除，按主图/排序/ID选择。计划与历史的cover只允许空值/空串或规范`/api/v1/files/{positive-signed-long}/content`；拒绝外部/协议相对/签名查询或fragment、遍历、编码及非法ID。保存的是受控站内入口，当前文件ACL继续生效，下架后可404，历史不保存存储签名或对象元数据。

真实商品/主图/SKU创建、知识TXT上传→生产解析/分块/索引→发布→导购引用/历史已有实际HTTP补证。任务worker及商品alias在隔离测试中显式驱动，不证明调度、正式provider/语义质量或系统Gate。范围与失败修复记录见 [published-product-guide-contract.md](../day65/published-product-guide-contract.md)。

### 7.17 自动索引任务与导购可见性

启用生产商品/知识定时任务后，商品投影和知识解析索引由调度器自动领取推进。商品尚未写出可搜索的有效索引时不会出现新导购候选；知识任务RUNNING时publish返回409，任务SUCCEEDED后的版本仍为INDEXING，须已有授权publish接口复核后才作为新导购引用。后台I/O等待期间任务心跳和租约到期时间持续延长，查询API可响应。

上述时序已在单JVM、1s扫描/心跳和本地受控模型阻塞下经真实HTTP验证；测试仅显式初始化一次商品alias部署前置条件，不手动推进worker。默认生产时序/故障重试/抢占/多实例/容量仍独立待验。详见 [scheduled-product-guide-contract.md](../day65/scheduled-product-guide-contract.md)。

### 7.18 自动依赖失败、退避与恢复可见性

商品/知识索引依赖临时不可用时，任务进入RETRY_WAIT并释放租约；自动领取遵守存储的next_retry_at，第一轮退避30秒。失败商品保留旧投影，未完成知识不得发布或成为引用；恢复成功不替代明确知识publish。重试不创建新业务任务或重复分块/引用，成功清除任务错误码。

两类生产调度器各一次503→真实30秒退避→新owner重试恢复已有HTTP补证，无时间改写或手动worker。单JVM/本机合成模型测试不代表重试耗尽、崩溃抢占、多实例或正式provider验收。见 [retrying-product-guide-contract.md](../day65/retrying-product-guide-contract.md)。

### 7.19 索引自动重试预算耗尽

两类索引任务默认允许初次尝试加三次重试，依赖503连续失败按30/60/120秒退避；耗尽后job为FAILED、retryCount=maxRetry=3，商品outbox为DEAD，清空租约/nextRetryAt并保留完成时间。现有人工retry接口对耗尽任务返回409，不扩大预算。provider恢复不隐式重启旧终态任务，新的正常商品事件或知识版本仍可处理；知识成功索引仍须明确publish。

实际双调度器/HTTP与完整退避已有单JVM补证，恢复后观察10秒旧任务不再运行，不能代替无限期或进程死亡/租约抢占/多实例验收。见 [exhausted-index-jobs-contract.md](../day65/exhausted-index-jobs-contract.md)。

### 7.20 知识任务租约过期重领预算

知识任务RUNNING租约过期后自动重领消耗一次现存retryCount，与依赖失败/人工重试共用maxRetry；PENDING及到期RETRY_WAIT领取保留已消费次数，领取清除nextRetryAt。耗尽的过期任务及知识版本原子变为FAILED，任务错误码KNOWLEDGE_LEASE_EXPIRED、固定本地说明、finishedAt非空，清空owner/租约/心跳/下次重试，现有人工retry接口继续返回409。ACTIVE已发布版本仍不允许领取；不会自动发布知识或重置预算。

默认次数与租约时长不变，无接口或字段新增。MySQL逻辑过期/并发/旧owner/SQL回滚及实际HTTP依赖重试已有补证；OS进程死亡、真实60秒租约过期后重启抢占、多实例和迟到ES写入仍独立待验。见 [knowledge-lease-recovery-contract.md](../day65/knowledge-lease-recovery-contract.md)。

### 7.21 知识worker进程丢失后的恢复

知识worker进程丢失后，已有RUNNING租约保留到期，重启实例不能提前抢占；默认60秒租约到期后，同job由新owner接手并消费一次共享重试预算。恢复索引仍不自动发布知识，明确publish后才进入导购引用；任务/分块/引用不重复，历史及SSE回放不重新生成。

实际独立JVM强制终止/顺序重启与未改写60秒期限已有真实HTTP补证，API宿主仍活着。此证据只覆盖知识Embedding前一次死亡，商品进程、同时多实例、连续崩溃耗尽和迟到ES写入仍独立待验；没有新增接口/字段。见 [knowledge-process-crash-contract.md](../day65/knowledge-process-crash-contract.md)。

### 7.22 商品worker进程丢失后的投影恢复

商品worker进程丢失后，PROCESSING Outbox与RUNNING index job等待原60秒租约到期；新实例复用同一事件/任务，换新owner及token、共同消费一次重试。成功确认后清租约/token并推进search_version，重启后的下架事件仍可自动执行。业务版本v在ES采用外部_version=v+1，源文档version仍为v；后台esVersion是业务投影版本，不是ES内部版本号。

实际独立JVM死亡/顺序重启、到期前不抢占、知识已发布但商品ES写入前无候选，以及恢复导购/下架/历史已有HTTP补证。只覆盖Embedding前一次死亡，不代表ES写入后/SQL确认前死亡、同时多实例或全API故障；没有新接口/字段。见 [product-process-crash-contract.md](../day65/product-process-crash-contract.md)。

### 7.23 ES写入与SQL确认之间的恢复及读取语义

商品ES文档已写入/可搜索但SQL确认未提交时，后台esVersion/search_version可能滞后，Outbox/job仍处理中。它们是确认进度，不是查询可见性或权限门禁；当前导购仍以可搜索ES命中和实时SQL同SKU/上下架/分类/价格等资格复核。符合当前目录的卡片可读取，未发布知识继续不可成为资料依据。

实际JVM在该分界死亡、60秒后同事件/任务新租约重放已有验证：确认推进到业务4，ES源4/外部5、非空序号/任期和文档保持不变，支持既有幂等REPLAYED路径。不是ES/SQL分布式原子提交保证，未覆盖并发多实例和任意晚到请求；没有新增接口/字段或生产读取门禁。见 [product-postwrite-crash-contract.md](../day65/product-postwrite-crash-contract.md)。

### 7.24 管理员完整商品索引重建

基础路径为 /api/v1/admin/catalog/index-rebuilds，成功响应使用既有ApiResponse外层、application/json及Cache-Control: no-store。必须有真实JWT的maintenance:manage权限，并逐次复核当前DB ACTIVE用户、ACTIVE PLATFORM_ADMIN及维护授权；仅缓存/签名权限或普通商品运营角色不足以执行。新请求/执行默认关闭；启用前所有商品writer必须识别持久代际并使用同一模型契约，旧读alias应已正确初始化。

| 方法/后缀 | 成功 | 输入及结果 |
|---|---:|---|
| GET /preview | 200 | 无query；当前持久active代、契约指纹、维度、目录行数/可能向量行数、最坏调用预留及确认限额 |
| GET 基础路径 | 200 | 可选cursor、limit；默认20/上限50，主键倒序keyset，items及可选nextCursor |
| GET /{jobId} | 200 | 无query；该namespace任务的只读详情 |
| POST 基础路径 | 202 | requestId、expectedActiveGeneration、expectedContractFingerprint、maxProducts、maxEmbeddingCalls、confirmation=REBUILD |
| POST /{jobId}/cancel | 200 | 唯一字段confirmed=true；PENDING/BUILDING/READY可取消，自然幂等 |
| POST /{jobId}/publish | 202 | sourceGeneration、targetGeneration、contractFingerprint、confirmation=PUBLISH；必须与详情一致 |

requestId为规范小写带横线UUID；jobId/cursor为规范正十进制signed-long，无符号前缀、前导零或溢出均400。JSON整数不接受字符串/小数/溢出；maxProducts=1..10000、maxEmbeddingCalls=1..40000。maxProducts约束付费回填行数，调用上限为maxRetries+1的保守预留，tombstone占0、不确定失败/取消不退款；它不是整个系统并发商品更新的总成本。当前目录发布覆盖另有10000行界限。未知/重复字段、尾随JSON、额外query及客户端索引名/namespace/actor/model/lease参数一律拒绝。OpenAPI声明独立闭合请求/响应模型与bearerAuth，不能借通用Page/Preview模型覆盖其他接口。

同管理员/同requestId/规范内容重复返回原任务，不新增成本或审计；更改内容409。失败/取消历史重放仍返回原终态，新明确请求分配未使用的新代。历史/详情/取消及原请求重放仍须当前授权，但可在执行开关或provider不可用时保留安全读取/操作。分页只接受一次cursor和limit；没有更多记录时nextCursor可省略，客户端不能发送空串代替省略。

详情包含id/jobNo/status、sourceGeneration/targetGeneration、dimensions、maxProducts/maxEmbeddingCalls、processedProducts/reservedEmbeddingCalls、contractFingerprint、固定errorCode及可用时间；不暴露namespace、requestHash、owner/token/provider配置或上游正文。reservedEmbeddingCalls是最坏额度预留，不等于实际HTTP次数；当前每日预算仍按模型端口每次尝试独立约束。

生命周期PENDING→BUILDING→READY→PUBLISHING→PUBLISHED，构建也可能FAILED/CANCELLED。READY只表示新代已构建，不移动旧读alias或提前推进search_version。发布须单独明确确认，申请先持久化PUBLISHING/发布者/审计；相同确认自然重放，已发布不重复切换。PUBLISHING不能取消或猜测失败回退；错误结果保留任务，按实际alias恢复，完成分项安全确认后才释放namespace活动槽。发布前旧发布者撤权阻止新的切换，另一当前管理员可明确重新确认并审计；actual alias已target时安全收尾不受旧发布者撤权阻断。

400为输入/确认无效，401为JWT缺失/无效，403为权限/当前DB角色不符，404为任务不存在，409为并发/状态/代际/契约/幂等冲突，503为执行未启用或依赖不可用；后台执行失败以任务固定码表达，不隐式增加预算。202可能返回原终态的幂等重放，不表示重新启动。旧index-jobs查询/人工失败重试接口不被此独立重建资源替代。

上架商品的通用PATCH编辑现在与PRODUCT_UPSERT事件同事务提交；事件写入失败返回503并回滚商品内容与业务版本。保留空品牌为NULL，避免将其变成无效品牌0。后续自动worker读取持久active代；普通编辑的模型调用按正常每日预算计量，不冒充重建任务额外预留。DRAFT/OFF_SALE编辑维持既有策略，重新上架时由状态事件生成当前快照。历史已发生但未投影的编辑不自动追溯消费模型额度，可通过新的明确全量重建修复。

保留旧物理索引、不清空、不自动删除、不SQL模糊回退。全量重建不是模型迁移或单品修复接口；混合旧静态writer、发布后直接回退旧二进制及任意外部并发手动改alias未验收。当前HTTP/自动调度验证进度见 [product-rebuild-http-contract.md](../day65/product-rebuild-http-contract.md)，内部发布与故障边界见 [product-rebuild-publication-contract.md](../day65/product-rebuild-publication-contract.md)。

## 8. 变更规则

1. 增加可选字段属于兼容变更，但仍需更新 OpenAPI 和契约测试；
2. 删除字段、改类型、改枚举语义、改错误码含义属于破坏性变更；
3. 破坏性变更必须新增 API 版本，不能静默修改 `/api/v1`；
4. Controller、前端类型和 Mock 必须以同一份 OpenAPI 契约为准；
5. 当前文档冻结的是公共外层契约，不代表任何商品、订单、认证或 RAG 业务接口已经完成。


### 7.25 管理员单品索引修复

要求 JWT maintenance:manage 与当前数据库 ACTIVE 平台管理员授权，响应 JSON/no-store。商品运营角色即使有维护grant仍不获得全目录发布权限；列表/详情/取消/明确发布沿用7.24。

- GET /api/v1/admin/catalog/index-repairs/preview?productId={id}：唯一规范正Long字符串；返回productId、activeGeneration、contractFingerprint、dimensions、products、targetIndexable、maximumAttemptsPerProduct、maximumCallReservation、maximumProductsLimit=10000、maximumEmbeddingCallLimit=4。模型预留只计目标，products仍计全目录复制。
- POST /api/v1/admin/catalog/index-repairs：唯一七字段requestId、productId（字符串）、expectedActiveGeneration、expectedContractFingerprint、maxProducts（1..10000）、maxEmbeddingCalls（1..4）、confirmation=REPAIR。UUID规范小写、64位小写hex指纹；重复/缺失/额外字段、尾随JSON、类型转换及额外query拒绝。202返回RebuildView，READY后仍须独立PUBLISH。
- RebuildView新增operation=FULL_REBUILD|PRODUCT_REPAIR和repairProductId（全量为空或省略）。同actor/UUID与全量受理共用幂等空间；同内容返回原任务，目标/类型/额度改变409；重放仍复核当前授权。
- 来源必须为同契约PUBLISHED代，否则409并先明确全量重建；目标不存在404，旧代/指纹或活动任务冲突409，预算不足400，依赖故障503。复制核对已有mapping、精确业务/外部版本及嵌入文本，当前SQL重组元数据；非目标缺失/不符不自动付费重算。
- 详情使用固定码REPAIR_SOURCE_CONTRACT_UNVERIFIED、REPAIR_SOURCE_NOT_CURRENT、REPAIR_SOURCE_UNAVAILABLE、REPAIR_TARGET_DISAPPEARED等白名单。目标预留/调用可能早于后续复制失败，额度不退。每日预算与正常增量独立。
- 创建完整新代且只目标生成向量，READY保留当前读代，发布后严格external=businessVersion+1、商品业务版本不变、旧索引保留。复制为O(N)；模型配置指纹不证明向量语义质量或同名权重不变，不支持同代混写不同模型或旧writer。

真实MySQL/Redis/ES/MinIO与本机模型HTTP场景通过：4个API创建商品（3在售/1草稿）、53应用HTTP（3登录/1OpenAPI）、8Embedding/Chat0；全量3调用、单品1、非目标损坏失败场景0、墓碑修复0，另取消修复保留1预留，最终代6/业务版本4未改。OpenAPI七字段闭合schema/202、当前DB撤权403、幂等变目标409与V19范围约束有断言。正式UI/provider质量/容量/多实例仍待。


### 7.26 管理员旧商品索引代清理候选

GET /api/v1/admin/catalog/index-cleanup-candidates，JSON/no-store，当前DB ACTIVE平台管理员与maintenance:manage。仅cursor（规范正jobId字符串）和limit（1..20，默认10），重复/未知/额外namespace参数400。按当前namespace重建任务id降序返回有限页，不枚举未知物理索引；无删除方法。

响应items/nextCursor、activeGeneration、observedReadGeneration、routingRevision、rollbackGeneration、retentionDays=7、observedAt；候选含jobId、generation、jobStatus、finishedAt、physicalIndex、indexPresent、indexUuid、eligible、protections、candidateFingerprint（仅eligible）。物理名/UUID为后续具体对象复核提供依据；指纹只是观察摘要，不授予删除权限，下一步必须重新检查。

保护码：ACTIVE_GENERATION、CONFIGURED_GENERATION、ROLLBACK_GENERATION、BUILDING_GENERATION、UNRESOLVED_PUBLICATION、TASK_NOT_TERMINAL、COMPLETION_TIME_UNKNOWN、RETENTION_PERIOD、INDEX_HAS_ALIASES。任务终态至少7天、索引存在且无保护原因才eligible；缺失索引不是可删候选。保留上一发布任务的来源代；7天仅为候选策略，正式保留期限/删除批准尚待。

读SQL授权/状态在独立短只读事务内，ES读在事务外，返回前重检授权/route/活动意图与actual read alias。代际变化409，当前授权撤销403，依赖或SQL/alias不一致503；仅未决PUBLISHING从源SQL到目标alias窗口允许并保护源/目标。别名须单一、ON_SALE过滤、nonwrite无routing。此资源不创建/删除索引、切alias、修改历史或调用模型。

另：商品worker的首次部署alias初始化需显式smart-mall.search.product-worker.initialize-read-alias=true（默认关闭），且没有持久路由/任务历史。它不是已发布新代的恢复路径；正常发布恢复仍按7.24。后台删除受理/执行/恢复见7.27；当前预览资源仍不执行删除，实际删除须有具体对象范围授权。

7.26验证补记（2026-10-27）：清理预览19实际应用HTTP（1OpenAPI）通过；原修复53HTTP/8Embedding分列不重计。最终同一命令908应用单测/168类及45IT/12类通过，零失败/错误/跳过。新增15unit（预览11/初始化保护4），扩展既有1个HTTPIT，无新增JUnit集成类/总数；定向11/18和首轮独立HTTP1不累加。1272声明输入执行前后无漂移，14本轮/适配源码及1并行provisioner源码分别标注，9证据由独立校验器HASHES_MATCH绑定。以上为预览归档阶段；后续明确删除与人工核对见7.27/7.28。


### 7.27 明确确认的旧商品索引代删除任务

要求JWT maintenance:manage及当前DB ACTIVE平台管理员，响应JSON/no-store。执行开关smart-mall.search.product-cleanup.enabled默认关闭，预览资源7.26继续只读。

- POST /api/v1/admin/catalog/index-cleanups：闭合六字段requestId（规范UUID）、sourceJobId（规范正Long字符串）、physicalIndex、indexUuid、candidateFingerprint（64位小写hex）、confirmation=DELETE_INDEX；只接受当前namespace新预览中的同一个eligible对象，202返回任务。改变同actor/UUID内容409，同对象UUID仅一任务。重复/尾随/未知/缺失/类型转换或额外query拒绝。
- GET同路径：cursor规范taskId字符串，limit1..20默认10的keyset页；GET /{taskId}详情。
- POST /{taskId}/cancel：唯一confirmed=true，首次尝试登记之前可取消，已取消自然重放；有任何登记之后409。
- POST /{taskId}/resume：唯一physicalIndex/indexUuid/candidateFingerprint/confirmation=DELETE_INDEX，只有REVIEW_REQUIRED或CANCELLED可用当前新eligible预览重新明确批准；并发或重复已批准状态409。新authorizedBy审计保留原requester和累计登记。
- Task状态PENDING/DELETING/COMPLETED/CANCELLED/REVIEW_REQUIRED；返回确切物理名/UUID、sourceJobId、requestedBy/authorizedBy、reservedDeleteAttempts、retryWindowAttempts、outcome、固定errorCode和时间，不暴露owner/token/requestHash。outcome为DELETE_CONFIRMED或ABSENT_CONFIRMED。registered次数不是实际HTTP计数，登记后未发出也保留。
- 60s fenced lease/心跳、每次授权最多3次登记；未知结果/超时/SQL确认失败保持DELETING、30s延期，观察缺失可在原授权人撤权后完成历史缺失确认，不发新DELETE。新UUID/alias/资格/权限变化进入REVIEW_REQUIRED；无条件自动扩展删除范围被拒。
- DELETE采用唯一派生物理名，执行前再次检查当前资格/UUID/所有alias/实际读代。物理UUID guard是预读检查，并非ES原子CAS；不支持并发手工同名重建或任意迟到旧请求。REVIEW_REQUIRED对缺失/替换对象的只观察终结见7.28，不通过resume扩大旧UUID删除授权。

V20为新增持久意图/审计关联的纯DDL，业务表80；既有库未迁移。真实MySQL/ES与自动HTTP链及完整回归已通过并归档；无真实provider或生产删除。

7.27验证补记（2026-10-28）：最终同一命令931应用单测/173类及58IT/13类全部通过，新增23unit/13内部IT、扩展既有HTTP1类；此前34定向、混合14与补跑2IT不累加。1298声明Java/SQL/build输入执行前后无漂移，32本轮源码与12份证据由独立校验器HASHES_MATCH绑定；继承的其他配置用例包含在总数中，不归本轮新写。删除32应用HTTP、执行13IT与预览19/原修复53分列，以上为原删除阶段；后续人工只观察终结见7.28。


### 7.28 原商品索引UUID缺失或替换的人工核对终结

GET /api/v1/admin/catalog/index-cleanups/{taskId}/reconciliation-preview与POST同任务/reconcile，JSON/no-store，JWT maintenance:manage及当前DB ACTIVE平台管理员。GET不接受query；POST唯一physicalIndex、indexUuid（原）、observedIndexUuid（当前字符串或显式null）、observationFingerprint、confirmation=CONFIRM_ORIGINAL_ABSENT五字段。observedIndexUuid即使预览响应省略空字段，确认请求也必须传null；重复/尾随/未知/缺失/非规范内容或额外query拒绝。

预览区分INDEX_ABSENT/UUID_REPLACED/ORIGINAL_PRESENT，只有REVIEW_REQUIRED/CANCELLED且原UUID缺失才可核对。closed原索引仍算存在；同名替换对象和其alias保留。两次新元数据读及指纹匹配后，SQL锁/完整任务快照和当前角色重检，完成COMPLETED/ABSENT_CONFIRMED与人工核对审计同事务。原requester/authorizedBy、累计和窗口次数不改，实际确认人记审计actor。

200返回TaskView；完全相同确认以既有人工审计证明自然重放，不再访问ES/新增审计，仍须当前授权。不同证明、普通worker已完成但无此人工证明、原对象存在或任务/观察变化409；权限403、依赖503。此动作不依赖执行开关/模型，不增加DELETE许可或调用删除端口；关闭执行开关的真实HTTP已验。元数据与SQL非分布式原子，不能承诺之后物理名永远缺失或撤回任意迟到旧调用。

最终同一命令943应用单测/174类、67IT/14类全部通过，新增12unit、8内部核对IT和1关闭执行开关的HTTP IT，另扩展既有修复HTTP20请求；定向21/33unit、20内部IT与2HTTP IT不累加。1303个声明Java/SQL/build输入执行前后无漂移，14本轮源码和13份证据经独立校验器HASHES_MATCH绑定，V1–V20均未改；YAML/seed仅另记归档时hash。
详见 [product-index-reconciliation-contract.md](../day65/product-index-reconciliation-contract.md)。7.26/7.27“后续待补”描述为各归档阶段状态；此7.28补齐人工终结，原预览/修复/删除计数保持阶段语义。B05/G3/G4/P0仍部分完成。


### 7.29 商品当前读代的实时版本对账

GET /api/v1/admin/catalog/products/{productId}/index-diagnostic，规范正Long且无query，JSON/no-store。当前DB ACTIVE商品运营/平台管理员及catalog:manage/index-job:manage双权限，错误角色即使持有grant也403；读取后再次查库。

返回businessVersion/confirmedProjectionVersion（SQL确认）与独立esSourceVersion/esExternalVersion/esDocumentStatus（可省略空值），版本均十进制字符串；另有productStatus/deleted/expectedSearchable、documentPresent、activeGeneration/routingRevision/physicalIndex/indexUuid和UTC observedAt。lastIncrementalSuccessAt仅该商品跨代增量成功任务时间最大值，可空，非当前读代最后同步/发布时间。

comparison为VERSION_MATCH、MISSING_DOCUMENT、ABSENT_NOT_INDEXABLE、INVALID_DOCUMENT、VERSION_CONFLICT、ES_BEHIND、ES_AHEAD或STATE_MISMATCH，核对external=source+1，正确OFF_SALE墓碑保留。原商品详情esVersion继续表示SQL search_version；SQL确认2和实际ES源4/外部5可同时返回，不能偷换二者。

实际过滤读alias/UUID前后核对、最后SQL权限/catalog/route重检，变更409，SQL商品无404，依赖503不冒充文档缺失。realtime仅GET三个元数据字段，无模型/任何索引或业务写入。VERSION_MATCH不是完整内容/向量/刷新可检索或质量证明，观察非分布式原子。

最终同一命令979应用单测/178类及14相关IT/7类全部通过；新增36unit/4类、1HTTP IT/28应用HTTP（含3登录、1OpenAPI）。36定向与首轮失败1IT不累加，之前67IT属于前一阶段、当前未全数重跑。1315个Java/SQL/build输入执行前后无漂移，13本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V20未改，YAML/seed仅归档时另记hash。
详见 [product-index-diagnostic-contract.md](../day65/product-index-diagnostic-contract.md)。B05及系统Gate保持部分完成。


### 7.30 商品范围的运营单品修复

/api/v1/admin/catalog/products/{productId}/index-repairs提供GET /preview、POST基础路径、GET基础路径及/{jobId}、POST /{jobId}/cancel、POST /{jobId}/publish。当前DB ACTIVE商品运营/管理员角色加catalog:manage/index-job:manage双权限，JSON/no-store；范围不符的全量/其他商品路径任务404。

受理唯一requestId、expectedActiveGeneration、expectedContractFingerprint、maxProducts1..10000、maxEmbeddingCalls1..4、confirmation=REPAIR六字段，目标仅规范路径商品；发布唯一sourceGeneration/targetGeneration/contractFingerprint/confirmation=PUBLISH_REPAIR四字段；取消唯一confirmed=true。规范ID/UUID/指纹、闭合/严格类型、无额外query；历史cursor/limit1..20默认10的商品范围keyset。返回7.25的RebuildView与PRODUCT_REPAIR/repairProductId。

执行仍是同契约已发布源、仅目标重嵌入/其他向量严格复用、整代复制及明确覆盖验证后切换；不改业务版本，不为坏非目标自动付费补算。模型预算只覆盖目标，复制行数和已花费用途分开。同actor/UUID与旧受理共幂等域，改目标/额度409；READY未发布，PUBLISHING不可取消。

当前执行授权按实际持久operation：FULL/cleanup仍maintenance管理员，REPAIR还可用当前商品角色双权限。管理员旧入口仍维护权门禁；单撤maintenance不撤销仍有效的独立修复能力。新入口不能消费全量任务，其他商品路径不符404；新许可前撤权阻止执行，已TARGET对账保留原安全收尾。审计不再把运营角色硬记管理员。

最终同一命令1006应用单测/179类及69IT/16类全部通过；新增27unit（service9/预留2/切换1/闭合controller15）、1个V20升级IT，扩展既有HTTP38请求。74定向及4专项IT不累加。1321声明Java/SQL/build输入执行前后无漂移，20本轮源码与16份证据经独立校验器HASHES_MATCH绑定；V1–V20不变，仅追加V21。YAML/seed仅归档时hash。
V21仅新增商品历史复合索引，80业务表，需先迁移/全部worker升级，混合旧worker不支持；既有库未迁移。详见 [product-scoped-repair-contract.md](../day65/product-scoped-repair-contract.md)。系统Gate均NOT_EVALUATED。


### 7.31 旧商品任务当前授权与事务重试审计

5.44列表/详情/retry保持路由、字段、筛选、累计上限和退避，成功no-store；JWT入口index-job:manage之外，当前DB ACTIVE商品运营/管理员角色加catalog/index双权限必需。retry短READ_COMMITTED事务入队前后查授权，job/outbox状态、计数、下次时间与PRODUCT_INDEX_JOB_RETRY_REQUESTED审计同提交；拒写503、更新后其他连接已提交撤权403都回滚两队列。

审计actor/实际角色、请求trace、新次数/UTC毫秒nextRetryAt可由管理员audit:read查询；运营不新增审计权。并发202+409/一次审计，已排队重复409，缺失/非商品404，无或错配Outbox/耗尽409。仅原失败任务排队，不恢复耗尽预算、不建新代/调用模型，不召回后续已受理事件。

最终同一命令1012应用单测/179类及18相关IT/8类全部通过；新增6unit/1实际HTTP IT（30请求含3登录、2审计查询），旧MockMvc3例补持久身份与生命周期。13定向、8专项及首轮1012/18不累加，前一阶段69IT未全数重跑。1322声明Java/SQL/build输入执行前后无漂移，7本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V21未改，YAML/seed仅归档时hash。
详见 [product-index-job-retry-contract.md](../day65/product-index-job-retry-contract.md)。旧MockMvc生命周期残留已修正并完整同范围复验，系统Gate仍NOT_EVALUATED。


### 7.32 知识任务当前授权与生命周期重试审计

列表/详情/retry保留knowledge:manage入口并复核当前DB ACTIVE用户、ACTIVE客服/运营/管理员角色及活动grant。默认FAQ-only不新增权限，明确获knowledge:manage的客服无需商品双权限。成功no-store；ID须1..Long.MAX_VALUE。已删除来源/缺失/非知识任务404，非法ID400。

retry短READ_COMMITTED事务在入队前后查询当前授权，joined CAS同时校验来源ENABLED/未删除、版本UPLOADED/PARSING/INDEXING/FAILED、任务FAILED/非DONE/原次数匹配且未耗尽，原任务RETRY_WAIT/次数+1并清旧故障/租约，KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED审计同提交。入队后已提交撤权403、审计故障503均回滚；并发202+409/一审计，重复排队409。来源/版本不改，不自动ACTIVE，不重置累计预算/退避，不创建新代或直接调用模型。

审计使用当前实际活动角色、actor/请求trace/new retryCount/UTC毫秒nextRetryAt，响应与DB一致。任务DTO只输出15个本地允许错误码的固定摘要；未知码统一KNOWLEDGE_INDEX_FAILED，无码不回显孤立消息。其他知识DTO独立待审。

最终1026应用单测/180类、37相关IT/9类通过；新50HTTP（5登录/2审计查询）最终5排队/5审计/0模型预算/0新分块，worker关闭仅证明排队受理。1324输入/9源码/6证据一次HASHES_MATCH，V1–V21不变。完整范围、首轮测试夹具修正和限制见day65/knowledge-index-job-retry-contract.md；B07其余入口授权/UI/正式资料质量/G3/G4/P0仍部分完成。


### 7.33 知识版本发布当前授权与事务审计角色

publish/rollback/disable保留knowledge:manage入口和expectedSourceVersion请求，成功JSON/no-store。按B08 R4/R6，必须当前DB ACTIVE未删除用户、ACTIVE商品运营/管理员角色及当前knowledge:manage；FAQ或明确获知识任务权限的客服不能执行B08。

服务在SQL事务外的真实ES验证前先查当前权限；最终短READ_COMMITTED/5s事务在来源加锁前和版本/来源写后审计前再查。验证后或写后已提交撤权403阻止提交/全回滚，审计失败503同样回滚。仓储移除actorRole形参，审计取当前SQL实际角色（管理员优先于运营），保留actor/trace/状态/来源版本。disable不依赖ES，原完整快照验证/单ACTIVE/来源CAS不变；sourceVersion支持0..2147483646更新，最大int拒绝400，并发停用200+409。

最终1034应用单测/180类、26相关IT/6类通过；既有真实FAQ27HTTP之后新增31观察（3登录/2审计查询），新增4成功动作/4审计及4真实验证读取，模型调用新增0。旧阶段来源版本3/审计3，新终态来源版本7/审计7、ACTIVE/1文档/1分块/2历史引用，阶段事实不混用。1325输入/8源码/5证据一次HASHES_MATCH，V1–V21不变。详见day65/knowledge-publication-authority-contract.md；明确确认/原因、UI及正式质量容量/G3/G4/P0仍待。


### 7.34 来源管理当前授权、事务审计与私有预览

来源CRUD/列表/详情、版本列表和分块预览保留knowledge:manage入口，并检查当前DB ACTIVE未删除用户、ACTIVE客服/运营/管理员角色及当前知识权限；FAQ-only和错误工作角色带grant403，额外获权客服无需商品双权限，B08发布范围不扩大。成功JSON/no-store；来源/商品/版本ID为1..Long.MAX_VALUE，写版本为0..2147483646。

来源写入短READ_COMMITTED/5s事务先授权、原规则/CAS写入、必要任务版本终止，再复核同actor并追加KNOWLEDGE_SOURCE_CREATED、KNOWLEDGE_SOURCE_PRODUCT_UPDATED、KNOWLEDGE_SOURCE_METADATA_UPDATED、KNOWLEDGE_SOURCE_STATUS_UPDATED审计同提交，目标AI_KNOWLEDGE_SOURCE。create移除actor参数，审计取当前SQL实际角色/请求trace、前后状态/归属/版本及标题/描述SHA-256，不记原文。四类审计拒写503、实际写后已提交撤权403均全回滚；并发停用200+409。停用清任务heartbeat，启用不重置或自动重启，仍需原明确retry。

私有预览Propagation.NEVER，读取解析前/返回前查当前权限；真实内联解析在SQL事务外，读后撤权403不返回内容。原安全白名单漏PATCH /knowledge/sources/*/status，现仅补此精确authenticated路由，匿名401/错误角色403/当前获权角色200已验。

最终1070应用单测/182类、47相关IT/10类通过；新增69HTTP（5登录/2审计查询）最终2来源/8来源审计/1重试审计，模型预算0、调度关闭仅证明受理。1331输入/19源码/6证据一次HASHES_MATCH，V1–V21不变。详见day65/knowledge-management-authority-contract.md；上传的当前授权/审计与SQL/对象存储提交补偿、其他版本DTO脱敏、B08确认/原因、UI及正式质量/G3/G4/P0仍待。


### 7.35 知识上传暂存、原子登记与提交结果核实

原multipart /knowledge/sources/{sourceId}/versions保持字段/202 PENDING，成功no-store；actor改由当前principal获取。R3/R4/R6+knowledge:manage贯穿预检/暂存/存储前/最终登记前后，B08不扩权。预检/暂存/最终登记为独立短事务，receive及存储put/get/delete无实际SQL事务；最终文件ACTIVE、版本、PENDING任务与KNOWLEDGE_VERSION_RECEIVED审计同提交，修复旧文件REQUIRES_NEW提前激活。

来源暂存版本/启用状态、hash查重、当前权限及精确自有文件状态在最终提交重检；来源锁串行分配版本号。审计包含实际actor/角色/trace、来源/版本/文件/任务/hash/大小，不记桶/key/文件名/正文。失败先核实完整回执：已提交可恢复同次202；观察不可用503但保留可能已登记对象。仅确认无引用的匹配自有UPLOADING/FAILED文件可提交FAILED后补偿删除，ACTIVE/有引用/归属不符或观察不可用均不删。

新40应用HTTP覆盖真实SQL提交后两次确认丢失、SQL审计回滚、put后及登记写后撤权、来源变化和并发同内容202/409。最终4登记/4上传审计，4ACTIVE+8FAILED元数据，5对象中1为清理失败保留；worker关闭/0模型预算，明确恢复入口继续待。最终不可变快照1134应用单测/188类、48相关IT/11类通过，上传自身新增20unit/2类/1HTTP IT，其他并行改动不归本轮。

1360复制输入无漂移，独立校验器覆盖快照1348 Java/SQL/build；额外12资源/config/seed另核对。当前原工作区仅12自有Java+21迁移+3POM=36声明输入与快照一致、两边HASHES_MATCH，不声称整个共享树固定。详见day65/knowledge-upload-registration-contract.md及snapshot-inputs证据。V1–V21不变，失败/中断上传恢复、其他DTO/B08确认、UI/正式质量/G3/G4/P0仍待。

### 7.36 自有失败与停滞知识上传的明确清理

新增 GET /admin/knowledge/uploads（cursor/limit）、GET /{fileId}、POST /{fileId}/cleanup。当前DB R3/R4/R6+knowledge:manage，严格本人/知识桶/KNOWLEDGE；管理员也不能越过owner。列表仅未删除FAILED/UPLOADING，详情可显示本人受保护ACTIVE或已清理DELETED；成功no-store。规范正Long与闭合查询；POST仅 fingerprint（64小写hex）、confirmation=DELETE_UNREGISTERED_UPLOAD 两字符串，拒绝多余/重复字段及尾随JSON。OpenAPI请求与返回模型闭合，不返回对象地址或租约token。

静态元数据指纹绑定本人文件，10分钟静默期、合法服务端随机key、任何已知引用保护。短事务将过期UPLOADING转FAILED以阻止原上传恢复激活，创建同file唯一意图、REQUESTED/CLAIMED审计及60秒token租约。未过期忙409，明确重试可接管过期租约；无自动删除worker。每次HEAD/DELETE前短事务复核当前授权/owner/指纹/FAILED/引用/token，存储委托无实际SQL事务。

初始HEAD缺失无需DELETE；对象存在先提交删除许可及审计，再DELETE并HEAD确认缺失。每意图最多3次许可，耗尽REVIEW_REQUIRED后只允许确认缺失完成，仍存在409且无第4次DELETE。次数为应用端口边界，SDK底层重试另有边界。完成将DELETED文件、COMPLETED意图及完成审计同事务提交；删除确认丢失可查缺失补完成，完成提交确认丢失可查完整回执恢复200。自然重放不调用存储。审计拒写时物理删除不可回滚，保留FAILED/可恢复意图供后续确认缺失。

401未认证/403当前权限不符/400契约非法/404非本人不可见/409保护、变化、忙或预算耗尽/503依赖故障。审计仅fileId/status/deleteAttemptCount/outcome/errorCode及当前actor/角色/trace，内部故障释放不伪造当前角色。V22追加意图表/约束和文件owner状态索引，81业务表；V1–V21不变，未迁移现有库。SQL/存储非分布式原子、任意迟到PUT/外部ABA/多实例及生产DDL容量未验。完整状态机、专项证据与发布边界见 day65/knowledge-upload-cleanup-contract.md；B07与系统Gate仍部分完成。

### 7.37 知识版本与任务的公开失败摘要

GET /admin/knowledge/versions（包括分页/状态筛选）、GET /admin/knowledge/jobs 和 GET /admin/knowledge/jobs/{jobId} 的 errorCode/errorMessage 统一由 API 白名单生成，版本接口不再透传数据库诊断。精确认可21种代码时保留代码并使用固定摘要；未知非null代码（包括空白/大小写或换行变体）降级为 KNOWLEDGE_INDEX_FAILED / Knowledge indexing could not be completed.；null代码同时抑制孤立message。任务原15种摘要保持，并补识别实际文档读取/完整性/内联校验/来源停用6种代码。完整固定词汇见 day65/knowledge-failure-redaction-contract.md。

不修改历史SQL诊断、worker、状态机或其余DTO字段/类型；当前DB R3/R4/R6+knowledge:manage、分页筛选及成功no-store不变。后台诊断不等同公开摘要，也不凭FAILED状态猜测缺失代码。无新迁移或现有库操作；本项不代表任意元数据过滤、31类真实provider故障或系统验收。

最终固定副本1246应用单测/195类、63相关IT/16类通过，新66HTTP观察（含5登录）证实31组版本/任务原始记录不变、响应均无合成诊断；1399输入无漂移，快照1382与当前31声明输入分别HASHES_MATCH。完整证据与边界见knowledge-failure-redaction-summary/snapshot-inputs-20261029，B08明确确认/原因与UI/正式质量/G3/G4/P0仍待。

### 7.38 知识发布、回滚、停用的明确确认与原因审计

POST /admin/knowledge/versions/{versionId}/publish、rollback、disable 保留路径/200响应，但不再接受未确认的旧请求。publish/disable严格二字段 expectedSourceVersion、confirmation；rollback严格三字段，额外reason。confirmation精确为 PUBLISH_KNOWLEDGE_VERSION:{versionId}:{expectedSourceVersion}、DISABLE_KNOWLEDGE_VERSION:... 或 ROLLBACK_KNOWLEDGE_VERSION:...，绑定操作、目标与来源并发版本。规范正Long，来源版本为JSON整数0..2147483646；未知/重复字段、尾随JSON、查询参数及跨操作/目标/版本确认400。

回滚原因CRLF转LF、String.strip后非空、最多500 Unicode code point，禁止LF以外ISO控制字符；发布/停用不接收无用reason。服务及最终JDBC事务入口均要求校验后的匹配consent，没有未确认旧重载。R4/R6当前DB发布授权、ES核验与来源/版本状态机保持；正常确认不能绕过既有409/403/503。

版本/被替换版本/来源版本与KNOWLEDGE_VERSION_*审计同事务。after保留原状态/来源版本/替换版本，增加confirmedAction、confirmationSha256、reason、reasonSha256；确认只存SHA-256，回滚原因保存规范原文与UTF-8摘要，其他动作原因null。当前实际角色/trace绑定审计；拒写或写后撤权全回滚。动作响应不增加原因或hash字段，原文按既有管理员审计读取权限可查。无新迁移、不回填旧审计。

管理端发布/停用输入“发布 vN”/“停用 vN”，回滚输入原因及“回滚 vN”；API客户端构造绑定确认并传递真实原因。来源版本在打开确认时捕获，取消不提交，拒绝保留输入。需后端与管理端协调发布，新客户端配旧后端不能证明原因已落审计；本轮未部署。旧来源版本重复请求409，不承诺跨请求成功重放或未知提交恢复。完整约束与证据见day65/knowledge-publication-consent-contract.md，旧引用全套HTTP/UI追溯、正式质量/容量/多实例及系统Gate仍待。

最终固定输入回归1405应用unit/201类、70IT/22类全部通过；管理端类型检查与333测试/40文件通过，自身新增68unit/1直接仓储IT用例/9前端测试，实际新30HTTP观察。后端1410输入稳定，快照1393与当前49声明输入分别HASHES_MATCH；另17资源与前端179输入单独核对。v2主manifest包含14证据及追加归属澄清，原证据保留；并行履约/客服测试增量不归B08。详细计数、失败尝试与限制见专项契约及当日报告。

### 7.39 知识动作历史提交结果的明确核实

新增POST /admin/knowledge/versions/{versionId}/{publish|rollback|disable}/result，复用§7.38原完整闭合确认体（回滚含原reason），无额外query。POST只读核实，避免原因进URL，不重新执行动作/ES/模型/存储，不新增审计。JWT knowledge:manage之外，读取前/返回前均查当前DB活动R4/R6发布权限；仅查询当前actor原动作，管理员也不代查别人。

成功200/no-store：observation=COMMITTED且receipt为auditId、recordedAt（审计创建时间/UTC）、result（原动作结果）；或UNCONFIRMED且receipt显式null。observedVersionStatus、observedSourceVersion与历史result分别表达当前一次SQL观察和该次已提交结果；并发时两次读取非原子，不能据此自动重试。精确匹配actor/目标/动作/确认hash/规范原因hash，校验审计前后状态、来源版本+1、原因/替换版本及实际角色；多匹配或匹配字段不一致503。缺失/已删除来源404、当前撤权403、依赖不可用503均不伪装UNCONFIRMED。

UNCONFIRMED仅表示当前无法证实提交，不能确定未提交；无匹配、在途、其他actor/原因或旧/不可用历史证据均不能借当前ACTIVE推断成功。管理端失败后保留本页原请求上下文，提供明确核实按钮；待核实期间禁止重复动作，成功后刷新，未证实/核实失败保留输入，也可明确结束后重新确认。原原因不持久化到浏览器/URL，页面卸载后无跨浏览器恢复。既有动作POST旧来源仍409，不新增跨请求200重放。契约与最终证据见day65/knowledge-action-result-contract.md；无新DDL或部署，B08历史引用HTTP/UI及系统Gate仍待。

最终固定输入1459应用unit/203类、85IT/17类及管理端类型检查/342测试全过；新54unit/21仓储IT用例/22HTTP观察/9前端测试，既有与失败尝试不相加。后端1420输入稳定，当前37输入/13证据与快照1403分别HASHES_MATCH，额外17资源及前端179另核；V1–V22未改。真实提交后独立连接观察再注入响应丢失、读后撤权、池满503/恢复均验；六个此前其他旅程本轮未重跑。详见knowledge-action-result专项契约和2026-10-30报告，Gate仍NOT_EVALUATED。

### 7.40 既有消息接口的旧知识引用快照验证

GET /assistant/sessions/{sessionId}/messages 路由/响应保持：有效JWT或已有游客cookie界定owner，无owner401且不新发cookie；有owner但不匹配或已软删会话200空items/hasMore=false，管理员/运营没有owner旁路。limit1..100及成功no-store不变，先限制消息再联接citation。senderType/sequenceNo与citation ordinal/sourceTitle/sourceVersion/pageNo/quote/productId均为持久快照，不联接当前ACTIVE；新检索仍只用ACTIVE。

实际FAQ审核/索引/发布/SSE两个答案通过32新HTTP观察证实：停用、回滚、新版替换后旧答案/引用整体不变；实际事件缓存到期replay409而历史可读，Redis暂停仍可读、SQL池满503恢复；其他游客/角色无内容，认领后新owner可读、旧cookie无内容，owner现有DELETE软删后为空且另一会话不受影响。四消息/两citation物理快照不改，claim审计1与版本审计13分别计数，模型新增0。

最终仅24既有定向unit/1扩展IT通过（37.886秒，12:04:05），不是全应用或32JUnit测试；原110观察分阶段保留，新32独立记录。1421固定输入稳定，当前27声明输入/7证据与快照1404分别HASHES_MATCH，额外17资源另核；无生产/DDL/UI改变。详见knowledge-historical-citation-contract.md及当日报告。现有P0客户端sourceTitle/pageNo/sourceVersion映射/版本展示继续修正，P1历史UI与系统Gate不由本项关闭。

### 7.41 现有P0引用的客户端字段投影

Java citation wire协议保持sourceTitle/sourceVersion/pageNo/quote与字符串sourceId/versionId/productId，实际SSE data为业务字段。商城单条/旧批量适配统一投影为sourceFile/version/page/snippet；canonical字段优先，旧mock别名兼容，不把大ID转Number。缺失/非法版本不猜v0或当前版本；助手全页/抽屉/已有引用列表显示“来源版本 vN”，表示引用快照而非当前ACTIVE，无新增私有文件URL/P1历史页面。

新增12前端unit/3DOM测试，最终商城类型检查/129测试（34文件）及改动7文件lint通过；现有真实发布旅程另补两个实际SSE引用与历史HTTP逐字段比较，1IT通过39.037秒，历史32观察为重跑不新增HTTP。Java生产不改，V1–V22保持，276商城输入/7自有文件另核；当前29声明Java/迁移/POM与4证据、快照1404分别HASHES_MATCH，额外17资源另核。没有已部署浏览器端到端或完整UI验收结论；旧消息DTO与历史UI仍待审。见citation-wire-projection-contract.md和2026-10-30接线报告，Gate仍NOT_EVALUATED。

### 7.42 既有会话/消息的商城DTO声明对齐

Java路由与JSON保持。商城消息类型改为senderType/sequenceNo/citations，去除role/seq；四种Java发送方、五种消息状态和三种会话状态准确声明。引用sourceVersion/pageNo/quote/productId及会话title/productId/expiresAt允许当前NON_NULL策略下省略/null，quote不凭示例猜必填，字符串大ID不转Number。

AVAILABLE带公开只读未知值对象guidePlan及historical=true；NONE/UNAVAILABLE的plan/标记省略或null，调用者先收窄再解释。仅声明传输边界，不新增运行时校验、UI或plan执行语义。因应用tsconfig不含测试，新窄配置将探针/现有传输夹具加入type-check脚本；三项负向类型守卫真实编译验证（独立去注释副本预期2xTS2339/1xTS2322/退出2）。

应用与契约类型检查、129既有商城测试/34文件、3文件lint全过，278固定输入/5自有匹配，7未变Java/SQL锚点与4声明证据HASHES_MATCH；无新增unit/HTTP或后端重跑，旧HTTP证据仅引用。详见rag-history-dto-contract.md及当日报告，Gate保持NOT_EVALUATED，完整UI/P1及质量容量仍待。

### 7.43 已接通B21参数的管理事务最终授权

原model-call-budget-settings、chat-timeout-settings、assistant-entry-settings路径/字段/角色保持。管理GET短READ_COMMITTED/5秒读ACTIVE与历史后，再读完整ACTIVE并复核同actor当前DB管理员/config:manage；当前撤权403优先，ACTIVE改变409且不返回混合快照，客户端刷新GET，不据此重发POST。依赖503不变，成功no-store。

POST原版本CAS/退役/插入与审计同事务，新增审计写完后的当前授权/身份复核；已提交撤权403或末次DB故障503全回滚旧退役/新版本/审计。原运行时current/check/capabilities/load、预算计数、Chat请求超时与AI入口消费者不改，不增加嵌套授权连接或新参数/路由；待批Embedding接线不在本项。

新24unit/1HTTP IT（34观察含2登录），最终1483应用unit/203类、4IT/4类全过，01:51/13:14:27；旧预算64/Chat34/入口61与新34分列，共193应用HTTP，非193JUnit。新场景模型0，旧回归另4+3本机合成Chat，不声称整个命令模型0。1422输入稳定，当前32/6证据与快照1405分别HASHES_MATCH，额外17资源单核，V1–V22不变。最后授权到commit/响应、REQUIRED外层隔离、任意外部历史修改和多实例等限制见platform-settings-authority-contract.md；B21其余参数/UI/正式质量容量与系统Gate仍待。


### 7.44 助手每小时请求额度与版本发布

新增 GET/POST `/admin/platform/assistant-request-rate-settings`，固定非敏感 `assistant.hourly-request-limits`，POST 严格四字段 confirmed=true/expectedVersion/guestRequestsPerHour/userRequestsPerHour，无查询/重复/未知/尾随 JSON。默认 20/100，游客 1..10000、账号大于游客且不超过 100000；数据库有效版本优先部署默认。当前 ACTIVE 管理员/config:manage、读后复核与 ACTIVE 双读、写后复核/版本与审计同提交、历史 20、200/no-store/400/403/409/503 语义沿既有 B21 规则，无新 DDL/任意键读取。

普通与导购 POST chat/stream、模型预览 POST guide-proposals 共用 Redis UTC 整点小时准入。游客以连接 peer 的 HMAC、账号以当前 userId 的 HMAC 分开计数；不以 X-Forwarded-For/Forwarded 或 cookie 建游客桶。入口与基础绑定检查后、下游服务前消耗一次，预览+流两次、POST 重发和后续业务失败不退款。确认/历史/GET 回放不消耗；它不代表模型次数/成功问题/费用。部署可信代理仍须单独验证。

Redis TIME 单键 Lua 原子计数/小时末过期，额度发布不清计数/窗口/TTL，降低即时影响后续请求，提高允许剩余。超额 429/ERR-008、Retry-After 1..3600、no-store，不进入业务；坏配置/SQL/Redis 损坏或故障 503/ERR-009，不回退。Redis 超时后已入队命令可能恢复时提交次数（实际 4→5），HTTP 503 仍不进入业务，不承诺 503 从未扣次数。SQL 快照与 Redis 非分布式事务，不取消既有准入。

最终 1547 unit/210 类、11 IT/6 类全过（02:41，18:37:29）；新 48 unit/7 IT、74 新 HTTP，旧扩展授权 44/入口 61/购物 155/知识 142 分列，共 476 观察，非 JUnit/全新增。新场景下游显式 mock、模型 0；旧真实 RAG/导购与本机合成 provider 回归另列，非正式质量。1444 输入稳定，当前 52/7 证据与快照 1427/7 均 HASHES_MATCH，17 资源另核，V1–V22/Embedding 客户端保持；安全规则新增此精确路径。见 day65/assistant-request-rate-contract.md 及证据/当日报告。UI 接线/其他参数/容量多实例与系统 Gate 仍待。

### 7.45 每次回答的引用上限与一致快照

GET/POST `/admin/platform/answer-citation-settings`，固定非敏感键 `rag.answer-citation-limit`。POST 精确三字段 confirmed=true/expectedVersion/maxCitations，引用上限为 JSON 整数 1..10，部署默认 5（smart-mall.rag.answer-citations.max-citations）。当前管理员/config:manage、ACTIVE 双读与读后授权、CAS/写后授权/版本审计同事务、历史 20 与 no-store 沿既有 B21 规则。拒绝查询参数、未知/重复字段、尾随 JSON、非整数和越界；损坏配置/依赖故障 503，不回退默认。无新 DDL。

普通 RAG 在检索前读取一次引用额度，真实证据窗口、Prompt、trace/hits、数据库 citation 和 SSE 使用本次 selected 结果。默认 5，支持上限扩大到 10；仍是每路 top10、分数门槛 0.72、片段 500 字和 Prompt 总长 20000 等独立边界。额度是上限，资料不足不凑数；生成中发布新值不改写在途快照，下一次检索采用新值。

导购在商品摘录阶段读取一次额度，至多三张卡片共享；成功专属摘录才占一个名额。到达上限后保留其余卡片、跳过其检索，recommendation 为 UNAVAILABLE/CITATION_LIMIT_REACHED，quote/ordinal 为空，文本明确说明本次引用已达上限，不能伪称商品没有资料。每商品最多一条、整答至多三张卡片保持；本快照不覆盖之前的商品规划检索。新 reason 可随原 guidePlan 历史返回，配置发布/来源停用不重算历史或 GET 回放。

固定快照最终1585unit/215类、17IT/6类全过（03:58/19:01:40），新38unit/1IT70HTTP；实际Prompt证据[5,1,10,1,10]、导购[1,3]、SQL引用31/v24审计24，历史与回放保持。五参数授权54/旧限流74购物155知识142共495观察，另12传输IT分列，非JUnit/全新增。1458输入稳定，当前53/7证据与快照1441/7 HASHES_MATCH，17资源另核；28自有Java14新14改，V1–V22/三POM/原Embedding客户端不变。失败尝试/模型范围与证据见 day65/answer-citation-settings-contract.md；管理 UI、真实 provider/语义质量、容量多实例与系统 Gate 单独验收。

### 7.46 订单支付保留时长与下一扫描批次

GET/POST `/admin/platform/order-payment-retention-settings`，固定非敏感 `trade.pending-payment-retention`。POST 精确三个字段 confirmed=true、expectedVersion、orderRetentionMinutes，时长为 JSON 整数 5..120；查询参数/未知或重复字段/尾随 JSON/非整数与越界拒绝。复用部署属性 smart-mall.trade.order-timeout.pending-payment-timeout，默认30m，部署也须5..120整分钟，原任意正时长范围收紧。当前管理员/config:manage、ACTIVE双读/读后授权、CAS/写后授权/版本审计原子、历史20、200/no-store和400/401/403/409/503沿既有B21规则；配置损坏/故障不回退默认。

沿用 §5.37 的创建时间扫描模型，没有逐单冻结期限。每批选单前捕获一次策略与时刻，查询及订单行锁复核使用同一 cutoff；下一批采用新值，影响全部仍待支付订单，包含发布前创建的订单。缩短可能使旧订单在下一批符合取消条件，延长不复活已取消订单。在途已选批次按原策略完成；发布只提交参数，不立即取消，不启停调度，不改变频率/批大小。读取配置失败先于选单结束该批；逐单释放仍走原行锁/事务/系统状态流水及幂等规则。

最终独立快照1615unit/219类、11相关IT/5类首轮全过（02:25/19:11:11），新30unit/1IT51治理HTTP；真实方法/SQL11订单=9取消+1已付+1待付，9释放/9SYSTEM变更、预占剩4，精确边界、批次中发布、坏配置/池耗尽不选单及重复扫描均验。六参数授权64/旧引用70/购物155另列共340TCP观察，7既有MockMvc/SQL生命周期含支付竞争不加观察数。16自有Java12新4改、1470输入稳定，当前41/6证据与快照1453/6 HASHES_MATCH，17资源另核，V1–V22/三POM/原Embedding客户端不变。见day65/order-payment-retention-settings-contract.md与同前缀证据；固定时钟下直接调用调度方法不证明墙钟触发频率，管理UI/容量多实例/系统Gate仍待，无新DDL或既有库操作。


### 7.47 知识检索阈值/两路topK与整答组合快照

GET/POST `/admin/platform/knowledge-retrieval-settings`，固定非敏感组键 `rag.knowledge-retrieval-policy`、审计 KNOWLEDGE_RETRIEVAL_SETTINGS。严格五字段 confirmed=true、expectedVersion、similarityThreshold、bm25TopK、knnTopK；阈值JSON数字0..1、去尾零最多六位小数且BigDecimal直接解析，两路JSON整数1..10，默认0.72/10/10。当前管理员/config:manage、ACTIVE双读/读后写后授权、CAS/退役插入审计同事务、历史20和200/no-store/400/401/403/409/503沿B21规则。

ACTIVE组优先，否则须完整三个旧ACTIVE键rag.similarity_threshold/bm25_top_k/knn_top_k，全部不存在才部署默认；部分/重复/敏感/损坏503。旧键集合source=LEGACY_ACTIVE_KEY_SET、组version=0，首次组v1；组发布后忽略旧键，不把旧键各版本当组CAS。无DDL/种子改写。部署smart-mall.rag.knowledge-retrieval三属性同范围。

普通问答检索前、导购摘录阶段分别捕获一次检索+引用组合；独立RC5秒事务双读两观察，变化拒绝快照。两路真实查询限额和证据阈值使用捕获值；导购三商品共享、生成中发布不改在途、下一答新值、历史回放不重算。导购先前商品规划不含于此快照，旧显式citation-only/直接search重载保持默认检索参数。ES原始_score转max(0,2*_score-1)再比较；raw0.8/cos0.6通过0.5而拒绝0.7/0.72。零阈值也可接受登记有效的关键词/零分候选，非质量保证。

最终1662unit/224类、21相关IT/8类首轮全过03:34/11:59:25，新47unit/1IT81HTTP；真实两路限额/阈值拒绝无Chat、组合两处竞争在检索前拒绝、在途普通与三商品共享快照/下一答新值通过。Prompt[5,10,7,1,10,1]、导购[3,0]、37引用/v24/24审计/历史20，本机Chat6/Embedding17。七参数授权74/旧知识142购物155引用70保留51另列，共573TCP观察；12传输+3检索存储IT单列，不混算JUnit。29自有Java16新13改、1486输入稳定，当前54/8证据与快照1469/8 HASHES_MATCH，17资源另核；另聊天Dashboard两源变化只记录。V1–V22/三POM/原Embedding客户端保持，精确增加新安全路径。见day65/knowledge-retrieval-settings-contract.md和同前缀证据/当日报告；管理UI/原待批Embedding/正式质量容量/多实例及系统Gate仍待，最终授权窗口/外层事务限制保持。


### 7.48 知识管理五类读取的返回前当前授权

既有GET `/admin/knowledge/sources`、`sources/{id}`、`versions?sourceId`、`jobs`、`jobs/{id}`保持响应/有界查询/no-store。捕获当前授权身份，完成真实读取后再核同一身份当前ACTIVE账户、客服/运营/管理员角色及knowledge:manage；查空详情也先复核再404。撤权/身份变化403，缺认证401，依赖503脱敏，不返回已读取内容/空列表/存在性提示。

五入口采用独立只读REQUIRES_NEW/READ_COMMITTED/5秒，外层RR挂起；内部只看已提交事实，嵌套时需要额外连接，池不足503，不退回外层快照。最终复核到响应仍有窗口，count/items非原子；原写入/重试/预览不在本次改动中，无新路由/DDL。

新17unit，全1679unit/225类首快照通过，旧重试/失败摘要2IT通过；扩展IT外层身份夹具首次401失败，修正后单IT重跑通过27.713秒/12:34:49。三个不同IT分两命令，不称一次整体全绿。扩展92HTTP=69旧+23新增，五读后撤权/两查空撤权/池满及恢复通过，另五外层RR服务检查不计TCP/JUnit；旧50/66另列共208观察，模型0。5自有Java1新4改/1487输入稳定，当前30/6证据与最终快照1470/6 HASHES_MATCH，17资源另核；V1–V22/三POM/安全/Embedding保持。见day65/knowledge-read-final-authority契约/证据和当日报告，质量容量/多实例/UI/系统Gate仍待。


### 7.49 知识来源/任务重试审计后的最终当前授权

来源创建/元数据/商品绑定/启停及POST `/admin/knowledge/jobs/{id}/retry` 保留既有请求/角色/CAS/预算/退避/成功语义。原审计前复核保持，审计SQL完成后增加同actor当前资格复核；撤权或身份改变403、最终权限依赖错误503，来源/版本/任务/租约/重试次数时间与新审计同事务回滚。无自动重发或新审计，恢复后按原版本明确请求。REQUIRED/RC5秒及外层事务限制不改，最终复核到提交/响应仍有窗口。

新15unit/1类、最终1694unit/226类与2相关IT/2类首轮全过01:09/12:39:30。管理97HTTP=前92+新五审计后撤权，旧retry50共147TCP观察；五外层RR读取服务检查单列。五分支真实审计已写入后独立提交撤权，403且业务/审计快照全回滚，创建不留行、停用联动版本任务及retry次数/时间保持；恢复后原成功旅程/CAS通过，模型0。4自有Java1新3改/1488输入稳定，当前29/4证据与快照1471/4 HASHES_MATCH，17资源另核；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-write-audit-final-authority契约/证据/当日报告；上传最终登记另核，UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.50 知识上传最终登记审计后的当前授权

既有 POST `/admin/knowledge/sources/{sourceId}/versions` 保留 multipart/202 PENDING。登记短事务在文件激活、版本/任务写入及 `KNOWLEDGE_VERSION_RECEIVED` 审计完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，激活/版本/任务与新审计同事务回滚。`committed()` 完整回执仍禁止删除；未提交则既有 abandon 补偿保留。无新路由/DDL/字段。

新5unit/1类、工作区全量1699unit/227类与1相关IT首轮全过00:25/15:27:28与00:24/15:26:07。登记41HTTP=前40+本项1，五登录；审计已写入后独立撤权403且基线1版本/1审计保持，终态4登记/4审计/4ACTIVE+9FAILED/5对象，模型0。4自有Java1新3改/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-audit-final-authority契约/证据/当日报告；清理完成审计后授权已另核，领取/删除许可审计后窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.51 知识清理完成审计后的当前授权

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。完成短事务在文件 DELETED、意图 COMPLETED 及 `KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED` 审计完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，删除标记/完成意图与新审计同事务回滚。物理 DELETE 仍在 SQL 事务外，已删对象不能回滚，保留 FAILED/PENDING 供后续确认缺失。无新路由/DDL/字段。

新5unit/1类、工作区全量1704unit/228类与1相关IT首轮全过00:25/15:39:17与00:21/15:39:51。清理67HTTP=前64+本项3，登记41不变；审计已写入后独立撤权403且 FAILED/PENDING/回执0，恢复后确认缺失200无第二次DELETE。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD34/DELETE11/委托8，模型0。5自有Java1新4改/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-audit-final-authority契约/证据/当日报告；领取审计后授权已另核，删除许可审计后窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.52 知识清理领取审计后的当前授权

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。领取短事务在意图插入、RUNNING 租约及 `KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED`/`CLAIMED` 审计完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，意图/租约与新审计同事务回滚。未形成可 defer 租约，不开始 HEAD/DELETE。无新路由/DDL/字段。

新8unit、工作区全量1712unit/228类与1相关IT首轮全过00:25/15:45:05与00:21/15:45:30。清理68HTTP=前67+本项1，登记41不变；CLAIMED 已写入后独立撤权403且无意图残留、无存储调用，恢复后原缺失确认200。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD34/DELETE11/委托8，模型0。4自有Java3改/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-claim-audit-final-authority契约/证据/当日报告；删除许可审计后授权已另核，列表/详情读后窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.53 知识清理删除许可审计后的当前授权

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。删除许可短事务在次数增加或 REVIEW_REQUIRED 及对应审计完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，次数/REVIEW 与新审计同事务回滚。已领取租约 defer 为 PENDING，不开始 DELETE。无新路由/DDL/字段。

新8unit、工作区全量1720unit/228类与1相关IT首轮全过00:25/15:48:10与00:21/15:48:35。清理69HTTP=前68+本项1，登记41不变；ATTEMPT 已写入后独立撤权403且次数回滚为0、对象仍在、无DELETE，恢复后原删除确认200。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。4自有Java3改/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-permit-audit-final-authority契约/证据/当日报告；列表/详情读后授权已另核，UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.54 知识清理列表/详情读后的当前授权

既有 GET `/admin/knowledge/uploads` 与 `/admin/knowledge/uploads/{fileId}` 保留分页、归属过滤与 fingerprint。列表/详情独立只读短事务在真实读取与任务装配完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，不返回已读内容。查无详情也先复核再 404。无新路由/DDL/字段。

新9unit、工作区全量1729unit/228类与1相关IT首轮全过00:24/15:51:38与00:21/15:52:08。清理72HTTP=前69+本项3，登记41不变；读后独立撤权三次403，缺失详情不回404。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-read-final-authority契约/证据/当日报告；HEAD校验读后授权已另核，UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.55 知识清理 HEAD 校验读后的当前授权

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。校验短事务在 RUNNING 租约读取与围栏完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，不返回对象地址。已领取租约 defer 为 PENDING，不开始 HEAD/DELETE。无新路由/DDL/字段。

新3unit、工作区全量1732unit/228类与1相关IT首轮全过00:24/15:57:46与00:21/15:59:37。清理73HTTP=前72+本项1，登记41不变；校验读后独立撤权403且无HEAD/DELETE，恢复后原删除确认200。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-validate-final-authority契约/证据/当日报告；完成回执读取已另核，UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.56 知识清理完成回执读取读后的当前授权

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。回执只读短事务在 COMPLETED 读取与完成校验装配完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，不返回完成视图。回执路径 403 升为最终失败，不被提交回执丢失的 503 盖住。无新路由/DDL/字段。

新4unit、工作区全量1736unit/228类与1相关IT首轮全过00:25/16:04:08与00:21/16:04:40。清理75HTTP=前73+本项2，登记41不变；回执读后独立撤权403且完成意图已提交，恢复后自然重放200。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-receipt-final-authority契约/证据/当日报告；领取已完成捷径已另核，UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.57 知识清理领取已完成捷径读后的当前授权

既有 POST `/admin/knowledge/uploads/{fileId}/cleanup` 保留 fingerprint/confirmation。领取短事务在 COMPLETED 锁定读取与完成校验装配完成后，再核同一 actor 当前资格；撤权或身份改变 403、最终权限依赖错误 503，不返回完成视图，不开始 HEAD/DELETE。无新路由/DDL/字段。

新3unit、工作区全量1739unit/228类与1相关IT首轮全过00:26/16:07:34与00:24/16:08:04。清理76HTTP=前75+本项1，登记41不变；捷径读后独立撤权403且无额外存储调用，恢复后自然重放200。终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-cleanup-claim-completed-final-authority契约/证据/当日报告；其它独立授权窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.58 本人失败媒体列表读后的当前授权

既有 GET `/admin/files/product-media/failed` 保留 page/size、字段白名单与创建人/桶/业务范围。列表独立只读短事务在真实 `countOwnedFailed`/`findOwnedFailed` 装配完成后，再核同一 actor 当前 `catalog:manage`；撤权或身份改变 403，最终授权依赖失败保持 DataAccess，不返回已读页。无新路由/DDL/字段。

新3unit、工作区全量1742unit/228类与1相关IT首轮全过00:25/16:11:48与00:24/16:12:18。发现28HTTP=前27+本项1；列表读后独立撤权403，恢复后 GET 发现 ID 与确认恢复200。终态本人可见 FAILED 2、外人 FAILED 保留、1 ACTIVE 对象，模型0。3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/owned-failed-media-list-final-authority契约/证据/当日报告；恢复写后授权、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.59 本人失败媒体恢复写后的当前授权

既有 POST `/admin/files/{fileId}/recovery` 保留 confirmed 与服务端取键。恢复独立短事务在真实 `markDeleted` 完成后，再核同一 actor 当前 `catalog:manage`；撤权或身份改变 403，最终授权依赖失败保持 DataAccess，不返回 DELETED。元数据同事务回滚，存储 DELETE 事务外。无新路由/DDL/字段。

新3unit、工作区全量1745unit/228类与1相关IT首轮全过00:24/16:18:08与00:24/16:18:47。恢复24HTTP=前23+本项1；写后独立撤权403且元数据回滚 FAILED，恢复后 SQL 拒绝500、重试200 DELETED、再次 ALREADY。终态 1 ACTIVE/0 FAILED/1 DELETED/1 对象，模型0。3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/owned-failed-media-recovery-final-authority契约/证据/当日报告；商品索引任务读后授权、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.60 商品索引任务列表/详情读后的当前授权

既有 GET `/admin/catalog/index-jobs` 与 `/{jobId}` 保留筛选/分页与字段。列表/详情独立只读短事务在真实 `findPage`/`findDetail` 装配完成后，再核同一 actor 当前资格；撤权或身份改变 403，最终权限依赖错误 503，不返回已读内容。查无详情也先复核再 404。无新路由/DDL/字段。

新6unit、工作区全量1751unit/228类与1相关IT首轮全过00:24/16:21:56与00:16/16:22:19。重试33HTTP=前30+本项3；列表/详情/缺失详情读后独立撤权三次403，恢复后原404与重试/审计链保持。终态4队列对/4审计，模型0。3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-index-job-read-final-authority契约/证据/当日报告；其它独立授权窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.61 搜索分析列表读后的当前授权

既有 GET `/admin/catalog/search-analytics` 保留筛选/分页与 HMAC 指纹字段。列表独立只读短事务在真实 `findPage` 装配完成后，再核同一 actor 当前 `catalog:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回已读页。筛选先解析，非法参数 400 不访问仓储。无新路由/DDL/字段。趋势 GET 仍仅 JWT 入口。

新5unit、工作区全量1756unit/228类与1相关IT首轮全过00:24/16:27:56与00:16/16:28:27。新行程11HTTP=2登录+9应用；列表读后独立撤权403，恢复后列表200。终态合成检索日志2行，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/search-analytics-list-final-authority契约/证据/当日报告；趋势读后授权、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.62 搜索分析趋势读后的当前授权

既有 GET `/admin/catalog/search-analytics/trends` 保留 from/to 与缺日填零。趋势独立只读短事务在真实 `findDailyTrends` 装配完成后，再核同一 actor 当前 `catalog:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回已读点。日期先解析，非法或超范围 400 不访问仓储。无新路由/DDL/字段。列表 GET 读后授权保持。

新5unit、工作区全量1761unit/228类与1相关IT首轮全过00:24/16:33:26与00:16/16:33:56。分析18HTTP=前11+本项7；趋势读后独立撤权403，恢复后趋势200。终态合成检索日志2行，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/search-analytics-trends-final-authority契约/证据/当日报告；其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.63 审计日志列表读后的当前授权

既有 GET `/admin/platform/audit-logs` 保留筛选/游标与脱敏字段。列表独立只读短事务在真实 `find` 装配完成后，再核同一 actor 当前 `audit:read`；撤权或身份改变 403，最终权限依赖错误 503，不返回已读页。筛选先解析，非法参数 400 不访问仓储。无新路由/DDL/字段。导出申请/审批/下载仍仅 JWT 入口。

新5unit、工作区全量1766unit/228类与1相关IT首轮全过00:30/16:38:48与00:16/16:39:14。新行程11HTTP=2登录+9应用；列表读后独立撤权403，恢复后列表200。终态合成审计行2，模型0。7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/audit-log-list-final-authority契约/证据/当日报告；导出读后授权、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.64 审计导出申请详情读后的当前授权

既有 GET `/admin/platform/audit-logs/export-requests/{requestId}` 保留作业号/状态/进度与关联编号。详情独立只读短事务在真实 `findExportRequest` 装配完成后，再核同一 actor 当前 `audit:read`；撤权或身份改变 403，最终权限依赖错误 503，不返回已读详情。查无详情也先复核再 404。编号先解析，非法参数 400 不访问仓储。无新路由/DDL/字段。POST 申请/PATCH 审批/GET 下载仍仅 JWT 入口。

新6unit、工作区全量1772unit/228类与1相关IT首轮全过00:32/16:44:10与00:16/16:44:45。新行程18HTTP=2登录+16应用；详情/缺失详情读后独立撤权两次403，恢复后详情200。终态合成审计行2、导出作业1，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/audit-export-request-read-final-authority契约/证据/当日报告；导出申请写后授权/审批下载、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.65 审计导出申请写后的当前授权

既有 POST `/admin/platform/audit-logs/export-requests` 保留理由/确认词与筛选。申请独立短事务在真实 `appendExportRequest` 完成后，再核同一 actor 当前 `audit:read`；撤权或身份改变 403，作业与申请审计回滚，最终权限依赖错误 503，不返回 PENDING。校验先完成，非法参数 400 不访问仓储。无新路由/DDL/字段。PATCH 审批/GET 下载仍仅 JWT 入口。

新5unit、工作区全量1777unit/228类与1相关IT首轮全过00:31/16:50:45与00:17/16:51:17。新行程24HTTP=2登录+22应用；申请写后独立撤权403，恢复后申请202。终态合成审计行2、导出作业1，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/audit-export-request-write-final-authority契约/证据/当日报告；导出审批/下载、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.66 审计导出审批写后的当前授权

既有 PATCH `/admin/platform/audit-logs/export-requests/{requestId}/decision` 保留批准/驳回与自审禁止。审批独立短事务在真实 `decideExport` 完成后，再核同一 actor 当前 `audit:export`；撤权或身份改变 403，作业与审批审计回滚，最终权限依赖错误 503，不返回 APPROVED/REJECTED。查无申请也先复核再 404。校验先完成，非法参数 400 不访问仓储。无新路由/DDL/字段。GET 下载仍仅 JWT 入口。

新6unit、工作区全量1783unit/228类与1相关IT首轮全过00:31/16:56:30与00:17/16:56:57。新行程32HTTP=3登录+29应用；审批写后独立撤权403，恢复后审批200。终态合成审计行2、导出作业2、审批人1，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/audit-export-decision-final-authority契约/证据/当日报告；导出下载、其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。


### 7.67 审计导出下载写后的当前授权

既有 GET `/admin/platform/audit-logs/export-requests/{requestId}/download` 保留一次性下载与过期 409。下载独立短事务在真实 `markDownloaded` 完成后，再核同一 actor 当前 `audit:export`；撤权或身份改变 403，下载标记与下载审计回滚，最终权限依赖错误 503，不返回文件。查无可下载对象也先复核再 409。编号先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。

新6unit、工作区全量1789unit/228类与1相关IT首轮全过00:31/17:01:28与00:16/17:01:54。新行程38HTTP=3登录+35应用；下载写后独立撤权403，恢复后下载200。终态合成审计行2、导出作业2、可下载作业2、审批人1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/audit-export-download-final-authority契约/证据/当日报告；其它独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.68 Embedding超时配置读写后的当前授权

既有管理 Embedding 超时 read/publish 保留严格 JSON、版本 CAS 与有限历史。read 短事务在 ACTIVE/历史后再核同一 actor 当前 `config:manage`；publish 在真实审计后再核。撤权或身份改变 403，写后整单回滚；ACTIVE 中途变化 409。不新增路由/DDL/安全匹配，待批客户端超时补丁不应用，管理 HTTP 仍 denyAll。

新8unit、工作区全量1797unit/228类与1相关IT首轮全过00:31/17:06:01与00:15/17:15:15。新行程8服务观察；读后独立撤权403，写后独立撤权回滚1版本/1审计，恢复后发布2/2。模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding客户端不变。见day65/embedding-timeout-settings-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.69 FAQ 列表读后的当前授权

既有 GET `/admin/cs/faqs` 保留筛选与分页。列表独立短事务在真实 `findPage` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回页。筛选先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。详情与写接口本项不覆盖。

新7unit、工作区全量1804unit/229类与1相关IT首轮全过00:32/17:19:01与00:16/17:19:25。新行程11HTTP=2登录+9应用；列表读后独立撤权403，恢复后列表200。终态合成FAQ1，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.70 FAQ 详情读后的当前授权

既有 GET `/admin/cs/faqs/{faqId}` 保留身份与版本列表。详情独立短事务在真实 `findDetail` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回详情。查无也先复核再 404。编号先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。写接口本项不覆盖。

新6unit、工作区全量1810unit/229类与1相关IT首轮全过00:32/17:22:16与00:16/17:22:40。新行程19HTTP=2登录+17应用；详情读后独立撤权403，查无后撤权403而非404，恢复后详情200。终态合成FAQ1，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.71 FAQ 创建写后的当前授权

既有 POST `/admin/cs/faqs` 保留标题问答与 DRAFT 首版。创建独立短事务在真实 `create` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，FAQ、首版与创建审计回滚，最终权限依赖错误 503，不返回新建详情。商品查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。草稿/提交/审批本项不覆盖。

新7unit、工作区全量1817unit/229类与1相关IT首轮全过00:24/17:28:20与00:16/17:28:45。新行程27HTTP=2登录+25应用；创建写后独立撤权403且标题残留0，商品查无后撤权403而非404，恢复后创建201。终态合成FAQ3，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.72 FAQ 草稿版本写后的当前授权

既有 POST `/admin/cs/faqs/{faqId}/versions` 保留乐观版本与 DRAFT 新版。草稿独立短事务在真实 `createDraftVersion` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，新版、FAQ 版本号与草稿审计回滚，最终权限依赖错误 503，不返回新草稿。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。更新草稿/提交/审批本项不覆盖。

新7unit、工作区全量1824unit/229类与1相关IT首轮全过00:26/17:32:25与00:17/17:32:52。新行程35HTTP=2登录+33应用；草稿写后独立撤权403且问题残留0，FAQ查无后撤权403而非404，恢复后草稿200。终态合成FAQ3、草稿版本2，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-draft-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.73 FAQ 草稿更新写后的当前授权

既有 PUT `/admin/cs/faqs/{faqId}/versions/{versionId}` 保留乐观版本与 DRAFT 原地更新。更新独立短事务在真实 `updateDraft` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，问答改写、FAQ 版本号与更新审计回滚，最终权限依赖错误 503，不返回已改草稿。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。提交/审批本项不覆盖。

新7unit、工作区全量1831unit/229类与1相关IT首轮全过00:24/17:36:36与00:16/17:37:00。新行程43HTTP=2登录+41应用；更新写后独立撤权403且问题残留0，FAQ查无后撤权403而非404，恢复后更新200。终态合成FAQ3、草稿版本2，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-update-draft-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.74 FAQ 提交写后的当前授权

既有 POST `/admin/cs/faqs/{faqId}/versions/{versionId}/submit` 保留乐观版本与 DRAFT→PENDING_REVIEW。提交独立短事务在真实 `submit` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，状态改写、FAQ 版本号与提交审计回滚，最终权限依赖错误 503，不返回待审。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。审批本项不覆盖。

新7unit、工作区全量1838unit/229类与1相关IT首轮全过00:24/17:55:21与00:16/17:55:48。新行程51HTTP=2登录+49应用；提交写后独立撤权403且版本仍为DRAFT，FAQ查无后撤权403而非404，恢复后提交200。终态合成FAQ3、待审版本2，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-submit-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.75 FAQ 审批写后的当前授权

既有 POST `/admin/cs/faqs/{faqId}/versions/{versionId}/approve` 保留乐观版本、作者不可自审与知识入队。审批独立短事务在真实 `approveAndEnqueue` 完成后，再核同一 actor 当前 `faq:manage`；撤权或身份改变 403，审批标记、知识版本、索引作业与审批审计回滚，最终权限依赖错误 503，不返回已审详情。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1845unit/229类与1相关IT首轮全过00:24/18:01:41与00:17/18:02:10。新行程61HTTP=3登录+58应用；审批写后独立撤权403且审批人为空，FAQ查无后撤权403而非404，恢复后审批202。终态合成FAQ3、已审版本2，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/faq-approve-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.76 Prompt 模型列表读后的当前授权

既有 GET `/admin/ai/models` 保留 capability/status 筛选。列表独立只读短事务在真实 `findModelProfiles` 完成后，再核同一 actor 当前 `config:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回配置。筛选先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。模板/版本 GET 与草稿/激活写本项不覆盖。

新7unit、工作区全量1852unit/229类与1相关IT首轮全过15:46/18:49:40与00:19/18:50:40。新行程11HTTP=2登录+9应用；列表读后独立撤权403，恢复后列表200。终态参考模型配置2，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/prompt-models-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.77 Prompt 模板列表读后的当前授权

既有 GET `/admin/ai/prompt-templates` 保留 status 筛选。列表独立只读短事务在真实 `findTemplates` 完成后，再核同一 actor 当前 `config:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回模板。筛选先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。版本 GET 与草稿/激活写本项不覆盖。

新7unit、工作区全量1859unit/229类与1相关IT首轮全过00:31/18:54:19与00:19/18:53:40。新行程18HTTP=2登录+16应用；模板读后独立撤权403，恢复后列表200。终态参考模型配置2、模板1，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/prompt-templates-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.78 Prompt 版本列表读后的当前授权

既有 GET `/admin/ai/prompt-templates/{templateCode}/versions` 保留 status 筛选。列表独立只读短事务在真实 `findVersions` 完成后，再核同一 actor 当前 `config:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回版本正文。编号与筛选先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。草稿/激活写本项不覆盖。

新7unit、工作区全量1866unit/229类与1相关IT首轮全过00:42/18:57:57与00:19/18:57:07。新行程25HTTP=2登录+23应用；版本读后独立撤权403，恢复后列表200。终态参考模型配置2、模板1、版本1，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/prompt-versions-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.79 Prompt 草稿写后的当前授权

既有 POST `/admin/ai/prompt-templates/{templateCode}/versions` 保留不可变草稿与内容哈希。写入独立短事务在真实 `createDraft` 完成后，再核同一 actor 当前 `config:manage`；撤权或身份改变 403，草稿与创建审计回滚，最终权限依赖错误 503，不返回 DRAFT。模板查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。激活写本项不覆盖。

新7unit、工作区全量1873unit/229类与1相关IT首轮全过00:26/20:13:15与00:51/20:12:40。新行程33HTTP=2登录+31应用；草稿写后独立撤权403且正文残留0，模板查无后撤权403而非404，恢复后草稿200。终态参考模型配置2、模板1、已保留草稿2，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/prompt-draft-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.80 Prompt 激活写后的当前授权

既有 POST `/admin/ai/prompt-versions/{versionId}/activation` 保留仅 DRAFT/RETIRED 可激活、当前 ACTIVE 幂等、作者不得自审。写入独立短事务在真实 `activate` 完成后，再核同一 actor 当前 `config:manage`；撤权或身份改变 403，激活与审计回滚，最终权限依赖错误 503，不返回 ACTIVE。版本查无也先复核再 404。编号先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1880unit/229类与1相关IT首轮全过00:24/20:18:17与00:16/20:17:46。新行程43HTTP=3登录+40应用；激活写后独立撤权403且目标仍DRAFT，版本查无后撤权403而非404，第二管理员恢复后激活200。终态参考模型配置2、模板1、已保留草稿2、已激活2，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/prompt-activate-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.81 MCP 工具列表读后的当前授权

既有 GET `/admin/mcp/tools` 保留 roleCode 筛选与按工具聚合角色。列表独立只读短事务在真实 `findActive` 完成后，再核同一 actor 当前 `config:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回工具。筛选先校验，非法参数 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1887unit/229类与1相关IT首轮全过00:24/20:22:42与00:16/20:22:11。新行程11HTTP=2登录+9应用；列表读后独立撤权403，恢复后列表200。终态参考工具3，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/mcp-tools-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.82 平台健康读后的当前授权

既有 GET `/admin/platform/health` 保留 Actuator 组件、非敏感模型配置与队列脱敏。读取独立只读短事务在真实 `snapshot`/`taskSnapshot` 完成后，再核同一 actor 当前 `health:read`；撤权或身份改变 403，最终权限依赖错误 503，不返回健康。无新路由/DDL/字段。Dashboard 健康 JWT 窗口本项不覆盖。

新7unit、工作区全量1894unit/230类与1相关IT首轮全过00:24/20:28:37与00:16/20:28:07。新行程10HTTP=2登录+8应用；读后独立撤权403，恢复后快照200。终态参考队列3，模型0。8自有Java4生产4测/当前33/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/platform-health-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.83 工作台健康读后的当前授权

既有 GET `/admin/dashboard?view=health` 保留 B01 白名单投影与探测失败 200 UNAVAILABLE。读取独立只读短事务在真实 `snapshot` 完成后，再核同一 actor 当前 `health:read`；撤权或身份改变 403，最终权限依赖错误 503，不返回投影。筛选先校验，非法 view 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1901unit/230类与1相关IT首轮全过00:24/20:33:47与00:16/20:32:51。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态投影 status UNKNOWN，模型0。4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/dashboard-health-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.84 工作台计数读后的当前授权

既有 GET `/admin/dashboard` 保留 B01 工作区计数与计数失败 200 UNAVAILABLE。读取独立只读短事务在真实 `counts` 完成后，再核同一 actor 当前工作区资格；撤权或身份改变 403，最终权限依赖错误 503，不返回计数。筛选先校验，查询参数 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1908unit/230类与1相关IT首轮全过00:24/20:40:47与00:16/20:40:07。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态指标 PLATFORM_ALERTS，模型0。5自有Java3生产2测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/dashboard-counts-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.85 工作台任务读后的当前授权

既有 GET `/admin/dashboard?view=tasks` 保留 B01 工作区任务投影与非法投影/任务失败 503。读取独立只读短事务在真实 `findPage` 完成后，再核同一 actor 当前工作区资格；撤权或身份改变 403，最终权限依赖错误 503，不返回任务页。筛选先校验，非法查询 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1915unit/230类与1相关IT首轮全过00:24/20:45:33与00:16/20:45:03。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态指标 PLATFORM_ALERTS，模型0。8自有Java3生产5测/当前33/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/dashboard-tasks-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.86 工作台快捷入口读后的当前授权

既有 GET `/admin/dashboard?view=shortcuts` 保留 B01 工作区静态入口与 JWT 工作角色过滤。读取独立只读短事务在真实 `mayRead` 完成后，再核同一 actor 当前工作区资格；撤权或身份改变 403，最终权限依赖错误 503，不返回入口。筛选先校验，非法查询 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量1922unit/230类与1相关IT首轮全过00:23/20:51:09与00:16/20:49:28。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态入口 PLATFORM_HEALTH，模型0。5自有Java3生产2测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/dashboard-shortcuts-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.87 商品重建预览读后的当前授权

既有 GET `/admin/catalog/index-rebuilds/preview` 保留 B05 最坏预留与无 query。读取独立只读短事务在真实目录计数完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回预览。筛选先校验，额外 query 400 不访问仓储。无新路由/DDL/字段。列表/详情/受理写本项不覆盖。

新7unit、工作区全量1929unit/230类与1相关IT首轮全过00:25/20:57:50与00:16/20:57:18。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 activeGeneration 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-preview-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.88 商品重建列表读后的当前授权

既有 GET `/admin/catalog/index-rebuilds` 保留 B05 历史 keyset 与默认 20/上限 50。读取独立只读短事务在真实 `list` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回页。筛选先校验，非法 cursor/limit 400 不访问仓储。无新路由/DDL/字段。详情/受理写本项不覆盖。

新7unit、工作区全量1936unit/230类与1相关IT首轮全过00:25/21:03:20与00:16/21:02:49。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 items 0，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.89 商品重建详情读后的当前授权

既有 GET `/admin/catalog/index-rebuilds/{id}` 保留 B05 命名空间绑定详情与无 query。读取独立只读短事务在真实 `find` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回详情。路径与 query 先校验，非法 jobId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。受理写本项不覆盖。

新7unit、工作区全量1943unit/230类与1相关IT首轮全过00:25/21:08:54与00:16/21:07:45。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 jobId 997071001，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.90 商品重建受理写后的当前授权

既有 POST `/admin/catalog/index-rebuilds` 保留 B05 幂等键、确认词 `REBUILD` 与预览上限。写入独立短事务在真实 `insert`/`bind`/`audit` 或幂等 replay 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 PENDING。请求体先校验，非法 JSON 或额外查询 400 不访问仓储。无新路由/DDL/字段。取消/发布本项不覆盖。

新7unit、工作区全量1950unit/230类与1相关IT首轮全过00:24/21:14:19与00:16/21:13:50。新行程11HTTP=2登录+9应用；写后独立撤权403且任务回滚0，恢复后快照202 PENDING。终态 jobCount 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-request-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.91 商品重建取消写后的当前授权

既有 POST `/admin/catalog/index-rebuilds/{id}/cancel` 保留 B05 确认词 `confirmed:true`、PENDING/BUILDING/READY 可取消与 CANCELLED 幂等。写入独立短事务在真实 `terminate`/`audit` 或 CANCELLED replay 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 CANCELLED。路径与请求体先校验，非法 jobId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。发布本项不覆盖。

新7unit、工作区全量1957unit/230类与1相关IT首轮全过00:25/21:17:48与00:16/21:17:17。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 PENDING，恢复后快照200 CANCELLED。终态 jobId 997091001 CANCELLED，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-cancel-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.92 商品重建发布写后的当前授权

既有 POST `/admin/catalog/index-rebuilds/{id}/publish` 保留 B05 确认词 `PUBLISH`、READY 可发布与 PUBLISHED/当前发布者 PUBLISHING 幂等。写入独立短事务在真实 `beginPublication`/`audit` 或幂等 replay/重授权完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 PUBLISHING。路径与请求体先校验，非法 jobId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。清理/修复本项不覆盖。

新7unit、工作区全量1964unit/230类与1相关IT首轮全过00:24/21:22:23与00:16/21:21:55。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 READY，恢复后快照202 PUBLISHING。终态 jobId 997101001 PUBLISHING，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-publish-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.93 商品索引清理任务列表读后的当前授权

既有 GET `/admin/catalog/index-cleanups` 保留 B05 清理 keyset、默认 10/上限 20。读取独立只读短事务在真实 `list` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回页。筛选先校验，非法 cursor/limit 或额外查询 400 不访问仓储。无新路由/DDL/字段。详情/受理写本项不覆盖。

新7unit、工作区全量1971unit/230类与1相关IT首轮全过00:25/21:29:53与00:16/21:28:34。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 items 0，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.94 商品索引清理任务详情读后的当前授权

既有 GET `/admin/catalog/index-cleanups/{taskId}` 保留 B05 命名空间绑定详情与无 query。读取独立只读短事务在真实 `find` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回详情。路径与 query 先校验，非法 taskId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。受理写本项不覆盖。

新7unit、工作区全量1978unit/230类与1相关IT首轮全过00:23/21:33:14与00:16/21:32:47。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 taskId 997121001，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.95 单品修复列表读后的当前授权

既有 GET `/admin/catalog/products/{productId}/index-repairs` 保留 B05 商品绑定 keyset、默认 10/上限 20。读取独立只读短事务在真实 `listRepairs` 完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回页。路径与筛选先校验，非法 productId/cursor/limit 或额外查询 400 不访问仓储。无新路由/DDL/字段。预览/详情/受理写本项不覆盖。

新7unit、工作区全量1985unit/230类与1相关IT首轮全过00:25/21:38:18与00:17/21:37:49。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 items 0，productId 997131001，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.96 单品修复详情读后的当前授权

既有 GET `/admin/catalog/products/{productId}/index-repairs/{jobId}` 保留 B05 命名空间绑定详情与无 query。读取独立只读短事务在真实 `find` 完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回详情。路径与 query 先校验，非法 productId/jobId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。预览/受理写本项不覆盖。

新7unit、工作区全量1992unit/230类与1相关IT首轮全过00:25/21:42:10与00:16/21:41:40。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 jobId 997141001，productId 997141002，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.97 商品索引清理任务取消写后的当前授权

既有 POST `/admin/catalog/index-cleanups/{taskId}/cancel` 保留 B05 确认词与 PENDING/DELETING/REVIEW_REQUIRED 零删除尝试可取消。写入独立短事务在真实 `cancel`/`audit` 或 CANCELLED 幂等 replay 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 CANCELLED。路径与请求体先校验，非法 taskId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。受理写/恢复本项不覆盖。

新7unit、工作区全量1999unit/230类与1相关IT首轮全过00:28/21:47:57与00:19/21:47:25。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 PENDING，恢复后快照200 CANCELLED。终态 taskId 997151001 CANCELLED，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-cancel-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.98 单品修复取消写后的当前授权

既有 POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/cancel` 保留 B05 确认词与商品绑定 PENDING/BUILDING/READY 可取消。写入独立短事务在真实 `terminate`/`audit` 或 CANCELLED 幂等 replay 完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 CANCELLED。路径与请求体先校验，非法 productId/jobId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。预览/受理写/发布本项不覆盖。

新7unit、工作区全量2006unit/230类与1相关IT首轮全过00:27/21:52:44与00:16/21:52:12。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 PENDING，恢复后快照200 CANCELLED。终态 jobId 997161001，productId 997161002 CANCELLED，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-cancel-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.99 单品修复发布写后的当前授权

既有 POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/publish` 保留 B05 确认词 `PUBLISH_REPAIR` 与商品绑定 READY 可发布。写入独立短事务在真实 `beginPublication`/`audit` 或幂等 replay/重授权完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 PUBLISHING。路径与请求体先校验，非法 productId/jobId 或额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。预览/受理写本项不覆盖。

新7unit、工作区全量2013unit/230类与1相关IT次轮全过00:26/21:58:24与00:17/21:57:51。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 READY，恢复后快照202 PUBLISHING。终态 jobId 997171001，productId 997171002 PUBLISHING，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-publish-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.100 单品修复预览读后的当前授权

既有 GET `/admin/catalog/products/{productId}/index-repairs/preview` 保留 B05 商品绑定修复预览。读取独立短事务在真实已发布代数、目录快照与投影计数完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回预览。路径先校验，非法 productId 或额外查询 400 不访问仓储。缺失商品撤权时 403 非 404。无新路由/DDL/字段。清理受理写/修复受理写本项不覆盖。

新7unit、工作区全量2020unit/230类与1相关IT首轮全过00:27/22:03:26与00:17/22:02:52。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 productId 997181001，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-preview-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.101 单品修复受理写后的当前授权

既有 POST `/admin/catalog/products/{productId}/index-repairs` 保留 B05 确认词 `REPAIR` 与商品绑定受理。写入独立短事务在真实 `insert`/`configureRepair`/`bind`/`audit` 或幂等 replay 完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 PENDING。路径与请求体先校验，非法 productId 或额外查询 400 不访问仓储。缺失商品撤权时 403 非 404。无新路由/DDL/字段。清理受理写本项不覆盖。

新7unit、工作区全量2027unit/230类与1相关IT首轮全过00:26/22:07:07与00:17/22:06:34。新行程11HTTP=2登录+9应用；写后独立撤权403且修复任务计数仍 0，恢复后快照202 PENDING。终态 productId 997191001 PENDING，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-request-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.102 索引清理受理写后的当前授权

既有 POST `/admin/catalog/index-cleanups` 保留 B05 确认词 `DELETE_INDEX` 与候选指纹对齐。写入独立短事务在真实 `insert`/`audit` 或幂等 replay 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 PENDING。路径与请求体先校验，非法额外查询 400 不访问仓储。无新路由/DDL/字段。清理恢复本项不覆盖。

新7unit、工作区全量2034unit/230类与1相关IT次轮全过00:28/22:13:27与00:18/22:12:52。新行程11HTTP=2登录+9应用；写后独立撤权403且任务计数仍 0，恢复后快照202 PENDING。终态 sourceJobId 997201000 PENDING，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-request-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.103 索引清理恢复写后的当前授权

既有 POST `/admin/catalog/index-cleanups/{taskId}/resume` 保留 B05 确认词 `DELETE_INDEX` 与候选指纹/物理索引对齐。写入独立短事务在真实 `resume`/`audit` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 PENDING。路径与请求体先校验，非法额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。清理对账/快照解析本项不覆盖。

新7unit、工作区全量2041unit/230类与1相关IT首轮全过00:25/22:16:34与00:17/22:16:03。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后快照202 PENDING。终态 taskId 997211001、sourceJobId 997211000 PENDING，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-resume-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.104 索引清理对账写后的当前授权

既有 POST `/admin/catalog/index-cleanups/{taskId}/reconcile` 保留 B05 确认词 `CONFIRM_ORIGINAL_ABSENT` 与观察指纹对齐，且不发送 DELETE。写入独立短事务在真实 `complete`/`audit` 或 COMPLETED 幂等 replay 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403 且同事务回滚，最终权限依赖错误 503，不返回 COMPLETED。路径与请求体先校验，非法额外查询 400 不访问仓储。缺失任务撤权时 403 非 404。无新路由/DDL/字段。清理快照解析本项不覆盖。

新7unit、工作区全量2048unit/230类与1相关IT首轮全过00:27/22:21:20与00:17/22:20:49。新行程11HTTP=2登录+9应用；写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后快照200 COMPLETED/ABSENT_CONFIRMED。终态 taskId 997221001、sourceJobId 997221000 COMPLETED，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-reconcile-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.105 索引清理候选预览读后的当前授权

既有 GET `/admin/catalog/index-cleanup-candidates` 保留 B05 候选预览且不是删除授权。读取独立短事务在真实 `list`/`collect` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回页。筛选先校验，非法额外查询/cursor/limit 400 不访问仓储。缺失目标撤权时 403 非 404。无新路由/DDL/字段。

新7unit、工作区全量2055unit/230类与1相关IT首轮全过00:26/22:25:29与00:16/22:24:59。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 items 0，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-preview-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.106 索引清理对账预览读后的当前授权

既有 GET `/admin/catalog/index-cleanups/{taskId}/reconciliation-preview` 保留 B05 缺席/替换观察且不是删除授权。真实 `detail`/`inspect` 完成后，再核同一 actor 当前 `maintenance:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回观察。路径先校验，非法额外查询 400 不访问仓储。无新路由/DDL/字段。

新7unit、工作区全量2062unit/230类与1相关IT首轮全过00:28/22:30:57与00:17/22:30:26。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200 INDEX_ABSENT。终态 taskId 997241001，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-reconciliation-preview-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.107 商品索引诊断读后的当前授权

既有 GET `/admin/catalog/products/{productId}/index-diagnostic` 保留 B05 单商品实时对账且不是删除/重建授权。读取独立短事务在真实商品/投影/路由完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403，最终权限依赖错误 503，不返回诊断。路径先校验，非法额外查询 400 不访问仓储。缺失商品撤权时 403 非 404。无新路由/DDL/字段。

新7unit、工作区全量2069unit/230类与1相关IT首轮全过00:27/22:35:08与00:17/22:34:32。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 productId 997251001，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-index-diagnostic-read-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.108 平台告警列表过滤先解析与读后的当前授权

既有 GET `/admin/platform/alerts` 保留运营告警队列且不是删除授权。status/severity/component/limit 先规范化，非法过滤 400 不访问仓储。独立短事务在真实 `find` 完成后，再核同一 actor 当前 `alert:manage`；撤权或身份改变 403，列表依赖错误 503，不返回页。确认/关闭缺失告警撤权时 403 非 404。无新路由/DDL/字段。

新7unit、工作区全量2076unit/230类与1相关IT首轮全过00:28/22:41:51与00:17/22:41:12。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 alertId 997261001，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/alert-list-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.109 知识索引任务列表过滤先解析与读后的当前授权

既有 GET `/admin/knowledge/jobs` 保留知识索引任务队列且不是删除授权。versionId/status/stage/page/size 先规范化，非法过滤 400 不访问仓储。独立短事务在真实 `findPage` 完成后，再核同一 actor 当前 `knowledge:manage`；撤权或身份改变 403，列表依赖错误 503，不返回页。详情/重试 jobId 先解析；缺失任务撤权时 403 非 404。无新路由/DDL/字段。

新7unit、工作区全量2083unit/230类与1相关IT首轮全过00:28/22:45:18与00:18/22:44:45。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 total 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-index-job-list-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.110 商品索引任务列表过滤先解析与读后的当前授权

既有 GET `/admin/catalog/index-jobs` 保留商品索引任务队列且不是删除授权。productId/jobType/status/stage/page/size 先规范化，非法过滤 400 不访问仓储。独立短事务在真实 `findPage` 完成后，再核同一 actor 当前 `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403，列表依赖错误 503，不返回页。详情/重试 jobId 先解析；缺失任务撤权时 403 非 404。无新路由/DDL/字段。

新7unit、工作区全量2090unit/230类与1相关IT首轮全过00:31/22:48:11与00:17/22:47:35。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 total 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-index-job-list-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.111 知识版本列表过滤先解析与读后的当前授权

既有 GET `/admin/knowledge/versions` 保留知识版本队列且不是删除授权。sourceId/status/page/size 先规范化，非法过滤 400 不访问仓储。独立短事务在真实 `findPage` 完成后，再核同一 actor 当前 `knowledge:manage`；撤权或身份改变 403，列表依赖错误 503，不返回页。无新路由/DDL/字段。

新7unit、工作区全量2097unit/230类与1相关IT首轮全过00:27/22:52:20与00:16/22:51:45。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 total 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-version-list-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.112 知识来源列表过滤先解析与读后的当前授权

既有 GET `/admin/knowledge/sources` 保留知识来源队列且不是删除授权。productId/status/page/size 先规范化，非法过滤 400 不访问仓储。独立短事务在真实 `findPage` 完成后，再核同一 actor 当前 `knowledge:manage`；撤权或身份改变 403，列表依赖错误 503，不返回页。详情 sourceId 先解析；缺失来源撤权时 403 非 404。无新路由/DDL/字段。

新7unit、工作区全量2104unit/230类与1相关IT首轮全过00:26/22:57:02与00:17/22:56:30。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 total 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-list-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.113 知识块预览过滤先解析与读后的当前授权

既有 GET `/admin/knowledge/versions/{versionId}/chunks/preview` 保留知识块预览且不是删除/发布授权。versionId/page/size 先规范化，非法路径或分页 400 不访问仓储。真实 `parseVersion` 完成后，再核同一 actor 当前 `knowledge:manage`；撤权或身份改变 403，依赖错误 503，不返回预览。缺失文档撤权时 403 非解析失败。无新路由/DDL/字段。

新7unit、工作区全量2111unit/230类与1相关IT首轮全过00:25/23:00:48与00:17/23:00:16。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 total 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-chunk-preview-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.114 商品管理列表过滤先解析与读后的当前授权

既有 GET `/admin/products` 保留商品管理队列且不是删除授权。q/categoryId/status/page/size 先规范化，非法过滤 400 不访问仓储。独立短事务在真实 `findPage` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403，列表依赖错误 503，不返回页。详情缺失撤权时 403 非 404。无新路由/DDL/字段。

新8unit、工作区全量2119unit/231类与1相关IT首轮全过00:26/23:07:00与00:17/23:05:46。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 total 1，模型0。8自有Java4生产4测/当前33/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-list-filter-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.115 商品创建写后的当前授权

既有 POST `/admin/products` 保留商品创建且不是删除/上架授权。编号与文案先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回草稿。缺失类目/品牌撤权时 403 非 404。无新路由/DDL/字段。本项不改更新。

新7unit、工作区全量2126unit/231类与1相关IT首轮全过00:31/23:16:39与00:17/23:16:02。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201 DRAFT。终态 productId 2116912138857824258 DRAFT，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-create-final-authority契约/证据/当日报告；商品更新写、其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.116 商品更新写后的当前授权

既有 PATCH `/admin/products/{productId}` 保留商品更新且不是删除/上架授权。指定字段先规范化，非法字段 400 不访问仓储。独立短事务在真实 `update` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失商品/类目/品牌撤权时 403 非 404。无新路由/DDL/字段。本项不改状态流转。

新7unit、工作区全量2133unit/231类与1相关IT次轮全过00:26/23:21:06与00:17/23:20:35。新行程11HTTP=2登录+9应用；写后独立撤权403且标题仍为原值，恢复后快照200。终态 productId 997341001、title Updated product、mysqlVersion 3，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-update-final-authority契约/证据/当日报告；商品状态写、其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.117 商品状态写后的当前授权

既有 PATCH `/admin/products/{productId}/status` 保留状态流转且不是删除授权。目标状态先规范化，非法状态 400 不访问仓储。独立短事务在真实 `updateStatus`、出站与审计完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失商品/详情撤权时 403 非 404。上架未就绪撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/更新字段。

新7unit、工作区全量2140unit/232类与1相关IT首轮全过00:24/23:26:14与00:16/23:25:35。新行程11HTTP=2登录+9应用；写后独立撤权403且状态仍为DRAFT，恢复后快照200 PENDING_REVIEW。终态 productId 997351001、status PENDING_REVIEW、mysqlVersion 3，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-status-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.118 知识来源创建写后的当前授权

既有 POST `/admin/knowledge/sources` 保留知识来源创建且不是删除/发布授权。编号、类型与标题先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。缺失商品撤权时 403 非 404。无新路由/DDL/字段。本项不改更新/状态。

新7unit、工作区全量2147unit/232类与1相关IT首轮全过00:23/23:36:32与00:16/23:35:51。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201 ENABLED。终态 sourceId 2116917131056848898 ENABLED，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-create-final-authority契约/证据/当日报告；知识来源更新写、其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.119 知识来源元数据更新写后的当前授权

既有 PATCH `/admin/knowledge/sources/{sourceId}` 保留元数据更新且不是删除/发布授权。类型与标题先规范化，非法字段 400 不访问仓储。独立短事务在真实 `updateMetadata` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失来源撤权时 403 非 404。已收版本撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/商品绑定/状态。

新7unit、工作区全量2154unit/232类与1相关IT首轮全过00:23/23:40:11与00:16/23:39:28。新行程11HTTP=2登录+9应用；写后独立撤权403且标题仍为原值，恢复后快照200。终态 sourceId 997371100、title Updated knowledge source、version 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-metadata-final-authority契约/证据/当日报告；知识来源商品绑定/状态写、其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.120 知识来源商品绑定写后的当前授权

既有 PUT `/admin/knowledge/sources/{sourceId}/product` 保留商品绑定且不是删除/发布授权。productId 与 version 先规范化，非法字段 400 不访问仓储。独立短事务在真实 `updateProduct` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失来源/商品撤权时 403 非 404。已收版本撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/元数据/状态。

新7unit、工作区全量2161unit/232类与1相关IT首轮全过00:23/23:43:19与00:16/23:42:40。新行程11HTTP=2登录+9应用；写后独立撤权403且 productId 仍为空，恢复后快照200。终态 sourceId 997381100、productId 997381001、version 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-product-final-authority契约/证据/当日报告；知识来源状态写、其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.121 知识来源状态写后的当前授权

既有 PATCH `/admin/knowledge/sources/{sourceId}/status` 保留状态流转且不是删除/发布授权。status 与 version 先规范化，非法字段 400 不访问仓储。独立短事务在真实 `updateStatus` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失来源撤权时 403 非 404。同状态撤权时 403 非 409。无新路由/DDL/字段。本项不改创建/元数据/商品绑定。

新7unit、工作区全量2168unit/232类与1相关IT首轮全过00:24/23:47:07与00:16/23:46:27。新行程11HTTP=2登录+9应用；写后独立撤权403且状态仍为ENABLED，恢复后快照200 DISABLED。终态 sourceId 997391100、status DISABLED、version 1，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-status-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.122 知识发布缺失查找的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/publish` 保留发布/回滚且不是删除授权。versionId、sourceVersion 与确认先规范化，非法字段 400 不访问仓储。NEVER 事务在真实 `findPublication` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不进入 ES。缺失版本撤权时 403 非 404。找到后撤权 403 且不调 ES。仍授权的缺失版本 404。无新路由/DDL/字段。本项不改停用路径。

新7unit、工作区全量2175unit/232类与1相关IT次轮全过00:28/23:53:36与00:16/23:53:03。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 versionId 997401200、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-publication-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.123 知识停用缺失查找的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/disable` 保留停用且不是删除/发布授权。versionId、sourceVersion 与确认先规范化，非法字段 400 不访问仓储。NEVER 事务在真实 `findPublication` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不进入写入。缺失版本撤权时 403 非 404。找到后撤权 403 且不调用仓储 `disable`。仍授权的缺失版本 404。无新路由/DDL/字段。本项不改发布/回滚。

新7unit、工作区全量2182unit/232类与1相关IT首轮全过00:23/23:58:49与00:16/23:58:19。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 versionId 997411200、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-disable-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.124 索引清理工人目标加载的当前授权

既有工人 `loadTargetForActor` 保留清理候选观察且不是删除授权。目标 id 先规范化，非法 id 400 不访问仓储。独立短事务在真实 `find` 完成后，再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403，查找依赖错误 503，不返回快照。缺失任务撤权时 403 非 404。找到后撤权 403 且不返回快照。仍授权的缺失任务 404。无新路由/DDL/字段。本项不改 HTTP `load`/`loadTarget`。

新7unit、工作区全量2189unit/232类与1相关IT次轮全过00:36/00:24:33与00:16/00:06:57。新行程11次=2登录+9应用；缺失查找后独立撤权403，恢复后404。终态 sourceJobId 997421000、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-worker-target-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.125 知识动作回执缺失查找的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/{operation}/result` 保留动作回执核验且不是删除/发布授权。versionId、operation 与确认先规范化，非法字段 400 不访问仓储。NEVER 事务在真实 `observe` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不返回回执。缺失版本撤权时 403 非 404。仍授权的缺失版本 404。无新路由/DDL/字段。本项不改发布/停用执行。

新7unit、工作区全量2196unit/232类与1相关IT首轮全过00:34/00:37:14与00:20/00:28:49。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 versionId 997431200、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-action-receipt-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.126 知识上传缺失来源查找的当前授权

既有 POST `/admin/knowledge/sources/{sourceId}/versions` 保留知识文件受理且不是删除/发布授权。sourceId 先规范化，非法 id 400 不访问仓储。独立短事务在真实 `findSource` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不继续存储。缺失来源撤权时 403 非 404。仍授权的缺失来源 404。预检隔离 READ_COMMITTED/5 秒。无新路由/DDL/字段。本项不改暂存/登记写成功路径语义。

新7unit、工作区全量2203unit/232类与1相关IT次轮全过00:59/01:01:54与00:20/01:00:48。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 sourceId 997441100、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-missing-source-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.127 知识停用仓储内部缺失查找的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/disable` 保留知识停用且不是删除/发布授权。字段先规范化，非法确认 400 不访问仓储。仓储独立短事务在内部真实 `findPublication` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不写入。缺失版本撤权时 403 非 404。仍授权的缺失版本 404。无新路由/DDL/字段。本项不改服务层缺失查找、发布/回滚激活。

新7unit、工作区全量2210unit/233类与1相关IT首轮全过00:44/01:33:17与00:21/01:32:28。新行程11HTTP=2登录+9应用；内部缺失查找后独立撤权403，恢复后快照404。终态 versionId 997451200、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-disable-inner-find-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.128 知识发布激活仓储内部缺失查找的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/publish` 保留知识发布激活且不是删除授权。字段先规范化，非法确认 400 不访问仓储。仓储独立短事务在内部真实 `findPublication` 完成后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不写入。缺失版本撤权时 403 非 404。仍授权的缺失版本 404。无新路由/DDL/字段。本项不改服务层缺失查找、停用路径。

新7unit、工作区全量2217unit/233类与1相关IT首轮全过00:39/01:54:42与00:29/01:53:58。新行程11HTTP=2登录+9应用；内部缺失查找后独立撤权403，恢复后快照404。终态 versionId 997461200、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-activate-inner-find-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.129 知识动作来源锁缺失的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/disable` 保留知识停用且不是删除/发布授权。字段先规范化，非法确认 400 不访问仓储。仓储独立短事务在真实来源 `FOR UPDATE` 空结果后，再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403，查找依赖错误 503，不写入。缺失来源撤权时 403 非 404。仍授权的缺失来源 404。无新路由/DDL/字段。本项不改服务层缺失查找、版本内部查找。发布/回滚激活共用同一来源锁复核。

新7unit、工作区全量2224unit/233类与1相关IT首轮全过00:35/02:03:34与00:20/02:02:52。新行程11HTTP=2登录+9应用；缺失来源锁后独立撤权403，恢复后快照404。终态 versionId 997471200、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-lock-source-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.130 品牌更新写后的当前授权

既有 PATCH `/admin/brands/{brandId}` 保留品牌更新且不是删除/启停授权。指定字段先规范化，非法字段 400 不访问仓储。独立短事务在真实 `update` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失品牌撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/启停用/软删除。

新7unit、工作区全量2231unit/234类与1相关IT首轮全过00:36/02:10:54与00:20/02:08:57。新行程11HTTP=2登录+9应用；写后独立撤权403且名称仍为原值，恢复后快照200。终态 brandId 997481001、name Updated brand、version 2，模型0。7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-update-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.131 品牌创建写后的当前授权

既有 POST `/admin/brands` 保留品牌创建且不是删除/启停授权。编码与文案先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。编码冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改更新/启停用/软删除。

新7unit、工作区全量2238unit/234类与1相关IT首轮全过00:34/02:16:10与00:20/02:15:31。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201。终态 brandId 2116957264380506113、code BRAND_CREATE_AUTH、enabled false，模型0。6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.132 品牌启停写后的当前授权

既有 PATCH `/admin/brands/{brandId}/status` 保留品牌启停且不是删除授权。版本先规范化，非法字段 400 不访问仓储。独立短事务在真实 `updateStatus` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失品牌撤权时 403 非 404。在售占用撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/更新/软删除。

新7unit、工作区全量2245unit/234类与1相关IT首轮全过00:34/02:19:57与00:20/02:19:19。新行程11HTTP=2登录+9应用；写后独立撤权403且状态仍为ENABLED，恢复后快照200。终态 brandId 997501001、enabled false、version 2，模型0。6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-status-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.133 品牌软删除写后的当前授权

既有 DELETE `/admin/brands/{brandId}` 保留品牌软删除。版本先规范化，非法字段 400 不访问仓储。独立短事务在真实 `softDelete` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，行仍存活。缺失品牌撤权时 403 非 404。仍启用或仍有商品引用撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/更新/启停。

新7unit、工作区全量2252unit/234类与1相关IT首轮全过00:34/02:23:50与00:20/02:23:09。新行程11HTTP=2登录+9应用；写后独立撤权403且行仍存活，恢复后204。终态 brandId 997511001、deleted true、version 2，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.290 平台设置窗口 actor 角色撤销

把 Chat 超时、助手入口、模型预算、助手请求速率、回答引用、订单支付保留、知识检索七个仍以全局重命名 `config:manage` 撤权的 HTTP IT，转为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role；恢复时补回角色。原 *SettingsHttpIT 保留权限码重命名。跳过 EmbeddingTimeout 与 OwnedFailedMediaDiscovery。

7 个 HTTP IT 首轮全过（合计 435 次请求）；撤权读/写均 403、恢复后成功。全量单测 2943/296 类 00:27/15:53:06。32 输入/8 证据 HASHES_MATCH，manifest `de403e2811b309f4888b0b43f4c557f6a52f7e54bf98b6fa92aaec50ee8cd067`。

### 7.289 看板工作区待办 actor 角色撤销

把履约/客服/平台/商品四类看板工作区待办 HTTP IT 中仍以全局重命名 sys_permission 撤权的路径，转为删除对应用户自己的 sys_user_role；恢复时补回原角色。原 Dashboard*TasksHttpIT 保留权限码重命名粒度。生产侧 DashboardService 计数改为 JWT 提名候选指标后仅保留当前 DB 仍授予的指标。

4 个 HTTP IT 首轮全过（履约 64+客服 42+平台 38+商品 46）；撤权用例均 403、恢复后成功。全量单测 2943/296 类 00:27/15:21:48（新 1 unit）。31 输入/5 证据 HASHES_MATCH，manifest `dd0faf031853ef56ddae6c7827fc523059e7542b5e6b736c99e6552a6bf01268`。

### 7.288 告警生命周期与库存权限 actor 角色撤销

把告警生命周期与库存权限两个仍以全局剥离角色权限（DELETE sys_role_permission）撤权的 HTTP IT，转为删除合成自定义告警角色用户 / 库存操作员自己的 sys_user_role；恢复时补回原角色。原 AlertAuthorityHttpIT / InventoryAuthorityHttpIT 保留全局剥离。生产无改动。

2 个 HTTP IT 首轮全过（告警 47 次+库存 39 次，14:12:21）；撤权用例均 403、恢复后成功。全量单测 2942/296 类 00:28/15:06:49。27 输入/3 证据 HASHES_MATCH，manifest `e77661c7520a790174a33d05eb7b5857f1578c9c7807fc9568a0f9eb85bf10d2`。

### 7.287 知识管理大用例 actor 角色撤销

知识管理大用例 HTTP IT 转为删除 PRODUCT_OPERATOR 测试操作员自己的 sys_user_role；连接池调至 4，sql-unavailable 占满 4 连接；重试写后撤权改为 scheduleRetry 后 DriverManager revokeDirect（与 KnowledgeIndexJobRetryFinalAuthority 同窗）。原 IT 保留全局 sys_role_permission 剥离（pool=2 下 RR 探针仍失败）。

1 个 HTTP IT 首轮全过（97 次请求，11:57:00）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:28/11:58:36。26 输入/2 证据 HASHES_MATCH，manifest `f11e65d228c5b6a97a3e0c2a051d1d1bc4684828362ff97baaf01f4276652ec3`。

### 7.286 知识上传登记 actor 角色撤销

知识上传登记 HTTP IT 抽 KnowledgeUploadRegistrationHost 后转为删除 PRODUCT_OPERATOR 测试操作员自己的 sys_user_role；清理场景共用 host。原 IT 保留全局 sys_role_permission 剥离。连接池调至 4。知识管理大用例仍跳过。

1 个 HTTP IT 首轮全过（登记闸 41 次+清理伴生 76，23:21:16）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:52/23:38:23。30 输入/3 证据 HASHES_MATCH，manifest `002e7e8155118bafe36a555780dfe633e6eea1d855f441a12c5e90ac91804242`。

### 7.285 修复 workflow actor 角色撤销

修复 workflow HTTP IT 抽 ProductRepairWorkflowHost 后转为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role；清理/删除/对账/作用域场景共用 host。原 workflow IT 保留全局 sys_role_permission 剥离。连接池调至 4 且 cleanup unavailable 占满 4 连接。知识管理大用例 / 上传登记仍跳过。

1 个 HTTP IT 首轮全过（主闸 53 次请求+伴生 109，22:46:18）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:33/22:47:45。31 输入/6 证据 HASHES_MATCH，manifest `465f62620d23f9b38e87f0a5177c4c597a81b23d5a8db607516500ed90808005`。

### 7.284 全量重建 workflow actor 角色撤销

全量重建 workflow HTTP IT 的当前 maintenance:manage 撤权改为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role，恢复时补回角色；保留给 PRODUCT_OPERATOR 临时授予 maintenance:manage 的夹具。原 workflow IT 保留。修复 workflow / 知识管理大用例 / 上传登记因场景类硬耦合或原 IT 已失败而跳过。

1 个 HTTP IT 首轮全过（81 次请求，22:26:04）；撤权用例 403、恢复后成功。全量单测 2930/295 类 00:28/22:26:52。26 输入/2 证据 HASHES_MATCH，manifest `1bde04bc4b1d0e76e711fd0067a0eed5bb1e1b30bf18fb4cc7a977fce4485199`。

### 7.283 非标后台窗口 actor 角色撤销

把清理 worker 目标缺失、平台设置、看板快捷入口、知识失败脱敏四个非标 HTTP IT 转为删除测试管理员自己的 sys_user_role；看板快捷入口的部分权限撤与全撤均改为删角色。原 IT 保留。跳过知识管理大用例（原 IT 在 pool=2 下并发/进程内 RR 探针已失败）、上传登记（清理场景硬耦合原类）、重建/修复 workflow。

4 个 HTTP IT 首轮全过；全量单测 2930/295 类 00:28/21:51:29。29 输入/5 证据 HASHES_MATCH，manifest `6714d902b808877eb548c582190c3a6f2df61ac52a7db4b8b99f0a66f0c6e622`。

### 7.282 共享角色后台窗口 actor 角色撤销

审计日志、FAQ 列表、提示词模型三个 HTTP IT 各有主管理员与复核人两名同角色合成用户；转换为删除这两名用户自己的 sys_user_role（恢复时补回原角色），不再全局剥离角色权限。审计导出的单权限撤销（只拿掉 audit:export）保持原角色权限粒度。原 IT 保留，生产无改动。

3 个 HTTP IT 首轮全过（21:11:35 结束），撤权用例均 403、恢复后成功；全量单测 2930/295 类 00:31/21:12:32。28 输入/4 证据 HASHES_MATCH，manifest `81f796f759a728aec02d004aa96493e21c6dedd9516452832611e617530a66ba`。

### 7.281 后台 actor 角色撤销批量围栏

把后台 37 个仍以全局剥离角色权限（DELETE sys_role_permission）撤权的 HTTP IT，转换为后期风格的 actor 角色撤销（只删该测试管理员自己的 sys_user_role、恢复时按原种子角色补回）。涉及：AdminHealth、AlertListFilter、AttributeCreate、AttributeList、DashboardCounts、DashboardHealth、DashboardTasks、FulfillmentClaimMissing、FulfillmentShipmentMissing、InventoryAdjustmentMissing、InventoryLedgerMissing、KnowledgeActionReceiptMissing、KnowledgeActivateInnerFind、KnowledgeChunkPreviewFilter、KnowledgeDisableInnerFind、KnowledgeIndexJobListFilter、KnowledgeLockSourceMissing、KnowledgePublicationDisableMissing、KnowledgePublicationMissing、KnowledgeSourceCreate、KnowledgeSourceListFilter、KnowledgeSourceMetadata、KnowledgeSourceProduct、KnowledgeSourceStatus、KnowledgeUploadMissingSource、KnowledgeUploadParse、KnowledgeVersionListFilter、McpTools、MockShipmentEventMissing、ModelBudgetSnapshot、OwnedFailedMediaRecoveryMissing、ProductCreateDuplicate、ProductIndexJobListFilter、ProductListFilter、ProductWriteMissingDetail、SearchAnalytics、ShipmentEventMissing。原 IT 全部保留；跳过审计日志/FAQ 列表/提示词模型（两名用户共享被撤角色）、清理 worker、知识管理大用例、上传注册、失败脱敏、平台设置、看板快捷入口与两条重建/修复 workflow。

37 个 HTTP IT 同批首轮全过（18:50:56 结束），每个 11 次左右=2 登录+应用请求；撤权用例均 403，恢复后成功。全量单测 2930/295 类 00:28/18:51:57，生产无改动，新增 0 unit。62 声明输入/38 证据 HASHES_MATCH，manifest `3b6d247187a37ebcef5915156fae15810f7ea388fec565e337e9eb03be522ed8`。

### 7.280 类目启用上级缺失的当前授权（actor 角色撤销）

既有 PATCH `/admin/categories/{categoryId}/status` 已在 `上级 findForUpdate 空结果` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN+PRODUCT_OPERATOR 的 sys_user_role）围栏：上级缺失后撤权 403 非 404，成功 200，事务无法开启 503，非法 ID 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998971，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-enable-missing-ancestor-actor-final-authority 契约/证据。下一项核对其它已放行独立窗口；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.279 类目写后详情缺失的当前授权（actor 角色撤销）

既有 POST `/admin/categories` 已在 `findManagedById 空结果` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN+PRODUCT_OPERATOR 的 sys_user_role）围栏：详情缺失后撤权 403 非 404 且同事务回滚，成功 201，事务无法开启 503，非法请求体 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998961，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-write-missing-detail-actor-final-authority 契约/证据。下一项类目启用上级缺失 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.278 品牌写后详情缺失的当前授权（actor 角色撤销）

既有 POST `/admin/brands` 已在 `findManagedById 空结果` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN+PRODUCT_OPERATOR 的 sys_user_role）围栏：详情缺失后撤权 403 非 404 且同事务回滚，成功 201，事务无法开启 503，非法请求体 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998951，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-write-missing-detail-actor-final-authority 契约/证据。下一项类目写后详情缺失 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.277 类目属性创建写后的当前授权（actor 角色撤销）

既有 POST `/admin/categories/{categoryId}/attributes` 已在 `insertBinding` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：写后撤权 403 且同事务回滚，成功 201，事务无法开启 503，非法请求体 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998941，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-attribute-create-actor-final-authority 契约/证据。下一项品牌写后详情缺失 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.276 类目属性列表读后的当前授权（actor 角色撤销）

既有 GET `/admin/categories/{categoryId}/attributes` 已在 `findManagedByCategory` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，非法 ID 400，成功 200，事务无法开启 503，非法 ID 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998931，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-attribute-list-actor-final-authority 契约/证据。下一项类目属性创建写后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.275 类目列表读后的当前授权（actor 角色撤销）

既有 GET `/admin/categories` 已在 `findAllManaged` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，成功 200，事务无法开启 503，非法请求 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998921，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-list-actor-final-authority 契约/证据。下一项类目属性列表读后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.274 品牌列表读后的当前授权（actor 角色撤销）

既有 GET `/admin/brands` 已在 `findAllManaged` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，成功 200，事务无法开启 503，非法请求 400。原 HTTP IT 保持。

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过16秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998911，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-list-actor-final-authority 契约/证据。下一项类目列表读后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.273 类目软删除写后的当前授权（actor 角色撤销）

既有 DELETE `/admin/categories/{categoryId}?version=` 已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚行仍存活，成功 204，事务无法开启 503，非法版本 400。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998901，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-delete-actor-final-authority 契约/证据。下一项类目列表/属性 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.272 类目启停写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/categories/{categoryId}/status` 已在 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚状态，成功 200 enabled false，事务无法开启 503，非法请求体 400。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998891，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-status-actor-final-authority 契约/证据。下一项类目软删除 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.271 类目更新写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/categories/{categoryId}` 已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚名称与版本，成功 200 version 2，事务无法开启 503，非法请求体 400。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过17秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998881，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-update-actor-final-authority 契约/证据。下一项类目启停 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.270 类目创建写后的当前授权（actor 角色撤销）

既有 POST `/admin/categories` 已在 `insert` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚计数仍 0，成功 201 DISABLED，事务无法开启 503，非法请求体 400。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998871，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-create-actor-final-authority 契约/证据。下一项类目更新 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.269 品牌软删除写后的当前授权（actor 角色撤销）

既有 DELETE `/admin/brands/{brandId}?version=` 已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor 角色撤销 HTTP 围栏：撤权 403 且同事务回滚行仍存活，事务无法开启 503，非法版本 400，成功 204。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2919unit/295类00:29/16:39:58；相关IT首轮通过00:17/16:39:19。新行程11次=2登录+9应用；写后独立撤权403且行仍存活、版本仍1，恢复后204。终态 userId 998861、brandId 998861001、deleted true，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-delete-actor-final-authority 契约/证据。下一项类目创建 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.268 品牌启停写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/brands/{brandId}/status` 已在 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor 角色撤销 HTTP 围栏：撤权 403 且同事务回滚，事务无法开启 503，非法请求体 400，成功 200。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2918unit/295类00:30/16:38:28；相关IT首轮通过00:20/16:21:38。新行程11次=2登录+9应用；写后独立撤权403且状态仍ENABLED、版本仍1，恢复后200 enabled false version 2。终态 userId 998851、brandId 998851001，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-status-actor-final-authority 契约/证据。下一项品牌删除 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 7.267 品牌更新写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/brands/{brandId}` 保留字段规范化后更新，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `update` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。缺失品牌撤权时 403 非 404。无新路由/DDL/字段。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2917unit/295类；相关IT第二轮通过00:18/16:13:54（首轮因 Docker 停止/容器断连未发出请求），全量00:36/16:17:39。新行程11次=2登录+9应用；写后独立撤权403且名称仍原值、版本仍1，恢复后200 version 2。终态 userId 998841、brandId 998841001、name Updated brand fence、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH。见day65/brand-update-actor-final-authority契约/证据。

### 7.266 品牌创建写后的当前授权（actor 角色撤销）

既有 POST `/admin/brands` 保留编码与文案规范化后创建。请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `insert` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚计数仍 0，事务无法开启 503。成功 201 DISABLED。编码冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改更新/启停/软删除、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2916unit/295类与1相关IT首轮全过00:28/22:05:15与00:17/22:04:46。新行程11次=2登录+9应用；写后独立撤权403且计数仍0，恢复后201。终态 userId 998831、brandId 2117256605993336834、code BRAND_CREATE_FENCE、enabled false、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-create-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.265 商品媒体内容读后的当前授权（actor 角色撤销）

既有 GET `/admin/files/{fileId}/content` 保留 ID 规范化后签发短时 URL。路径先规范化，非法 ID 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务在真实 `findManagedProductMedia` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不返回 Location，事务无法开启 503。成功 307。缺失文件撤权时 403 非 404。无新路由/DDL/字段。本项不改上传或媒体关联写、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。签名器桩化。

新1unit、工作区全量2915unit/295类与1相关IT首轮全过00:28/22:00:16与00:16/21:59:47。新行程11次=2登录+9应用；读后独立撤权403且不返回 Location，恢复后307。终态 userId 998821、fileId 998821004、redirected true、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-content-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.264 商品媒体上传写后的当前授权（actor 角色撤销）

既有 POST `/admin/files/product-media` 保留文件规范化后上传。文件名与内容先规范化，非法文件 422 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `insertUploading` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不留下 ACTIVE 行，事务无法开启 503。成功 201 ACTIVE。无新路由/DDL/字段。本项不改内容读取或媒体关联写、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。对象存储 put/delete 桩化。

新1unit、工作区全量2914unit/295类与1相关IT首轮全过00:29/21:55:36与00:17/21:55:07。新行程11次=2登录+9应用；写后独立撤权403且 ACTIVE 仍0，恢复后201。终态 userId 998811、fileId 2117254179936636930、originalName cover.png、status ACTIVE、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-upload-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.263 商品媒体删除写后的当前授权（actor 角色撤销）

既有 DELETE `/admin/products/{productId}/media/{fileId}` 保留版本规范化后解除关联。路径与版本先规范化，非法版本 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `delete` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚关联仍存活、文件对象仍在，事务无法开启 503。成功 204。缺失商品/关联撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/替换、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2913unit/295类与1相关IT首轮全过00:27/21:50:05与00:17/21:49:37。新行程11次=2登录+9应用；写后独立撤权403且关联仍存活、文件对象仍在，恢复后204。终态 userId 998801、productId 998801001、fileId 998801004、deleted true、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-delete-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.262 商品媒体替换写后的当前授权（actor 角色撤销）

既有 PUT `/admin/products/{productId}/media/{fileId}` 保留类型与排序规范化后替换。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `update` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚说明仍为原值，事务无法开启 503。成功 200。缺失商品/关联/文件撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/删除、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2912unit/295类与1相关IT首轮全过00:28/21:45:49与00:16/21:45:18。新行程11次=2登录+9应用；写后独立撤权403且说明仍为原值，恢复后200。终态 userId 998791、productId 998791001、fileId 998791004、altText Replaced alt、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-replace-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.261 商品媒体创建写后的当前授权（actor 角色撤销）

既有 POST `/admin/products/{productId}/media` 保留类型与排序规范化后关联。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `insert` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚计数仍 0，事务无法开启 503。成功 201。缺失商品/文件撤权时 403 非 404。无新路由/DDL/字段。本项不改替换/删除、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2911unit/295类与1相关IT首轮全过00:26/21:43:16与00:17/21:42:47。新行程11次=2登录+9应用；写后独立撤权403且计数仍0，恢复后201。终态 userId 998781、productId 998781001、fileId 998781004、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-create-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.260 SKU 删除写后的当前授权（actor 角色撤销）

既有 DELETE `/admin/products/{productId}/skus/{skuId}` 保留先禁用再软删。路径与版本先规范化，非法版本 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚行仍存活，事务无法开启 503。成功 204。缺失商品/SKU 撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/替换、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2910unit/295类与1相关IT首轮全过00:27/21:40:16与00:16/21:39:47。新行程11次=2登录+9应用；写后独立撤权403且行仍存活，恢复后204。终态 userId 998771、productId 998771001、skuId 998771002、deleted true、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-sku-delete-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.259 SKU 替换写后的当前授权（actor 角色撤销）

既有 PUT `/admin/products/{productId}/skus/{skuId}` 保留 SKU 编码与价格规范化后替换。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `update` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚编码仍为原值，事务无法开启 503。成功 200。缺失商品/SKU 撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/删除、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2909unit/295类与1相关IT首轮全过00:26/21:35:15与00:16/21:34:37。新行程11次=2登录+9应用；写后独立撤权403且编码仍为原值，恢复后200。终态 userId 998761、productId 998761001、skuId 998761002、skuCode SKU_REPLACE_FENCE、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-sku-replace-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.258 SKU 创建写后的当前授权（actor 角色撤销）

既有 POST `/admin/products/{productId}/skus` 保留 SKU 编码与价格规范化后创建。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `insert` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚不插入，事务无法开启 503。成功 201。缺失商品撤权时 403 非 404。无新路由/DDL/字段。本项不改替换/删除、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2908unit/295类与1相关IT首轮全过00:29/21:30:13与00:16/21:29:35。新行程11次=2登录+9应用；写后独立撤权403且计数仍0，恢复后201。终态 userId 998751、productId 998751001、skuCode SKU_CREATE_FENCE、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-sku-create-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.257 商品状态写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/products/{productId}/status` 保留目标状态规范化后流转。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚仍 DRAFT，事务无法开启 503。成功 200 PENDING_REVIEW。缺失商品/详情撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/更新、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2907unit/295类与1相关IT首轮全过00:26/21:25:20与00:16/21:24:44。新行程11次=2登录+9应用；写后独立撤权403且状态仍 DRAFT，恢复后200 PENDING_REVIEW。终态 userId 998741、productId 998741001、status PENDING_REVIEW、mysqlVersion 3、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-status-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.256 商品更新写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/products/{productId}` 保留指定字段规范化后更新。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `update` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。缺失商品/类目/品牌撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/状态、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2906unit/295类与1相关IT首轮全过00:26/21:21:18与00:17/21:20:42。新行程11次=2登录+9应用；写后独立撤权403且标题仍为原值，恢复后200。终态 userId 998731、productId 998731001、title Updated product、mysqlVersion 3、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-update-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.255 商品创建写后的当前授权（actor 角色撤销）

既有 POST `/admin/products` 保留编号与文案规范化后创建 DRAFT。路径与请求体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `insert` 后再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚不插入，事务无法开启 503。成功 201 DRAFT。缺失类目/品牌撤权时 403 非 404。无新路由/DDL/字段。本项不改更新/状态、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2905unit/295类与1相关IT首轮全过00:26/21:18:38与00:16/21:18:01。新行程11次=2登录+9应用；写后独立撤权403且计数仍0，恢复后201 DRAFT。终态 userId 998721、productId 2117244840890929153、status DRAFT、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-create-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.254 商品索引诊断读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/products/{productId}/index-diagnostic` 保留诊断快照。路径与查询先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `lastIncremental` 后再核同一 actor 当前 DB `catalog:manage` 与 `index-job:manage`；撤权或身份改变 403 且不返回诊断，事务无法开启 503。成功 200。缺失商品撤权时 403 非 404。无新路由/DDL/字段。本项不改清理/修复/重建、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。生产隔离从 REPEATABLE_READ 改为 READ_COMMITTED。

新1unit、工作区全量2904unit/295类与1相关IT首轮全过00:26/21:14:54与00:17/21:14:15。新行程11次=2登录+9应用；读后独立撤权403且不返回诊断，恢复后200。终态 userId 998711、productId 998711001、readAfterRevocation true，模型0。3自有Java1生产隔离改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-index-diagnostic-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.253 全量重建发布写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-rebuilds/{jobId}/publish` 保留确认词 `PUBLISH` 后发布。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚仍 READY，事务无法开启 503。成功 202 PUBLISHING。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/详情/预览/受理/取消、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2903unit/295类与1相关IT首轮全过00:27/21:10:24与00:16/21:09:49。新行程11次=2登录+9应用；写后独立撤权403且任务仍 READY，恢复后202 PUBLISHING。终态 userId 998701、jobId 998701001、status PUBLISHING、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-publish-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.252 全量重建取消写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-rebuilds/{jobId}/cancel` 保留确认后取消。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚仍 PENDING，事务无法开启 503。成功 200 CANCELLED。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/详情/预览/受理/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2902unit/295类与1相关IT首轮全过00:27/21:05:12与00:17/21:04:35。新行程11次=2登录+9应用；写后独立撤权403且任务仍 PENDING，恢复后200 CANCELLED。终态 userId 998691、jobId 998691001、status CANCELLED、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-cancel-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.251 全量重建受理写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-rebuilds` 保留确认后受理。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚任务计数仍 0，事务无法开启 503。成功 202 PENDING。无新路由/DDL/字段。本项不改列表/详情/预览/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2901unit/295类与1相关IT首轮全过00:27/21:00:18与00:17/20:59:43。新行程11次=2登录+9应用；写后独立撤权403且任务计数仍 0，恢复后202 PENDING。终态 userId 998681、jobId 2117240234781798402、status PENDING、jobCount 1、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-request-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.250 全量重建预览读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/index-rebuilds/preview` 保留重建预览。路径与查询先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `projectionCounts` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回预览，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改列表/详情/受理/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2900unit/295类与1相关IT首轮全过00:26/20:55:16与00:17/20:54:41。新行程11次=2登录+9应用；读后独立撤权403且不返回预览，恢复后200 activeGeneration 1。终态 userId 998671、activeGeneration 1、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-preview-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.249 全量重建详情读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/index-rebuilds/{jobId}` 保留任务详情。路径与查询先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `find` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回任务，事务无法开启 503。成功 200。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/预览/受理/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2899unit/295类与1相关IT首轮全过00:27/20:50:13与00:16/20:49:38。新行程11次=2登录+9应用；读后独立撤权403且不返回任务，恢复后200 FAILED。终态 userId 998661、jobId 998661001、status FAILED、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-detail-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.248 全量重建列表读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/index-rebuilds` 保留历史列表。路径与查询先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `list` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回页，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改详情/预览/受理/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2898unit/295类与1相关IT首轮全过00:26/20:45:25与00:17/20:44:51。新行程11次=2登录+9应用；读后独立撤权403且不返回页，恢复后200 itemCount 1。终态 userId 998651、jobId 998651001、itemCount 1、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-rebuild-list-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.247 单品修复发布写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/publish` 保留确认词 `PUBLISH_REPAIR` 后发布。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `audit` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且同事务回滚仍 READY，事务无法开启 503。成功 202 PUBLISHING。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/详情/预览/受理/取消、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2897unit/295类与1相关IT首轮全过00:27/20:40:17与00:16/20:39:39。新行程11次=2登录+9应用；写后独立撤权403且任务仍 READY，恢复后202 PUBLISHING。终态 userId 998641、productId 998641200、jobId 998641001、status PUBLISHING、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-publish-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.246 单品修复取消写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/cancel` 保留确认后取消。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `audit` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且同事务回滚仍 PENDING，事务无法开启 503。成功 200 CANCELLED。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/详情/预览/受理/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2896unit/295类与1相关IT首轮全过00:27/20:35:14与00:16/20:34:36。新行程11次=2登录+9应用；写后独立撤权403且任务仍 PENDING，恢复后200 CANCELLED。终态 userId 998631、productId 998631200、jobId 998631001、status CANCELLED、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-cancel-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.245 单品修复受理写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/products/{productId}/index-repairs` 保留确认后受理。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `audit` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且同事务回滚任务计数仍 0，事务无法开启 503。成功 202 PENDING。审计角色查找不再与 INSERT 同句锁定 `sys_user_role`。缺失商品撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/详情/预览/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2895unit/295类与1相关IT第二轮全过00:26/20:32:43与00:16/20:32:07。新行程11次=2登录+9应用；写后独立撤权403且任务计数仍 0，恢复后202 PENDING。终态 userId 998621、productId 998621200、sourceJobId 998621000、jobId 2117233288758484994、status PENDING、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-request-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.244 单品修复预览读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/products/{productId}/index-repairs/preview` 保留商品绑定修复预览、已发布代数与当前模型指纹对齐。路径先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `snapshot` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且不返回预览，事务无法开启 503。成功 200。缺失商品撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/详情/受理/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2894unit/295类与1相关IT首轮全过00:28/20:25:42与00:17/20:25:04。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 activeGeneration 2。终态 userId 998611、productId 998611200、sourceJobId 998611000、activeGeneration 2、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-preview-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.243 单品修复详情读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/products/{productId}/index-repairs/{jobId}` 保留商品绑定修复任务详情。路径先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `find` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且不返回详情，事务无法开启 503。成功 200 FAILED。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改列表/预览/受理/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2893unit/295类与1相关IT首轮全过00:27/20:22:24与00:17/20:21:48。新行程11次=2登录+9应用；读后独立撤权403，恢复后200 FAILED。终态 userId 998601、productId 998601200、jobId 998601001、status FAILED、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-detail-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.242 单品修复列表读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/products/{productId}/index-repairs` 保留商品绑定修复历史页。路径与筛选先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `listRepairs` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且不返回页，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改预览/详情/受理/取消/发布、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2892unit/295类与1相关IT首轮全过00:28/20:18:29与00:17/20:17:53。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 itemCount 1。终态 userId 998591、productId 998591200、jobId 998591001、itemCount 1、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-repair-list-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.241 商品索引清理候选预览读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/index-cleanup-candidates` 保留已知任务目标的有界预览，预览本身不能删除索引。查询字段先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务在真实 `list` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回页，事务无法开启 503。成功 200。REPEATABLE_READ 会挡住同一事务内已提交的 actor 角色撤销，故 `load` 改为 READ_COMMITTED。缺失候选在撤权时 403 非 404。无新路由/DDL/字段。本项不改确认/领取/取消/恢复/对账、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 与确认 later-style HTTP IT 保持。`loadTarget`/`currentActor` 仍 REPEATABLE_READ。

新1unit、工作区全量2891unit/295类与1相关IT首轮全过00:33/20:11:26与00:19/20:10:42。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 itemCount 1。终态 userId 998581、sourceJobId 998581000、itemCount 1、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-preview-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.240 商品索引清理对账预览读后的当前授权（actor 角色撤销）

既有 GET `/admin/catalog/index-cleanups/{taskId}/reconciliation-preview` 保留对账观察。路径先规范化，非法字段或额外查询 400 不访问仓储。真实 `inspect` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回观察，事务无法开启 503。成功 200 INDEX_ABSENT。预览服务保持 NEVER，不跨 ES 持 SQL 事务。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改对账写/详情/列表、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2890unit/295类与1相关IT首轮全过00:35/20:07:44与00:17/20:07:05。新行程11次=2登录+9应用；读后独立撤权403，恢复后200 INDEX_ABSENT。终态 userId 998571、taskId 998571001、observation INDEX_ABSENT、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-reconciliation-preview-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.239 商品索引清理任务对账写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-cleanups/{taskId}/reconcile` 保留原 UUID 缺席确认。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `complete`/`audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚仍 REVIEW_REQUIRED，事务无法开启 503。成功 200 COMPLETED/ABSENT_CONFIRMED。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改详情/列表/领取/取消/恢复/受理、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2889unit/295类与1相关IT首轮全过00:32/20:04:36与00:19/20:04:01。新行程11次=2登录+9应用；写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后200 COMPLETED/ABSENT_CONFIRMED。终态 userId 998561、taskId 998561001、sourceJobId 998561000、status COMPLETED、outcome ABSENT_CONFIRMED、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-reconcile-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.238 商品索引清理任务受理写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-cleanups` 保留确认后受理。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `insert`/`audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚任务计数仍 0，事务无法开启 503。成功 202 PENDING。无新路由/DDL/字段。本项不改详情/列表/领取/取消/恢复、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2888unit/295类与1相关IT首轮全过00:29/20:00:09与00:16/19:59:36。新行程11次=2登录+9应用；写后独立撤权403且任务计数仍 0，恢复后202 PENDING。终态 userId 998551、sourceJobId 998551000、status PENDING、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-request-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.237 商品索引清理任务恢复写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-cleanups/{taskId}/resume` 保留确认后恢复。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `resume`/`audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚仍 REVIEW_REQUIRED，事务无法开启 503。成功 202 PENDING。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改详情/列表/领取/取消、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2887unit/295类与1相关IT首轮全过00:26/19:55:19与00:16/19:54:50。新行程11次=2登录+9应用；写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后202 PENDING。终态 userId 998541、taskId 998541001、sourceJobId 998541000、status PENDING、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-resume-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.236 商品索引清理任务取消写后的当前授权（actor 角色撤销）

既有 POST `/admin/catalog/index-cleanups/{taskId}/cancel` 保留确认后取消。路径与请求体先规范化，非法字段或额外查询 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短写事务在真实 `cancel`/`audit` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且同事务回滚仍 PENDING，事务无法开启 503。成功 200 CANCELLED。缺失任务撤权时 403 非 404。无新路由/DDL/字段。本项不改详情/列表/领取/恢复、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2886unit/295类与1相关IT首轮全过00:25/19:51:07与00:16/19:50:31。新行程11次=2登录+9应用；写后独立撤权403且任务仍 PENDING，恢复后200 CANCELLED。终态 userId 998531、taskId 998531001、status CANCELLED、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-cancel-actor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.235 商品索引清理任务列表读后的当前授权

既有 GET `/admin/catalog/index-cleanups` 保留清理任务分页列表。查询字段先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `list` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回页，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改详情/领取/取消/恢复、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2885unit/295类与1相关IT首轮全过00:26/19:45:05与00:17/19:44:34。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 itemCount 1。终态 userId 998521、taskId 998521001、itemCount 1、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.234 商品索引清理任务详情读后的当前授权

既有 GET `/admin/catalog/index-cleanups/{taskId}` 保留清理任务详情。路径 ID 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `find` 后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回详情，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改列表/领取/取消/恢复、模型生成与售后路径语义。缺失查找 403 非 404 保持。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2884unit/295类与1相关IT首轮全过00:26/19:41:24与00:16/19:40:36。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 PENDING。终态 userId 998511、taskId 998511001、status PENDING、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.233 商品索引清理确认读后的当前授权

既有 GET `/admin/catalog/index-cleanup-candidates` 保留已知任务目标有界预览。查询字段先规范化，非法字段 400 不访问仓储。ES 观察后独立 REQUIRES_NEW/READ_COMMITTED/五秒确认短事务在真实路由核对后再核同一 actor 当前 DB `maintenance:manage`；撤权或身份改变 403 且不返回页，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改领取/取消/恢复、模型生成与售后路径语义。既有预览列表读后 HTTP IT 保持。

新2unit、工作区全量2883unit/295类与1相关IT通过00:26/19:38:07与00:16/19:37:35。新行程11次=2登录+9应用；确认后独立撤权403，恢复后200。终态 userId 998501、itemCount 0、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-cleanup-confirm-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.232 知识来源详情读后的当前授权

既有 GET `/admin/knowledge/sources/{sourceId}` 保留知识来源详情。路径 ID 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `findById` 后再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且不返回详情，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改列表/CRUD、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新2unit、工作区全量2881unit/295类与1相关IT首轮全过00:26/19:30:51与00:16/19:30:19。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 ENABLED。终态 userId 998491、sourceId 998491100、status ENABLED、readAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.231 知识来源列表读后的当前授权

既有 GET `/admin/knowledge/sources` 保留知识来源分页列表。查询字段先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `findPage` 后再核同一 actor 当前 DB `knowledge:manage`；授权查找本身也独立 REQUIRES_NEW。撤权或身份改变 403 且不返回页，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改来源详情/CRUD、模型生成与售后路径语义。既有全局权限剥离 HTTP IT 保持。

新1unit、工作区全量2879unit/295类与1相关IT首轮全过00:26/19:25:50与00:16/19:25:15。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 total 1。终态 userId 998481、sourceId 998481100、total 1、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-source-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.230 商品索引任务重试写后的当前授权

既有 POST `/admin/catalog/index-jobs/{jobId}/retry` 保留失败商品索引任务入队重试。路径 ID 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `scheduleRetry` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 202。无新路由/DDL/字段。本项不改列表/详情读、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2878unit/295类与1相关IT首轮全过00:25/19:20:56与00:16/19:20:06。新行程11次=2登录+9应用；写后独立撤权403且任务仍FAILED，恢复后202且 RETRY_WAIT。终态 userId 998471、jobId 998471400、status RETRY_WAIT、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-index-job-retry-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.229 知识索引任务重试写后的当前授权

既有 POST `/admin/knowledge/jobs/{jobId}/retry` 保留失败知识索引任务入队重试。路径 ID 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `scheduleRetry` 后再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 202。无新路由/DDL/字段。本项不改列表/详情读、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2877unit/295类与1相关IT首轮全过00:26/19:16:40与00:16/19:16:05。新行程11次=2登录+9应用；写后独立撤权403且任务仍FAILED，恢复后202且 RETRY_WAIT。终态 userId 998461、jobId 998461400、status RETRY_WAIT、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-index-job-retry-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.228 知识动作回执读后的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/{operation}/result` 保留核对本 actor 原始确认动作是否已提交，不执行该动作。路径 ID 与确认体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实版本查找后再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且不返回观察，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改发布/停用/来源 CRUD、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2876unit/295类与1相关IT首轮全过00:25/19:13:34与00:16/19:13:01。新行程11次=2登录+9应用；读后独立撤权403，恢复后200且 UNCONFIRMED。终态 userId 998451、sourceId 998451100、versionId 998451200、observation UNCONFIRMED、observedVersionStatus ACTIVE、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-action-receipt-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.227 知识版本发布写后的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/publish` 保留已索引知识版本发布。路径 ID 与确认体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `SET status = 'ACTIVE'` 后再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。索引核验在本项 HTTP IT 中打桩。无新路由/DDL/字段。回滚与发布共用 `activate`。本项不改停用/来源 CRUD、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2875unit/295类与1相关IT首轮全过00:25/19:10:21与00:17/19:09:49。新行程11次=2登录+9应用；写后独立撤权403且版本仍INDEXING，恢复后200且 ACTIVE。终态 userId 998441、sourceId 998441100、versionId 998441200、status ACTIVE、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-publication-activate-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.226 知识版本停用写后的当前授权

既有 POST `/admin/knowledge/versions/{versionId}/disable` 保留已发布知识版本停用。路径 ID 与确认体先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `SET status = 'DISABLED'` 后再核同一 actor 当前 DB `knowledge:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改发布/回滚/来源 CRUD、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2874unit/295类与1相关IT首轮全过00:26/19:05:56与00:17/19:05:23。新行程11次=2登录+9应用；写后独立撤权403且版本仍ACTIVE，恢复后200且 DISABLED。终态 userId 998431、sourceId 998431100、versionId 998431200、status DISABLED、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-publication-disable-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.225 失败媒资恢复写后的当前授权

既有 POST `/admin/files/{fileId}/recovery` 保留属主失败媒资确认恢复。路径 ID 与 confirmed=true 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务原先已有，本项补写后独立撤权 HTTP 围栏；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。对象存储 delete 在本项 HTTP IT 中打桩。无新路由/DDL/字段。本项不改上传/发现、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2873unit/295类与1相关IT首轮全过00:26/19:01:47与00:16/19:01:15。新行程11次=2登录+9应用；写后独立撤权403且文件仍FAILED，恢复后200且 DELETED。终态 userId 998421、fileId 998421500、recoveryState DELETED、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/owned-failed-media-recovery-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.224 用户角色替换写后的当前授权

既有 PUT `/admin/users/{userId}/roles` 保留管理员替换目标用户角色。路径 ID 与 roleCodes 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务原先已有，本项补写后独立撤权 HTTP 围栏；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改登录/鉴权读、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2872unit/295类与1相关IT首轮全过00:25/18:55:36与00:16/18:55:03。新行程11次=2登录+9应用；写后独立撤权403且目标仍CUSTOMER，恢复后替换200且 CUSTOMER_SERVICE。终态 userId 998411、targetUserId 998413、roleCode CUSTOMER_SERVICE、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-role-replace-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.223 库存调整写后的当前授权

既有 POST `/admin/inventory/{inventoryId}/adjustments` 保留库存在手调整。路径 ID 与 delta/version/reason/幂等键先规范化，非法字段 400 不访问仓储。独立 TransactionTemplate REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `insertAdjustment` 后再核同一 actor 当前 DB `inventory:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。成功 200。无新路由/DDL/字段。本项不改仓/库存/台账读、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2871unit/295类与1相关IT首轮全过00:26/18:50:48与00:16/18:50:14。新行程11次=2登录+9应用；写后独立撤权403且在手仍10，恢复后调整200且 afterOnHand 11。终态 userId 998401、warehouseId 998401050、inventoryId 998401070、ledgerId 2117207650878156801、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/inventory-adjustment-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.222 Mock 物流事件写后的当前授权

既有 POST `/admin/fulfillment/shipments/{shipmentId}/mock-events` 保留已认领发货单追加 Mock 物流事件，来源 `MOCK_LOGISTICS`。路径 ID 与事件字段先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务原先已有，本项补写后独立撤权 HTTP 围栏；撤权或身份改变 403 且同事务回滚，事务无法开启 503。新建 201、重复回放 200。无新路由/DDL/字段。本项不改商城物流事件/认领/发货、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2870unit/295类与1相关IT首轮全过00:26/18:45:27与00:17/18:44:53。新行程11次=2登录+9应用；写后独立撤权403且事件行数0，恢复后新建201且 MOCK_LOGISTICS。终态 userId 998391、orderId 998391100、warehouseId 998391050、shipmentId 998391400、eventId 2117206304011661313、eventType TRANSIT、source MOCK_LOGISTICS、writeAfterRevocation true，模型0。3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/mock-shipment-event-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.221 履约物流事件写后的当前授权

既有 POST `/admin/fulfillment/shipments/{shipmentId}/events` 保留已认领发货单追加商城物流事件。路径 ID 与事件字段先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `insertShipmentEvent` 后再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。新建 201、重复回放 200。无新路由/DDL/字段。Mock 物流 `appendFromMockLogistics` 已独立 REQUIRES_NEW，本项不改其语义。本项不改认领/发货、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2869unit/295类与1相关IT首轮全过00:25/18:40:33与00:16/18:40:01。新行程11次=2登录+9应用；写后独立撤权403且事件行数0，恢复后新建201。终态 userId 998381、orderId 998381100、warehouseId 998381050、shipmentId 998381400、eventId 2117205079446872066、eventType TRANSIT、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/shipment-event-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.220 履约发货写后的当前授权

既有 POST `/admin/fulfillment/shipments/{shipmentId}/ship` 保留 PICKING 发货单交运。路径 ID 与承运字段先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `markShipmentShipped` 后再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。无新路由/DDL/字段。本项不改认领/发货事件、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2868unit/295类与1相关IT首轮全过00:26/18:35:48与00:17/18:35:14。新行程11次=2登录+9应用；写后独立撤权403且发货单仍PICKING，恢复后发货200且SHIPPED。终态 userId 998371、orderId 998371100、warehouseId 998371050、shipmentId 998371400、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/fulfillment-shipment-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.219 履约认领写后的当前授权

既有 POST `/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim` 保留 PAID 订单按仓认领。路径 ID 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务在真实 `insertClaim` 后再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 且同事务回滚，事务无法开启 503。无新路由/DDL/字段。本项不改发货/发货事件、模型生成与售后路径语义。缺失查找 403 非 404 保持。

既有事务注解加强、工作区全量2867unit/295类与1相关IT首轮全过00:26/18:32:21与00:16/18:31:44。新行程11次=2登录+9应用；写后独立撤权403且发货单回滚，恢复后认领201。终态 userId 998361、orderId 998361100、warehouseId 998361050、shipmentId 2117202996123529217、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/fulfillment-claim-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.218 库存台账读后的当前授权

既有 GET `/admin/inventory/{inventoryId}/logs` 保留库存台账分页。路径 ID 先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `findInventoryLedger` 后再核同一 actor 当前 DB `inventory:manage`；撤权或身份改变 403 且不返回行，事务无法开启 503。无新路由/DDL/字段。本项不改仓库列表/库存分页、模型生成与售后路径语义。缺失查找 403 非 404 保持。

新1unit、工作区全量2867unit/295类与1相关IT首轮全过00:26/18:26:29与00:17/18:25:55。新行程11次=2登录+9应用；读后独立撤权403，恢复后列表200。终态 userId 998351、inventoryId 998351070、warehouseId 998351050、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/inventory-ledger-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.217 库存分页读后的当前授权

既有 GET `/admin/inventory` 保留库存余额分页。筛选先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `findInventory` 后再核同一 actor 当前 DB `inventory:manage`；撤权或身份改变 403 且不返回行，事务无法开启 503。无新路由/DDL/字段。本项不改仓库列表/台账、模型生成与售后路径语义。

新1unit、工作区全量2866unit/295类与1相关IT首轮全过00:27/18:20:59与00:17/18:20:25。新行程11次=2登录+9应用；读后独立撤权403，恢复后列表200。终态 userId 998341、inventoryId 998341070、warehouseId 998341050、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/inventory-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.216 仓库列表读后的当前授权

既有 GET `/admin/warehouses` 保留仓库摘要列表。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `findWarehouses` 后再核同一 actor 当前 DB `inventory:manage`；撤权或身份改变 403 且不返回行，事务无法开启 503。无新路由/DDL/字段。本项不改库存分页/台账、模型生成与售后路径语义。

新1unit、工作区全量2865unit/295类与1相关IT首轮全过00:25/18:17:54与00:17/18:17:21。新行程10次=2登录+8应用；读后独立撤权403，恢复后列表200。终态 userId 998331、warehouseId 998331001、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/warehouse-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.215 客服队列读后的当前授权

既有 GET `/admin/cs/conversations` 保留脱敏结构化会话摘要分页。筛选先规范化，非法字段 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务在真实 `findPage` 后再核同一 actor 当前 DB `cs-conversation:read`；撤权或身份改变 403 且不返回行，事务无法开启 503。无新路由/DDL/字段。本项不改模型生成与售后路径语义。`findPage` 自身数据库失败仍按原全局处理。

既有事务注解加强、工作区全量2864unit/295类与1相关IT首轮全过00:27/18:12:11与00:16/18:11:32。新行程11次=2登录+9应用；读后独立撤权403，恢复后列表200。终态 userId 998321、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/support-queue-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.214 导购回合受理投影围栏

既有内部 `GuideTurnTransactionService.prepare` / POST `/assistant/chat/stream` 带 `guideTurn` 保留本人或游客写消息与 PENDING。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；二次受理撤权或身份改变 403 且不落 Redis，受理依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后先内部 project 再受理。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/18:06:22与00:17/18:05:49。新行程20次=2登录+18应用；二次受理独立撤权403且首笔投影仍PENDING，恢复后投影APPLIED且消息4。终态 sessionId 01M6DVHSJ9RDGQGYTRRCNTDSGB、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-turn-prepare-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.213 导购状态推进投影围栏

既有内部 `GuideStateService.advance` 保留本人或游客写 Redis 回合。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，推进依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无公开 HTTP 写、无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后先内部 project 再推进。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/18:01:10与00:16/18:00:32。新行程21次=2登录+19应用；写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且GET回合2。终态 sessionId 01M6DV84DWZ3W6A02F04X8FFSP、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-advance-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.212 导购状态重置投影围栏

既有 POST `/assistant/sessions/{sessionId}/guide-state/reset` 保留本人或游客清零 Redis 槽位与回合。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，重置依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后先内部 project 再重置。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:27/17:58:05与00:17/17:57:29。新行程20次=2登录+18应用；写后独立撤权403且投影仍PENDING，恢复后投影APPLIED、修订变化且回合0。终态 sessionId 01M6DV2HVMVGC7QYW7AM4KZBHA、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-reset-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.211 导购状态替换投影围栏

既有 PUT `/assistant/sessions/{sessionId}/guide-state` 保留本人或游客写 Redis 槽位。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，替换依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后先内部 project 再替换。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/17:55:08与00:17/17:54:36。新行程20次=2登录+18应用；写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且修订变化。终态 sessionId 01M6DTX8G5988C8QXBK6SET0E3、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-replace-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.210 导购提案确认投影围栏

既有 POST `/assistant/sessions/{sessionId}/guide-proposals/confirm` 保留本人或游客 apply Redis 提案。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，确认依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后先内部 project 再确认。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:30/17:51:49与00:18/17:51:12。新行程22次=2登录+20应用；写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且修订变化。终态 sessionId 01M6DTQ1003W8XV72H48065C1C、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-proposal-confirm-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.209 导购提案签发投影围栏

既有内部 `GuideProposalTransactionService.issue` 保留本人或游客签发 Redis 提案。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，签发依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。管理员非归属保持 404。无新路由/DDL/字段。显式仅看有货不调模型。本项不改模型生成与售后路径语义。恢复后先内部 project 再 issue。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:25/17:48:44与00:17/17:48:11。新行程20次=2登录+18应用；写后独立撤权403且投影仍PENDING、无提案键，恢复后投影APPLIED且提案键非空。终态 sessionId 01M6DTHG40C6NBQMQCDTNGFH55、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-proposal-issue-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.208 导购提案预检投影围栏

既有 POST `/assistant/sessions/{sessionId}/guide-proposals` 的 snapshot/check 保留本人或游客锁定当前修订。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，预检依赖错误 503。缺失会话仍 404。游客路径仍只核 cookie 归属。管理员非归属保持 404。无新路由/DDL/字段。显式 MERGE「仅看有货」不调模型。本项不改模型生成与售后路径语义。恢复后先内部 project 再 MERGE。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:25/17:45:07与00:17/17:44:34。新行程20次=2登录+18应用；写后独立撤权403且投影仍PENDING、无提案键，恢复后投影APPLIED且MERGE REVIEW_REQUIRED。终态 sessionId 01M6DTAWAVPJ7HWV6TJS5GDD08、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-proposal-snapshot-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.207 导购状态读投影围栏

既有 GET `/assistant/sessions/{sessionId}/guide-state` 保留本人或游客读 Redis 快照，且仍会投影未落地 PENDING 受理。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，读依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后走 GET，不启动模型。撤权后未写入确认不用 GET 导购状态。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/17:41:26与00:17/17:40:52。新行程17次=2登录+15应用；写后独立撤权403且投影仍PENDING，恢复后GET回合1、投影APPLIED。终态 sessionId 01M6DT442PV6TA99WNWZSJVB6W、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-read-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.206 导购生成认领投影围栏

既有内部 `GuideTurnTransactionService.claimGeneration` 保留本人或游客把 PENDING 助手转为 STREAMING。登录顾客独立短事务在真实会话锁定之后、`reconcile` 之前再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，写入依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后走内部 project 再 claimGeneration，不启动模型。GET 导购状态会 reconcile 未投影受理。

既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:28/17:35:35与00:17/17:34:54。新行程18次=2登录+16应用；写后独立撤权403且投影仍PENDING、助手仍PENDING，恢复后投影APPLIED、助手STREAMING。终态 sessionId 01M6DSS6R16273N6KPEHBFPBJ4、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-claim-generation-reconcile-fence契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.205 导购投影写后的当前授权

既有内部 `GuideTurnTransactionService.project` 保留本人或游客把 PENDING 受理投影到 Redis。登录顾客独立短事务在真实会话锁定之后、`reconcile` 前后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis，写入依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后走内部 project，不启动模型。GET 导购状态会 reconcile 未投影受理。

新11unit、工作区全量2864unit/295类与1相关IT首轮全过00:27/17:30:45与00:18/17:30:13。新行程19次=2登录+17应用；写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且GET回合1。终态 sessionId 01M6DSGHATCA46BG5D7YTTB8QD、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-turn-project-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.204 导购生成认领写后的当前授权

既有内部 `GuideTurnTransactionService.claimGeneration` 保留本人或游客将 PENDING 助手消息转为 STREAMING。登录顾客独立短事务在真实会话锁定与状态转换前后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后走内部 claimGeneration，不启动模型。

新11unit、工作区全量2853unit/294类与1相关IT首轮全过00:26/17:24:49与00:17/17:24:18。新行程18次=2登录+16应用；写后独立撤权403且助手仍PENDING，恢复后认领且STREAMING。终态 sessionId 01M6DS58VXWFWTWCEYXQHK9R70、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-claim-generation-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.203 助手消息追加写后的当前授权

既有内部 `RagConversationService.appendMessage` / `appendPendingAssistant`（POST `/assistant/chat/stream` 普通聊天的 SQL 写入）保留本人或游客追加用户消息或待助手消息。登录顾客独立短事务在真实会话锁定与消息插入前后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。事务仍 REQUIRED，导购回合受理同事务回滚保持。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后走内部 append，不启动模型。

新11unit、工作区全量2842unit/293类与1相关IT首轮全过00:28/17:19:32与00:14/17:18:57。新行程15次=2登录+13应用；写后独立撤权403且消息仍0，恢复后追加且消息1。终态 sessionId 01M6DRVWST0V3V5V16T2HDDJWR、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-message-append-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.202 导购回合受理写后的当前授权

既有 POST `/assistant/chat/stream` 带 `guideTurn` 的 SQL 受理（`GuideTurnTransactionService.prepare` / `prepareChat`）保留本人或游客写入用户消息、待助手消息与 PENDING 受理行。登录顾客独立短事务在真实会话锁定与消息/受理写入前后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503。缺失会话撤权时 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型生成与售后路径语义。恢复后走内部 prepare，不启动模型。

新11unit、工作区全量2831unit/292类与1相关IT首轮全过00:27/17:12:55与00:13/17:11:18。新行程17次=2登录+15应用；写后独立撤权403且消息仍0，恢复后受理且消息2。终态 sessionId 01M6DRDWHKD0W5M66Y8FP11D25、writeAfterRevocation true，模型0。5自有Java1生产4测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-turn-prepare-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.201 导购状态内部推进写后的当前授权

既有内部 `GuideStateService.advance` 保留本人或游客推进导购回合。登录顾客独立短事务在真实会话锁定与 `compareAndSet` 前后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis。无公开 HTTP 写路由；GET 导购状态用于确认未写入。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改导购回合聊天 POST 与售后路径语义。

新11unit、工作区全量2820unit/291类与1相关IT首轮全过00:29/17:02:11与00:18/17:01:31。新行程18次=2登录+16应用；写后独立撤权403且回合仍0，恢复后推进且GET回合1。终态 sessionId 01M6DQW2NAHBP0CYYE9DRS3YDW、writeAfterRevocation true，模型0。5自有Java1生产4测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-advance-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.200 导购提案预检读后的当前授权

既有 POST `/assistant/sessions/{sessionId}/guide-proposals` 的 MERGE/REPLACE 预检（snapshot/check）保留本人或游客锁定当前导购状态。登录顾客独立短事务在真实会话锁定后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`，再读 Redis 状态；撤权或身份改变 403 且不进入签发。空会话仍 404，以保持平台管理员非归属 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改模型 REPLACE 抽取、聊天 POST 与售后路径语义。

新11unit、工作区全量2809unit/290类与1相关IT首轮全过00:28/16:52:48与00:17/16:52:13。新行程17HTTP=2登录+15应用；写后独立撤权403且Redis未签发，恢复后签发200。终态 sessionId 01M6DQB17ETRFJ5SDB9NEWJH9N、writeAfterRevocation true，模型0。4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-proposal-snapshot-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.199 导购提案签发写后的当前授权

既有 POST `/assistant/sessions/{sessionId}/guide-proposals` 保留本人或游客签发待审提案。登录顾客独立短事务在真实会话锁定与 Redis 读后、以及 `issue`/`issueExplicit` 后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis 写，依赖错误 503。空会话后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改 check/snapshot、模型 REPLACE 预览、聊天 POST 与售后路径语义。错误角色仍按既有归属 404。

新11unit、工作区全量2798unit/289类与1相关IT首轮全过00:29/16:48:03与00:18/16:47:22。新行程17HTTP=2登录+15应用；写后独立撤权403且Redis未签发，恢复后签发200。终态 sessionId 01M6DQ257Y3YXMCR8GYB1N1PPY、writeAfterRevocation true，模型0。4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-proposal-issue-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.198 导购提案确认写后的当前授权

既有 POST `/assistant/sessions/{sessionId}/guide-proposals/confirm` 保留本人或游客确认待审提案。sessionId/token/revision/confirmed 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实会话锁定与 Redis 读后、以及 `apply` 后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis 写，依赖错误 503。空会话后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改预览/issue 与聊天 POST、售后路径语义。

新11unit、工作区全量2787unit/288类与1相关IT首轮全过00:30/16:42:45与00:18/16:42:07。新行程17HTTP=2登录+15应用；写后独立撤权403且Redis未apply，恢复后确认200。终态 sessionId 01M6DPRHZN5GQZJKHHZKYH9GB1、writeAfterRevocation true，模型0。4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-proposal-confirm-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.197 导购状态重置写后的当前授权

既有 POST `/assistant/sessions/{sessionId}/guide-state/reset` 保留本人或游客以空槽位围栏重置导购状态。sessionId 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实会话锁定与 Redis 当前修订读后、以及 `compareAndSet` 后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis 写，依赖错误 503。空会话后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改提案/聊天 POST 与售后路径语义。

新11unit、工作区全量2776unit/287类与1相关IT首轮全过00:28/16:37:06与00:18/16:36:27。新行程15HTTP=2登录+13应用；写后独立撤权403且Redis未写入，恢复后重置200。终态 sessionId 01M6DPE5Y98QZT46MTKNBZY0GN、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-reset-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.196 导购状态写后的当前授权

既有 PUT `/assistant/sessions/{sessionId}/guide-state` 保留本人或游客显式替换导购槽位。sessionId/guideSlots 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实会话锁定与 Redis 当前修订读后、以及 `compareAndSet` 后再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不落 Redis 写，依赖错误 503。空会话后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改 reset/提案/聊天 POST 与售后路径语义。

新11unit、工作区全量2765unit/286类与1相关IT首轮全过00:27/16:33:03与00:17/16:32:29。新行程15HTTP=2登录+13应用；写后独立撤权403且Redis未写入，恢复后替换200。终态 sessionId 01M6DP6XD2JH1FK047XS9Y4KT3、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-replace-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.195 导购状态读的当前授权

既有 GET `/assistant/sessions/{sessionId}/guide-state` 保留本人或游客归属导购快照。sessionId 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实 `findOwnedActiveSessionForUpdate` 与 Redis 读后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不返回快照，依赖错误 503。空会话后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。缺失 Redis 状态仍 200。无新路由/DDL/字段。本项不改 PUT/reset/提案/聊天 POST 与售后路径语义。

新11unit、工作区全量2754unit/285类与1相关IT首轮全过00:26/16:27:15与00:17/16:26:37。新行程13HTTP=2登录+11应用；读后独立撤权403，恢复后读取200。终态 sessionId 01M6DNW540JWVXGWYAC73K9TRS、readAfterRevocation true，模型0。4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-guide-state-read-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.194 助手流回放读的当前授权

既有 GET `/assistant/chat/stream/{traceId}/replay` 保留本人或游客归属助手流回放。traceId 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实 `findOwnedAssistantStream` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不返回事件，依赖错误 503。空流后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。空 Redis 回放仍 200 SSE。无新路由/DDL/字段。本项不改导购状态/提案/聊天 POST 与售后路径语义。

新11unit、工作区全量2743unit/284类与1相关IT首轮全过00:33/16:20:44与00:19/16:20:02。新行程13HTTP=2登录+11应用；读后独立撤权403，恢复后回放200。终态 sessionId 01M6DNG04R23BDDDS4B24NH037、traceId 01M6STRM000000000000000001、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-stream-replay-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.193 助手会话创建写后的当前授权

既有 POST `/assistant/sessions` 保留游客或登录顾客新开会话。productId/title 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实 `createSession` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。游客路径仍签发 cookie 并只写游客归属。无新路由/DDL/字段。本项不改流读与售后路径语义。

新9unit、工作区全量2732unit/283类与1相关IT首轮全过00:31/16:11:40与00:18/16:11:03。新行程11HTTP=2登录+9应用；写后独立撤权403且创建回滚，恢复后创建201。终态 sessionId 01M6DMZJQM1H8J74XWWS127EM9、ownedCount 1、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-session-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.192 助手反馈写后的当前授权

既有 POST `/assistant/feedback` 保留本人或游客对已完成助手消息的评分。messageId 与 rating 先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实 `saveOwnedFeedback` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空消息后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改其它 RAG 创建/流读与售后路径语义。

新11unit、工作区全量2723unit/282类与1相关IT首轮全过00:30/16:06:59与00:17/16:06:22。新行程13HTTP=2登录+11应用；写后独立撤权403且反馈回滚，恢复后写入200。终态 sessionId 01M6DMPZZNK3WTFEXX6K5TSTPJ、messageId 01M6FEED000000000000000001、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-feedback-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.191 助手会话消息读的当前授权

既有 GET `/assistant/sessions/{sessionId}/messages` 保留本人或游客归属消息。路径会话号与 limit 先规范化，非法字段 400 不访问仓储。登录顾客独立短只读事务在真实 `findOwnedMessages` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不返回行，依赖错误 503。游客路径仍只核 cookie 归属。空历史或不匹配仍 200 空 items。无新路由/DDL/字段。本项不改反馈写与售后路径语义。

新10unit、工作区全量2712unit/281类与1相关IT首轮全过00:27/16:00:54与00:18/16:00:20。新行程13HTTP=2登录+11应用；读后独立撤权403，恢复后读取200且 listed 0。终态 sessionId 01M6DMBYJ9S1MXCZQ1E3P11RFZ、readAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-session-messages-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.190 助手会话列表读的当前授权

既有 GET `/assistant/sessions` 保留本人或游客归属会话列表。limit 先规范化，非法字段 400 不访问仓储。登录顾客独立短只读事务在真实 `findOwnedActiveSessions` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且不返回行，依赖错误 503。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改消息读/反馈写与售后路径语义。

新9unit、工作区全量2702unit/280类与1相关IT首轮全过00:33/15:56:30与00:19/15:55:53。新行程12HTTP=2登录+10应用；读后独立撤权403，恢复后列表200且 listed 1。终态 sessionId 01M6DM3T1NGJQQRBHDDP0VT61E、readAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-session-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.189 助手会话删除写后的当前授权

既有 DELETE `/assistant/sessions/{sessionId}` 保留本人或游客归属软删。路径会话号先规范化，非法字段 400 不访问仓储。登录顾客独立短事务在真实 `softDeleteOwnedSession` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空会话后再核，撤权 403 非 404。游客路径仍只核 cookie 归属。无新路由/DDL/字段。本项不改其它 RAG 归属写/读与售后路径语义。

新11unit、工作区全量2693unit/279类与1相关IT首轮全过00:29/15:52:38与00:19/15:52:04。新行程13HTTP=2登录+11应用；写后独立撤权403且会话仍为ACTIVE，恢复后删除200。终态 sessionId 01M6DKWTENDPEPJ7GT9F95GEN5、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-session-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.188 助手会话认领写后的当前授权

既有 POST `/assistant/sessions/{sessionId}/claim` 保留游客会话认领到当前登录顾客。路径会话号先规范化，非法字段 400 不访问仓储。独立短事务在真实 `claimGuestSession` 后，再核同一 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空会话后再核，撤权 403 非 404。控制器 PreAuthorize 仍 `isAuthenticated()`。无新路由/DDL/字段。本项不改其它 RAG 归属写与售后路径语义。

新10unit、工作区全量2682unit/278类与1相关IT首轮全过00:27/15:47:08与00:17/15:46:30。新行程13HTTP=2登录+11应用；写后独立撤权403且会话仍为游客，恢复后认领200。终态 sessionId 01M6DKJK8ME2T0Z1F369V3B6X8、writeAfterRevocation true，模型0。7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/assistant-session-claim-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.187 未使用私有助手清理

购物车、资料、地址、品牌写、商品媒体写、SKU 写删除当前授权内联后不再调用的私有助手。无新路由/DDL/字段，不改既有 HTTP 语义。分类写 `requireForUpdate(id, actor)` 仍保留。本项不改售后路径语义。

新8unit、工作区全量2672unit/277类首轮全过00:25/15:39:46。HTTP不适用。终态 removedHelpers 8，模型0。7自有Java6生产1测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/dead-helper-removal契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.186 当前用户读的当前授权

既有 GET `/auth/me` 保留当前主体身份。独立短只读事务在真实 `findActiveMe` 后，再核同一 actor 当前 DB `catalog:read`；撤权或身份改变 403，依赖错误 503。空用户后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改售后路径语义。

新8unit、工作区全量2664unit/276类与1相关IT首轮全过00:26/15:31:09与00:17/15:30:31。新行程10HTTP=2登录+8应用；读后独立撤权403，恢复后读取200。终态 userId 998041、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/auth-me-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.185 顾客订单支付最新读的当前授权

既有 GET `/orders/{orderId}/payment` 保留本人最新支付记录。路径 ID 先规范化，非法字段 400 不访问仓储。独立短只读事务在真实 `findLatestOwnedByOrder` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:read-own`；撤权或身份改变 403，依赖错误 503。空订单后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改售后路径语义。

新10unit、工作区全量2656unit/275类与1相关IT首轮全过00:26/15:25:28与00:16/15:24:54。新行程12HTTP=2登录+10应用；读后独立撤权403，恢复后读取200。终态 orderId 998031100、authorizedMissing NOT_FOUND、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-payment-read-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.184 顾客订单支付写后的当前授权

既有 POST `/payments/mock-pay` 保留本人模拟支付待支付订单。幂等键与结果先规范化，非法字段 400 不访问仓储。独立短事务在真实 `markOrderPaid` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:pay-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空订单后再核，撤权 403 非 404。状态冲突后再核，撤权 403 非 409。无新路由/DDL/字段。本项不改支付最新读路径语义。

新10unit、工作区全量2646unit/274类与1相关IT首轮全过00:59/15:21:21与00:17/15:20:06。新行程12HTTP=2登录+10应用；写后独立撤权403且状态回滚，恢复后支付201。终态 orderId 998021100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-pay-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.183 顾客订单确认写后的当前授权

既有 POST `/orders/{orderId}/confirm` 保留本人确认已发货订单。路径 ID 先规范化，非法字段 400 不访问仓储。独立短事务在真实 `completeOrder` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:confirm-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空订单后再核，撤权 403 非 404。状态冲突后再核，撤权 403 非 409。无新路由/DDL/字段。本项不改支付路径语义。

新10unit、工作区全量2636unit/273类与1相关IT首轮全过00:26/15:15:39与00:16/15:14:56。新行程12HTTP=2登录+10应用；写后独立撤权403且状态回滚，恢复后确认200。终态 orderId 998011100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-confirm-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.182 顾客订单取消写后的当前授权

既有 POST `/orders/{orderId}/cancel` 保留本人取消待支付订单。路径 ID 与原因先规范化，非法字段 400 不访问仓储。独立短事务在真实 `cancelOrder` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:cancel-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空订单后再核，撤权 403 非 404。状态冲突后再核，撤权 403 非 409。无新路由/DDL/字段。本项不改订单确认路径语义。

新10unit、工作区全量2626unit/272类与1相关IT首轮全过00:27/15:11:43与00:17/15:11:03。新行程12HTTP=2登录+10应用；写后独立撤权403且状态回滚，恢复后取消200。终态 orderId 998001100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-cancel-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.181 顾客订单详情读的当前授权

既有 GET `/orders/{orderId}` 保留本人订单详情且不是删除授权。路径 ID 先规范化，非法字段 400 不访问仓储。独立短事务在真实 `findOwnedById` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:read-own`；撤权或身份改变 403 且不返回行，依赖错误 503。空订单后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改订单取消/确认路径语义。

新9unit、工作区全量2616unit/271类与1相关IT首轮全过00:27/15:01:25与00:17/15:00:45。新行程12HTTP=2登录+10应用；读后独立撤权403，恢复后详情200。终态 orderId 997991100、authorizedMissing NOT_FOUND、readAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.180 顾客订单列表读的当前授权

既有 GET `/orders` 保留本人订单列表且不是删除授权。分页与状态先规范化，非法字段 400 不访问仓储。独立短事务在真实 `findOwnedPage` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:read-own`；撤权或身份改变 403 且不返回行，依赖错误 503。无新路由/DDL/字段。本项不改订单详情/取消路径语义。

新8unit、工作区全量2607unit/270类与1相关IT首轮全过00:26/14:57:12与00:17/14:56:35。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后列表200。终态 userId 997981、listed 1、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.179 顾客订单创建写后的当前授权

既有 POST `/orders` 保留本人下单且不是删除授权。Idempotency-Key 先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insertOrder` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:create`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空用户或空地址后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改订单列表/详情/取消路径语义。

新10unit、工作区全量2599unit/269类与1相关IT首轮全过00:27/14:51:11与00:16/14:50:22。新行程13HTTP=2登录+11应用；写后独立撤权403且订单回滚，恢复后创建201。终态 orderId 2117147278037065730、orderCount 1、writeAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/order-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.178 顾客结账预览的当前授权

既有 POST `/checkout-previews` 保留本人结账预览且不是删除授权。独立短事务在真实地址查找与 `findActiveCart` 后，再核同一 actor 当前 DB `CUSTOMER` + `order:create`；撤权或身份改变 403 且不保存预览，依赖错误 503。空地址后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改订单创建路径语义。

新10unit、工作区全量2589unit/268类与1相关IT首轮全过00:27/14:42:14与00:17/14:41:43。新行程13HTTP=2登录+11应用；读后独立撤权403，恢复后预览200且ready。终态 addressId 2117145094318800898、ready true、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/checkout-preview-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.177 顾客购物车删行写后的当前授权

既有 DELETE `/cart/items/{skuId}` 保留本人购物车行删除。独立短事务在真实 `deleteItem` 后，再核同一 actor 当前 DB `CUSTOMER` + `cart:manage-own`；撤权或身份改变 403 且同事务回滚，行仍存活，依赖错误 503。空用户或空行后再核，撤权 403 非 404。路径 ID 先解析，非法 ID 400。无新路由/DDL/字段。本项不改购物车读或加购/改数量路径语义。

新10unit、工作区全量2579unit/267类与1相关IT首轮全过00:26/14:36:22与00:17/14:35:52。新行程13HTTP=2登录+11应用；写后独立撤权403且行仍存活，恢复后删除200。终态 skuId 997951030、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/cart-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.176 顾客购物车改数量写后的当前授权

既有 PATCH `/cart/items/{skuId}` 保留本人购物车行更新且不是删除授权。独立短事务在真实 `updateItemQuantity`/`updateItemSelection` 后，再核同一 actor 当前 DB `CUSTOMER` + `cart:manage-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空用户或空行后再核，撤权 403 非 404。路径 ID 先解析，非法 ID 400。无新路由/DDL/字段。本项不改购物车读或加购/删行路径语义。

新10unit、工作区全量2569unit/266类与1相关IT首轮全过00:26/14:33:09与00:17/14:32:39。新行程14HTTP=2登录+12应用；写后独立撤权403且数量回滚，恢复后更新200。终态 skuId 997941030、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/cart-update-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.175 顾客购物车加购写后的当前授权

既有 POST `/cart/items` 保留本人加购且不是删除授权。独立短事务在真实 `createItem`/`updateItemQuantity` 后，再核同一 actor 当前 DB `CUSTOMER` + `cart:manage-own`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空用户或空 SKU 后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改购物车读或其它写路径语义。

新10unit、工作区全量2559unit/265类与1相关IT首轮全过00:30/14:28:45与00:15/14:28:12。新行程11HTTP=2登录+9应用；写后独立撤权403且行回滚，恢复后加购201。终态 skuId 997931030、listedAfterCreate 1、writeAfterRevocation true，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/cart-add-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.174 顾客购物车读的当前授权

既有 GET `/cart` 保留本人购物车读取且不是删除授权。独立短事务在真实 `findActiveCart` 后，再核同一 actor 当前 DB `CUSTOMER` + `cart:manage-own`；撤权或身份改变 403 且不返回购物车，依赖错误 503。无新路由/DDL/字段。本项不改购物车写路径语义。

新7unit、工作区全量2549unit/264类与1相关IT首轮全过00:37/14:21:23与00:23/14:20:38。新行程10HTTP=2登录+8应用；读后独立撤权403，恢复后读取200。终态 userId 997921、listed 0、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/cart-read-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.173 顾客资料更新写后的当前授权

既有 PATCH `/users/me` 保留本人资料更新且不是删除授权。昵称先规范化，非法字段 400 不访问仓储。独立短事务在真实 `updateNickname` 后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空资料或版本冲突后再核，撤权 403 非 404/409。无新路由/DDL/字段。本项不改购物车路径语义。

新10unit、工作区全量2542unit/263类与1相关IT首轮全过00:32/14:16:34与00:30/14:15:52。新行程11HTTP=2登录+9应用；写后独立撤权403且昵称回滚，恢复后更新200。终态 userId 997911、nickname Updated profile、writeAfterRevocation true，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-profile-update-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.172 顾客资料读的当前授权

既有 GET `/users/me` 保留本人资料读取且不是删除授权。独立短事务在真实 `findActiveById` 后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且不返回资料，依赖错误 503。空资料后再核，撤权 403 非 404。无新路由/DDL/字段。本项不改资料写或购物车路径语义。

新8unit、工作区全量2532unit/262类与1相关IT首轮全过00:41/14:12:31与00:21/14:11:39。新行程10HTTP=2登录+8应用；读后独立撤权403，恢复后读取200。终态 userId 997901、nickname Synthetic profile、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-profile-read-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.171 顾客地址删除写后的当前授权

既有 DELETE `/users/me/addresses/{addressId}` 保留本人地址软删除。独立短事务在真实 `softDelete` 后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且同事务回滚，行仍存活，依赖错误 503。空用户或空地址后再核，撤权 403 非 404。路径 ID 先解析，非法 ID 400。无新路由/DDL/字段。本项不改资料/购物车路径语义。

新10unit、工作区全量2524unit/261类与1相关IT首轮全过00:33/14:07:45与00:22/14:07:02。新行程12HTTP=2登录+10应用；写后独立撤权403且行仍存活，恢复后删除204。终态 addressId 2117136377363927042、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-address-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.170 顾客地址默认写后的当前授权

既有 PATCH `/users/me/addresses/{addressId}/default` 保留本人地址默认切换且不是删除授权。独立短事务在真实 `makeDefault` 后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空用户或空地址后再核，撤权 403 非 404。路径 ID 先解析，非法 ID 400。无新路由/DDL/字段。本项不改删除或资料/购物车路径语义。

新10unit、工作区全量2514unit/260类与1相关IT首轮全过00:23/14:03:16与00:16/14:02:37。新行程13HTTP=2登录+11应用；写后独立撤权403且默认回滚，恢复后设默认200。终态 addressId 2117135266741600257、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-address-default-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.169 顾客地址更新写后的当前授权

既有 PATCH `/users/me/addresses/{addressId}` 保留本人地址更新且不是删除授权。独立短事务在真实更新后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且同事务回滚，依赖错误 503。空用户或空地址后再核，撤权 403 非 404。路径 ID 先解析，非法 ID 400。无新路由/DDL/字段。本项不改默认/删除或资料/购物车路径语义。

新10unit、工作区全量2504unit/259类与1相关IT首轮全过00:34/13:42:27与00:21/13:41:26。新行程14HTTP=2登录+12应用；写后独立撤权403且标签回滚，恢复后更新200。终态 addressId 2117129935835734018、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-address-update-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.168 顾客地址创建写后的当前授权

既有 POST `/users/me/addresses` 保留本人地址创建且不是删除授权。独立短事务在真实插入后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且同事务回滚，依赖错误 503。无新路由/DDL/字段。本项不改更新/默认/删除或资料/购物车路径语义。

新8unit、工作区全量2494unit/258类与1相关IT首轮全过00:24/13:20:12与00:13/13:19:28。新行程11HTTP=2登录+9应用；写后独立撤权403且行回滚，恢复后创建201。终态 addressId 2117124411400437762、listedAfterCreate 1、writeAfterRevocation true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-address-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.167 顾客地址列表读的当前授权

既有 GET `/users/me/addresses` 保留本人地址列表且不是删除授权。独立短事务在真实 `findActiveByOwner` 后，再核同一 actor 当前 DB `CUSTOMER`；撤权或身份改变 403 且不返回行，依赖错误 503。无新路由/DDL/字段。本项不改地址写或资料/购物车路径语义。

新7unit、工作区全量2486unit/257类与1相关IT首轮全过00:24/13:16:10与00:13/13:15:37。新行程11HTTP=2登录+9应用；列表后独立撤权403，恢复后列表200。终态 addressId 2117123439114657794、listed 1、readAfterRevocation true，模型0。6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-address-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.166 模型预算快照读的当前授权

既有 GET `/admin/platform/model-budget` 保留模型预算计数快照且不是删除授权。独立短事务在真实 Redis `snapshot` 后，再核同一 actor 当前 DB `config:manage`；撤权或身份改变 403 且不返回计数，依赖错误 503。无新路由/DDL/字段。本项不改预算限额发布或其它平台配置写路径语义。

新7unit、工作区全量2479unit/256类与1相关IT修齐后全过00:31/13:08:56与00:16/11:20:15。新行程10HTTP=2登录+8应用；快照后独立撤权403，恢复后快照200。终态 chatLimit 2、embeddingLimit 3、readAfterRevocation true，模型0。7自有Java2生产5测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/model-budget-snapshot-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.165 用户角色替换缺失的当前授权

既有 PUT `/admin/users/{userId}/roles` 保留用户角色替换且不是删除授权。独立短事务在真实 `lockUser` 为空后，再核同一 actor 当前 DB `rbac:manage`；撤权或身份改变 403 非 404，仍授权的缺失用户 404。无新路由/DDL/字段。本项不改角色矩阵种子或其它管理写路径语义。

新8unit、工作区全量2472unit/255类与1相关IT修齐后全过00:26/11:15:16与00:12/11:14:41。新行程12HTTP=2登录+10应用；缺失用户后独立撤权403，恢复后缺失404、目标替换200。终态 missingUserId 997831004、targetUserId 997833、authorizedMissing NOT_FOUND，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/user-role-replace-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.164 Mock 物流事件缺失的当前授权

既有 POST `/admin/fulfillment/shipments/{shipmentId}/mock-events` 保留 mock 物流事件且不是删除授权。独立短事务在真实 `findShipment` 为空后，再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 非 404，仍授权的缺失运单 404。无新路由/DDL/字段。本项不改商城运单事件或发货/认领路径语义。

新7unit、工作区全量2464unit/254类与1相关IT首轮全过00:33/10:18:45与00:20/10:18:08。新行程11HTTP=2登录+9应用；缺失运单后独立撤权403，恢复后快照404。终态 shipmentId 997821004、source MOCK_LOGISTICS、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/mock-shipment-event-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.163 类目启用缺失祖先的当前授权

既有 PATCH `/admin/categories/{categoryId}/status` 保留类目启停且不是删除授权。独立短事务在启用路径真实祖先 `findForUpdate` 为空后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 非 404，仍授权的缺失祖先 404。无新路由/DDL/字段。本项不改创建/更新/软删除或品牌写路径语义。

新7unit、工作区全量2457unit/253类与1相关IT首轮全过00:34/10:13:59与00:18/10:13:19。新行程11HTTP=2登录+9应用；缺失祖先后独立撤权403且子类目仍DISABLED，恢复后快照200。终态 categoryId 997811002、parentId 997811001、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-enable-missing-ancestor-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.162 类目写后缺失详情的当前授权

既有 POST `/admin/categories` 保留类目创建且不是删除授权。独立短事务在真实 `findManagedById` 为空后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 非 404 并回滚插入，仍授权的缺失详情 404。无新路由/DDL/字段。本项不改更新/启停/软删除或品牌写路径语义。

新7unit、工作区全量2450unit/252类与1相关IT首轮全过00:34/10:09:08与00:20/10:08:29。新行程11HTTP=2登录+9应用；缺失详情后独立撤权403且行回滚，恢复后快照201。终态 code CAT_DETAIL_AUTH、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-write-missing-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.161 品牌写后缺失详情的当前授权

既有 POST `/admin/brands` 保留品牌创建且不是删除授权。独立短事务在真实 `findManagedById` 为空后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 非 404 并回滚插入，仍授权的缺失详情 404。无新路由/DDL/字段。本项不改更新/启停/软删除或类目写路径语义。

新7unit、工作区全量2443unit/251类与1相关IT首轮全过00:35/10:02:41与00:19/10:02:01。新行程11HTTP=2登录+9应用；缺失详情后独立撤权403且行回滚，恢复后快照201。终态 code BRAND_DETAIL_AUTH、writeAfterRevocation true，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-write-missing-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.160 履约认领缺失订单的当前授权

既有 POST `/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim` 保留商场认领且不是删除授权。独立短事务在真实 `lockOrder` 为空后，再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 非 404，仍授权的缺失订单 404。无新路由/DDL/字段。本项不改发货、发货事件或 mock 物流写路径语义。

新7unit、工作区全量2436unit/250类与1相关IT首轮全过00:35/09:56:54与00:19/09:56:09。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 orderId 997781004、warehouseId 997781003、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/fulfillment-claim-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.159 履约发货缺失查找的当前授权

既有 POST `/admin/fulfillment/shipments/{shipmentId}/ship` 保留商场发货且不是删除授权。独立短事务在真实 `findShipment` 为空后，再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 非 404，仍授权的缺失发货单 404。无新路由/DDL/字段。本项不改认领、发货事件或 mock 物流写路径语义。

新7unit、工作区全量2429unit/249类与1相关IT首轮全过00:35/09:51:31与00:20/09:50:51。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 shipmentId 997771004、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/fulfillment-shipment-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.158 发货事件缺失查找的当前授权

既有 POST `/admin/fulfillment/shipments/{shipmentId}/events` 保留商场发货事件且不是删除授权。独立短事务在真实 `findShipment` 为空后，再核同一 actor 当前 DB `fulfillment:manage`；撤权或身份改变 403 非 404，仍授权的缺失发货单 404。无新路由/DDL/字段。本项不改认领、发货或 mock 物流写路径语义。

新7unit、工作区全量2422unit/248类与1相关IT首轮全过00:34/09:45:54与00:19/09:45:16。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 shipmentId 997761004、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/shipment-event-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.157 库存调整缺失查找的当前授权

既有 POST `/admin/inventory/{inventoryId}/adjustments` 保留库存调整且不是删除授权。独立短事务在真实 `lockAccessibleInventory` 为空后，再核同一 actor 当前 DB `inventory:manage`；撤权或身份改变 403 非 404，仍授权的缺失余额 404。无新路由/DDL/字段。本项不改仓库列表、库存列表或台账读。

新7unit、工作区全量2415unit/247类与1相关IT首轮全过00:35/09:41:50与00:21/09:41:08。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 inventoryId 997751004、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/inventory-adjustment-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.156 库存台账缺失查找的当前授权

既有 GET `/admin/inventory/{inventoryId}/logs` 保留库存台账读取且不是删除授权。独立只读短事务在真实 `canReadInventory` 为空后，再核同一 actor 当前 DB `inventory:manage`；撤权或身份改变 403 非 404，仍授权的缺失余额 404。无新路由/DDL/字段。本项不改仓库列表、库存列表或调整写。

新7unit、工作区全量2408unit/246类与1相关IT首轮全过00:38/09:37:35与00:20/09:36:49。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 inventoryId 997741004、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/inventory-ledger-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.155 知识文件受理解析先于授权

既有 POST `/admin/knowledge/sources/{sourceId}/versions` 保留知识文件受理且不是删除/发布授权。非法 sourceId 与文件先规范化，再查当前 DB `knowledge:manage`；非法 ID 400、非法文件 422 且不调用 `currentManagerRole`。无新路由/DDL/字段。本项不改缺失来源窗口或存储 PUT。

新7unit、工作区全量2408unit/246类与1相关IT首轮全过00:35/09:31:04与15:24/07:03:28。新行程11HTTP=2登录+9应用；非法文件在授权前422，恢复后仍422。终态 sourceId 997731100、authorizedInvalidFile BUSINESS_RULE_VIOLATION，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/knowledge-upload-parse-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.154 本人失败媒体恢复缺失查找的当前授权

既有 POST `/admin/files/{fileId}/recovery` 保留本人失败媒体恢复且不是删除授权。独立短事务在真实 `findOwnedKey` 为空后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 非 404，仍授权的缺失文件 404。无新路由/DDL/字段。本项不改列表发现或存储 DELETE。

新2unit、工作区全量2394unit/244类与1相关IT首轮全过00:37/05:19:54与00:19/05:18:54。新行程11HTTP=2登录+9应用；缺失查找后独立撤权403，恢复后快照404。终态 fileId 997721004、authorizedMissing NOT_FOUND，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/owned-failed-media-recovery-missing-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.153 商品媒体内容读后的当前授权

既有 GET `/admin/files/{fileId}/content` 保留管理端商品媒体内容跳转且不是删除授权。独立只读短事务在真实 `findManagedProductMedia` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不返回 Location，缺失文件撤权时 403 非 404，读取依赖错误 503。无新路由/DDL/字段。本项不改上传或媒体关联写。

新7unit、工作区全量2392unit/244类与1相关IT首轮全过00:34/05:14:56与00:15/05:14:16。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照307。终态 fileId 997711004、redirected true，模型0。5自有Java1生产3测1控制器/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-content-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.152 商品媒体上传写后的当前授权

既有 POST `/admin/files/product-media` 保留商品媒体上传且不是删除授权。独立短事务在真实 `insertUploading` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不留下 ACTIVE 行，依赖错误 503。文件名非法 422。无新路由/DDL/字段。本项不改内容读取或媒体关联写。

新7unit、工作区全量2385unit/243类与1相关IT次轮全过00:49/04:51:27与00:15/04:52:16。新行程11HTTP=2登录+9应用；写后独立撤权403且 ACTIVE 仍0，恢复后快照201。终态 originalName cover.png、status ACTIVE，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-upload-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.151 类目列表读后的当前授权

既有 GET `/admin/categories` 保留类目管理列表且不是删除授权。独立只读短事务在真实 `findAllManaged` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不返回行，读取依赖错误 503。无新路由/DDL/字段。本项不改创建/更新/启停/软删除或文件上传。

新7unit、工作区全量2378unit/243类与1相关IT首轮全过00:36/04:38:27与00:20/04:37:37。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 code CAT_LIST_AUTH、listed 1，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.150 品牌列表读后的当前授权

既有 GET `/admin/brands` 保留品牌管理列表且不是删除授权。独立只读短事务在真实 `findAllManaged` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不返回行，读取依赖错误 503。无新路由/DDL/字段。本项不改创建/更新/启停/软删除或类目/文件上传。

新7unit、工作区全量2371unit/242类与1相关IT首轮全过00:36/04:33:49与00:20/04:32:58。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 code BRAND_LIST_AUTH、listed 1，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/brand-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.149 类目属性列表读后的当前授权

既有 GET `/admin/categories/{categoryId}/attributes` 保留类目属性绑定列表且不是删除授权。类目 ID 先规范化，非法 ID 400 不访问仓储。独立只读短事务在真实查找完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不返回行，读取依赖错误 503。缺失类目撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/属性字典/文件上传。

新7unit、工作区全量2364unit/241类与1相关IT次轮全过00:34/04:29:22与00:20/04:28:31。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 categoryId 997671001、attributeId 997671004，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-attribute-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.148 属性列表读后的当前授权

既有 GET `/admin/attributes` 保留属性管理列表且不是删除授权。独立只读短事务在真实 `findAllManaged` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且不返回行，读取依赖错误 503。无新路由/DDL/字段。本项不改创建/类目属性/文件上传。

新7unit、工作区全量2357unit/240类与1相关IT首轮全过00:38/04:24:19与00:20/04:23:24。新行程11HTTP=2登录+9应用；读后独立撤权403，恢复后快照200。终态 code ATTR_LIST_AUTH、listed 1，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/attribute-list-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.147 类目属性创建写后的当前授权

既有 POST `/admin/categories/{categoryId}/attributes` 保留类目属性绑定创建且不是删除授权。类目 ID、属性 ID 与排序先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insertBinding` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。缺失类目/属性撤权时 403 非 404。绑定冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改列表/属性字典/文件上传。

新7unit、工作区全量2350unit/239类与1相关IT首轮全过00:35/04:19:52与00:20/04:19:00。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201。终态 categoryId 997651001、attributeId 997651004，模型0。6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-attribute-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.146 属性创建写后的当前授权

既有 POST `/admin/attributes` 保留属性创建且不是删除授权。编码、名称、值类型、单位与选项先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。编码冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改列表/类目属性/文件上传。

新7unit、工作区全量2343unit/238类与1相关IT首轮全过00:37/04:14:52与00:21/04:13:47。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201。终态 attributeId 2116987076432162817、code ATTR_CREATE_AUTH、enabled true，模型0。6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/attribute-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.145 商品媒体删除写后的当前授权

既有 DELETE `/admin/products/{productId}/media/{fileId}` 保留商品媒体关联删除，不删除文件对象。版本先规范化，非法版本 400 不访问仓储。独立短事务在真实 `delete` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，关联仍存活。缺失商品/关联撤权时 403 非 404。在售商品撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/替换。

新7unit、工作区全量2336unit/237类与1相关IT首轮全过00:36/04:08:36与00:22/04:07:38。新行程11HTTP=2登录+9应用；写后独立撤权403且关联仍存活，恢复后204。终态 productId 997631001、fileId 997631004、deleted true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.144 商品媒体替换写后的当前授权

既有 PUT `/admin/products/{productId}/media/{fileId}` 保留商品媒体替换且不是删除授权。媒体类型、主图约束、排序与说明先规范化，非法字段 400 不访问仓储。独立短事务在真实 `update` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失商品/关联/文件撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/删除。

新7unit、工作区全量2329unit/237类与1相关IT首轮全过00:35/04:04:48与00:20/04:03:55。新行程11HTTP=2登录+9应用；写后独立撤权403且说明仍为原值，恢复后快照200。终态 productId 997621001、fileId 997621004、altText Replaced alt，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-replace-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.143 商品媒体创建写后的当前授权

既有 POST `/admin/products/{productId}/media` 保留商品媒体创建且不是删除授权。媒体类型、主图约束、排序与说明先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。缺失商品/文件撤权时 403 非 404。已关联撤权时 403 非 409。无新路由/DDL/字段。本项不改替换/删除。

新7unit、工作区全量2322unit/237类与1相关IT首轮全过00:38/04:01:16与00:20/04:00:18。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201。终态 productId 997611001、fileId 997611004，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-media-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.142 SKU 软删除写后的当前授权

既有 DELETE `/admin/products/{productId}/skus/{skuId}` 保留 SKU 软删除。版本先规范化，非法版本 400 不访问仓储。独立短事务在真实 `softDelete` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，行仍存活。缺失商品/SKU 撤权时 403 非 404。仍启用或仍有订单引用撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/替换或媒体写。

新7unit、工作区全量2315unit/236类与1相关IT首轮全过00:57/03:55:31与00:31/03:54:10。新行程11HTTP=2登录+9应用；写后独立撤权403且行仍存活，恢复后204。终态 productId 997601001、skuId 997601002、deleted true，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-sku-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.141 SKU 替换写后的当前授权

既有 PUT `/admin/products/{productId}/skus/{skuId}` 保留 SKU 替换且不是删除授权。编码、条码、价格、重量与排序先规范化，非法字段 400 不访问仓储。独立短事务在真实 `update` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失商品/SKU 撤权时 403 非 404。编码冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改创建/删除或媒体写。

新7unit、工作区全量2308unit/236类与1相关IT首轮全过00:71/03:50:28与00:21/03:48:17。新行程11HTTP=2登录+9应用；写后独立撤权403且编码仍为原值，恢复后快照200。终态 productId 997591001、skuId 997591002、skuCode SKU_REPLACE_AUTH，模型0。4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-sku-replace-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.140 SKU 创建写后的当前授权

既有 POST `/admin/products/{productId}/skus` 保留 SKU 创建且不是删除授权。编码、条码、价格、重量与排序先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。缺失商品撤权时 403 非 404。编码冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改替换/删除或媒体写。

新7unit、工作区全量2301unit/236类与1相关IT首轮全过00:35/03:12:09与00:21/03:10:48。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201。终态 productId 997581001、skuCode SKU_CREATE_AUTH，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-sku-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.139 商品创建编号冲突的当前授权

既有 POST `/admin/products` 在编号已存在或插入撞键时，先核同一 actor 当前 DB `catalog:manage`；撤权 403 非 409 且不插入，仍授权的冲突 409。无新路由/DDL/字段。本项不改 SKU/媒体写。

新7unit、工作区全量2294unit/235类与1相关IT首轮全过00:34/02:58:26与00:21/02:57:45。新行程11HTTP=2登录+9应用；冲突后独立撤权403且计数仍1，恢复后快照409。终态 productId 997571001、productNo PRODUCT-DUP-AUTH，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-create-duplicate-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.138 商品写后缺失详情的当前授权

既有 POST `/admin/products` 与 PATCH `/admin/products/{productId}` 在真实写入后读取详情。空详情先核同一 actor 当前 DB `catalog:manage`；撤权 403 非 404 且同事务回滚，仍授权的缺失 404，查找失败 503。无新路由/DDL/字段。本项不改 SKU/媒体详情或编码冲突窗口。

新7unit、工作区全量2287unit/235类与1相关IT首轮全过00:34/02:53:07与00:20/02:52:20。新行程11HTTP=2登录+9应用；缺失详情后独立撤权403且计数仍0，恢复后快照201 DRAFT。终态 productId 2116966588574113793 DRAFT，模型0。3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/product-write-missing-detail-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.137 类目软删除写后的当前授权

既有 DELETE `/admin/categories/{categoryId}` 保留类目软删除。版本先规范化，非法版本 400 不访问仓储。独立短事务在真实 `softDelete` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，行仍存活。缺失类目撤权时 403 非 404。仍启用或仍有子类目/商品引用撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/更新/启停。

新7unit、工作区全量2280unit/235类与1相关IT首轮全过00:34/02:47:48与00:20/02:46:57。新行程11HTTP=2登录+9应用；写后独立撤权403且行仍存活，恢复后204。终态 categoryId 997551001、deleted true、version 2，模型0。5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-delete-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.136 类目启停写后的当前授权

既有 PATCH `/admin/categories/{categoryId}/status` 保留类目启停且不是删除授权。版本先规范化，非法字段 400 不访问仓储。独立短事务在真实 `updateStatus` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失类目撤权时 403 非 404。仍有启用子孙撤权时 403 非 422。无新路由/DDL/字段。本项不改创建/更新/软删除。

新7unit、工作区全量2273unit/235类与1相关IT首轮全过00:35/02:43:34与00:20/02:42:43。新行程11HTTP=2登录+9应用；写后独立撤权403且状态仍为ENABLED，恢复后快照200 DISABLED。终态 categoryId 997541001、enabled false、version 2，模型0。6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-status-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.135 类目创建写后的当前授权

既有 POST `/admin/categories` 保留类目创建且不是删除/启停授权。编码与文案先规范化，非法字段 400 不访问仓储。独立短事务在真实 `insert` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回新建快照。缺失父类目撤权时 403 非 404。编码冲突撤权时 403 非 409。无新路由/DDL/字段。本项不改更新/启停/软删除。

新7unit、工作区全量2266unit/235类与1相关IT首轮全过00:42/02:38:22与00:20/02:37:00。新行程11HTTP=2登录+9应用；写后独立撤权403且计数仍0，恢复后快照201 DISABLED。终态 categoryId 2116962727746666498、code CAT_CREATE_AUTH、enabled false，模型0。6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-create-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。

### 7.134 类目更新写后的当前授权

既有 PATCH `/admin/categories/{categoryId}` 保留类目更新且不是删除/启停授权。指定字段先规范化，非法字段 400 不访问仓储。独立短事务在真实 `update` 完成后，再核同一 actor 当前 DB `catalog:manage`；撤权或身份改变 403 且同事务回滚，写入依赖错误 503，不返回改后快照。缺失类目/父类目撤权时 403 非 404。无新路由/DDL/字段。本项不改创建/启停/软删除。

新7unit、工作区全量2259unit/235类与1相关IT首轮全过00:33/02:32:32与00:20/02:31:54。新行程11HTTP=2登录+9应用；写后独立撤权403且名称仍为原值，恢复后快照200。终态 categoryId 997521001、name Updated category、version 2，模型0。7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全/Embedding不变。见day65/category-update-final-authority契约/证据/当日报告；其它已放行独立窗口、UI/质量容量/多实例/系统Gate待，无新DDL或既有库操作。
