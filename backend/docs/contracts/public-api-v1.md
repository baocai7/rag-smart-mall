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

超时任务按 `created_at <= now - pendingPaymentTimeout` 选择
`PENDING_PAYMENT` 订单，默认超时时间为 30 分钟。任务逐单锁定订单后再次校验状态和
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
  "errorMessage": "Unable to parse document",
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

`/api/v1/admin/catalog/index-jobs` 需要 Bearer JWT 和 `index-job:manage` 权限，供 B05 索引同步页使用。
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

重试门禁：任务必须为 `FAILED`，关联 Outbox 为 `DEAD`，且 `retryCount < maxRetry`；成功后任务与 Outbox 同事务进入 `RETRY_WAIT`。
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
