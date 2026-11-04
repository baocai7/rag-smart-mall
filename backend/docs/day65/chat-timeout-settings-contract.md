# B21 Chat HTTP 请求超时版本发布

2026-10-26实现并专项通过。参数是每次新Chat HTTP请求的`HttpRequest.timeout`，不是连接建立上限、整段SSE正文或整个导购流程期限；不管理Embedding超时或费用。

## 管理契约

`GET /api/v1/admin/platform/chat-timeout-settings`无query，返回effective（version/source/requestTimeout/effectiveAt）、deploymentDefaultTimeout、最近最多20条ACTIVE/RETIRED历史。Duration明确序列化为ISO-8601字符串，例如PT3S或PT1.5S；无ACTIVE时version0/DEPLOYMENT_DEFAULT，保留部署值原精度且不初始化写入。

`POST`同路径只接以下严格JSON，无query/未知/重复字段/尾随值/浮点/字符串整数，confirmed只能布尔true：

```json
{"confirmed":true,"expectedVersion":0,"requestTimeoutSeconds":3}
```

expectedVersion为0..2147483646，发布秒数3..60整数。512字符限制是解析校验，不是网络接收字节限制。方法config:manage加当前DB ACTIVE账户、PLATFORM_ADMIN及其config授权；匿名401、无权403、输入400、过期/并发版本409、依赖/损坏文档503，成功no-store。无任意配置键、地址、API key、密文或操作者输入/输出。

固定非敏感键`model.chat-request-timeout`，只查value_json等非密文字段。READ_COMMITTED事务内条件退役旧ACTIVE、创建递增新ACTIVE、写SYS_CONFIG_UPDATE/CHAT_REQUEST_TIMEOUT_SETTINGS审计；失败整体回滚。当前运行值读取使用独立READ_COMMITTED事务，避免外层旧快照；仅缺ACTIVE采用部署默认，坏文档/DB失败拒绝。历史读取上限20，本次实际核对3版本顺序，未将另一预算键的24版本测试移作该键边界验收。

## 消费者与授权边界

用户针对`chat-timeout-consumer-route-proposal.patch`明确答“允许这份限定补丁”。已仅在OpenAiCompatibleChatClient注入超时端口及构造请求时取当前值，保留旧构造器、连接建立限制、协议、重试、额度与流式读取逻辑；SecurityConfiguration只新增本路径GET/POST authenticated四行。该补丁已应用，不是待批准，也不扩大到其他受保护源码/路由或正式provider/现有DB操作。

每次新尝试构建独立请求；已构建/在途请求保留原超时。读取设置、额度准入、HTTP没有分布式事务；新增查库成本/容量未测。坏配置在额度消费和发送前拒绝，超时但已发出的尝试照常计入每日额度。部署connectTimeout仍由原ChatProperties决定。

## 实际验证

本机合成服务响应头固定延迟3.4秒：默认6秒成功3422ms；发布3秒后约3017ms变为类型化不可用；并发发布4/5秒赢家后同延迟成功3410ms。另一次SSE立即发头，正文延迟3.3秒，在请求超时3秒下仍3309ms完整DONE，实际证明这不是整段SSE读取期限。四次本机Chat HTTP与实际ChatUsed=4一致（包括超时那次）；Embedding0/正式模型0，直接适配器调用不冒充业务聊天HTTP。

新ChatTimeoutSettingsHttpIT首轮1/1、34应用HTTP含4登录通过，另4本机Chat HTTP分列。并发发布200/409、审计拒写回滚退役/插入、恢复、暖JWT权限夹具变化403、坏配置和满池503通过；最终3版本/3审计/1ACTIVE+2RETIRED，消息/trace/索引任务0。

定向48个不同用例分轮通过：首48中44通过，4个新消费测试因模拟地址非回环HTTP被既有HTTPS策略正确拒绝；仅改为被mock传输的HTTPS地址后补跑4通过，不改安全策略。新增19/既有29；保护文件应用后主应用启动/安全18另轮通过，共66不同检查。未重跑48/历史728，MockMvc不计真实HTTP。

934普通输入为保留21:24已通过依赖基线叠加本轮源码/受批准补丁及必要测试，两YAML另绑hash；932声明源码一次SOURCE_CHANGED仅并行B05的ProductIndexingService/ProductSearchIndexProvisioner，3证据匹配、13自有Java及2资源匹配。B05/V17及声明外新增文件未纳入，不能称当前根/全量/系统通过。证据`evidence/chat-timeout-settings-{http,summary,build-inputs,manifest,freshness}-20261026.json`；输出`/private/tmp/backend-chat-timeout-settings-20261026`，不复制env/认证/前端/共用target，日志hash仅表归档时存在。

本次直接调用适配器验证请求超时边界，不能据此认定整个RAG/SSE编排没有其他超时或取消机制；原有流式专项仍按其自身证据范围判断。功能开关、其他参数、UI、真实provider/资料、独立质量、容量/多实例及全角色验收仍独立待办；本轮不修改前端或自动提交/推送。

## 2026-10-30 管理授权与快照更新

管理read现使用短READ_COMMITTED，在ACTIVE/history后重读ACTIVE并复核同actor当前权限；撤权403、ACTIVE变动409，不返回混合快照。publish在审计真实写入后最终复核，已提交撤权/末次依赖故障阻止成功并回滚旧退役/新版本/审计。运行时消费者、默认/额度/超时/入口语义、路由与严格JSON不变。新三参数合并场景34HTTP及原各自场景已回归；完整1483unit/4IT与边界见platform-settings-authority-contract.md及2026-10-30报告。历史证据按原时点保留，系统Gate仍NOT_EVALUATED。
