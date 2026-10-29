# B14 客服只读咨询队列：当前数据库授权与返回前复核

2026-10-29。本切片只补齐 P0 B14 既有只读咨询队列的当前授权。入口仍为 `GET /api/v1/admin/cs/conversations`，原分页、筛选、结构化事实与脱敏投影见 `support-queue-contract.md`。历史契约及其历史验证结果保持原记录；本文说明本轮新增行为和并发保证的边界。

## 本轮三份生产源码

| 源码 | 本轮行为 |
| --- | --- |
| `support/domain/SupportConversationRepository.java` | 增加 `canReadCurrent(long userId)` 当前数据库授权端口；保留原 `findPage` 查询端口。 |
| `support/infrastructure/JdbcSupportConversationRepository.java` | 通过账户、当前角色关系、ACTIVE 角色及实际权限关系查询是否有 `cs-conversation:read`；原队列 SQL 保持。 |
| `support/application/SupportConversationQueryService.java` | 完成参数解析和校验后固定当前 actor，查询前及真实 page 取得后分别授权；声明只读 READ_COMMITTED、五秒事务。 |

Controller 原 `hasAuthority('cs-conversation:read')` 方法门禁继续执行；没有新增固定角色名称判断、URL、数据库迁移或默认权限授予。原 Redis RBAC 门禁不能替代服务中的当前数据库判断。

## 当前授权条件

`canReadCurrent` 只在下列条件同时存在时返回允许：

1. `sys_user.id` 等于本次 actor，账户为 `ACTIVE` 且 `deleted_at IS NULL`。
2. 当前 `sys_user_role` 存在关联角色，该 `sys_role.status='ACTIVE'`。
3. 该角色通过当前 `sys_role_permission` 关联到实际 `sys_permission.permission_code='cs-conversation:read'`。

任意一个符合条件的角色即可授予权限，允许明确授权的自定义角色。`CUSTOMER_SERVICE`、`PLATFORM_ADMIN` 只是已有默认授权角色，不是本轮附加的必要角色，也不是绕过权限关系的特权。角色名还在、但当前账户失效、角色禁用、关系撤回或实际权限码不再匹配时，旧 JWT / Redis 中的授权不能令业务查询成功。

服务通过 `CurrentPrincipalProvider` 读取一次有效且 `userId>0` 的身份，随后前后两次调用都使用同一个 actor ID；不会在第二次检查时改用另一个身份为先前取得的 page 授权。没有有效当前身份时为 401 / `ERR-004`。

## 参数校验、查询与最终授权顺序

服务体内先保留原参数解析和校验：日期范围、意图、满意度、三态布尔筛选、会话状态及分页边界。参数合法后才读取当前 actor、调用第一次 `canReadCurrent`。无效参数仍按原规则返回 400，不进入这两次业务授权及 page 查询；Controller 及安全过滤链仍先执行各自门禁。

第一次授权通过后调用原 `repository.findPage(query)`。真实 page 返回后，再对同一 actor 调用第二次 `canReadCurrent`；第二次通过才向 Controller 返回 page。Controller 随后按原方式映射限定字段和 `maskedSummary`，构造原 ApiResponse 与 `Cache-Control: no-store` 响应。

因此，账户或授权变化已在独立事务中提交、并被末次数据库查询观察到时，即使真实队列查询已经取得会话，也整次返回 403 / `ERR-003`，不返回这些 item 或其他成功 data。此行为不通过空列表伪装撤权，也不使用缓存继续返回已经取得的数据。

## 保留的队列事实和隐私边界

本轮没有更改原 SQL 的会话可见性：软删除、`DELETED` 状态及已过期会话继续排除；只选最近一次未软删除的 assistant 消息，trace 必须同时匹配 session、assistant message 和 trace ID。没有关联事实时继续保留 UNKNOWN / UNRATED / 可空布尔值，不回退复用旧回答事实，也不把未知值视为 false。

时间、意图、满意度、知识命中、工具失败、会话状态、页码和页大小的过滤语义，以及 `last_message_at DESC, session.id DESC` 排序保持。工具失败继续依据 MCP 错误前缀或工具调用审计；原计数和分页绑定参数保持。

业务查询仍只读取结构化观测字段，不读取标题、消息正文、用户 ID、guest key/hash、反馈原文、工具参数/结果或错误文本。摘要仍由限定的意图、状态、满意度类别拼接，不从原文截取。新增授权 SQL 读取账户 ID、状态、软删除标志、角色及权限关系，不把它们加入成功响应。

## 数据库异常与响应

两次 `canReadCurrent` 内的 `DataAccessException` 固定转换为 `DEPENDENCY_UNAVAILABLE`：HTTP 503 / `ERR-009`，固定消息 `Conversation queue authorization is temporarily unavailable.`。响应沿用全局 `Retry-After: 1` 与 `Cache-Control: no-store`，不会包含驱动诊断、SQL、连接信息，也不会回退 Redis。

当前授权查询返回 false 为 403 / `ERR-003`，与依赖失败区分。授权检查没有包裹整个 `findPage`；业务查询自身异常、事务创建失败或其他事务异常继续由原全局处理器分类。现有数据源连接/资源故障及可识别断连按原 503 契约处理，不能由本轮实现推出所有 SQL 或事务异常都固定为 503。

## 事务及并发窗口

`list` 声明 `@Transactional(readOnly=true, isolation=READ_COMMITTED, timeout=5)`。在代理开启的新事务中，各条 SQL 按 READ_COMMITTED 读取各自语句可见的已提交事实；真实查询结束后提交的撤权可在末次检查中被观察。五秒是事务超时配置，不是整个 HTTP 请求的绝对墙钟期限，也不是取消所有外围工作的保证。

传播方式仍为默认 REQUIRED。存在外层事务时服务加入该事务，实际隔离级别、超时和提交时点可能由外层决定；不能保证被任意外层 REPEATABLE_READ 事务调用时仍观察相同撤权时序。

count、items、前后授权是多条独立语句，没有对业务行或授权关系建立共同锁。并发会话变化时 total 与 items 可对应不同语句时点；本轮不提供整个分页的一致性快照。第二次授权检查之后，服务返回、Controller 映射、序列化及网络发送之间仍有窗口；检查之后发生的撤权不保证拦住在途响应，已经返回的数据也不能撤回。

## 验证状态与范围

本轮49项定向检查通过：26unit（新23/旧3）、启动18、架构5，命令17.509秒。HTTP源码编译2.092秒通过。首次IT因Docker socket目标不存在，在容器/应用启动前发生1个环境错误，应用HTTP0；经批准启动已安装Docker Desktop并只读确认服务就绪后，同一源码重试1项IT通过，20.500秒，2026-10-29 19:30:05结束。没有重跑49定向，也不将两次尝试计作两项不同IT。

实际最终HTTP44观察（5登录/39 GET），包含旧30回归与新增14：暖Redis同JWT的用户禁用、软删、角色禁用、角色关系/权限码撤回均403并恢复；显式自定义角色959101/用户959001仅授csread仍登录读取成功；spy真实findPage查出5条后，另一autoCommit连接提交撤权，最后403不带会话内容并恢复。原池满503及恢复保留。最终8存储会话/5可见、cs_ticket0；合成MCP/trace/反馈行只为读取观测夹具，不是实际工具或模型执行。

证据索引`evidence/support-queue-authority-validation-20261029.json`。独立Git ef32ae7普通基线（V1–V21）及前阶段自有依赖、本轮代码，unit1030/HTTP1031输入，前后无漂移，6份本轮main/测试匹配。并行V22/知识/安全/UI代码未并入，不宣称当前共享根全量或并行迁移验证。

隔离测试禁拉取镜像，关闭无关 worker、重建、清理、MinIO 与正式模型 provider；使用合成身份、会话及缓存。观察文件通过 `@AfterEach` 以 CREATE_NEW 写入，只记录脱敏请求状态、事实与 completed 标志，失败不会因正常测试体未到末尾而漏存既有观察。容器启停及清理、合成数据库/缓存写入和本机 HTTP 属于独立获批运行范围。

本切片不创建、接管、回复或关闭工单；P0 B14 只读队列完成状态不等同 B15 接管或 P1 能力完成。也不替代前端接入、真实数据、正式 provider、真实容量、费用、多实例或完整系统 Gate 验收。
