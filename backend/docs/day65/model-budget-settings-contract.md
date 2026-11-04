# B21 每日模型调用上限版本发布

状态：2026-10-26已实现并通过专项验证。这里只管理每日模型HTTP尝试次数，不是金额预算，也不代表B21全部系统参数完成。

## 接口与权限

`GET /api/v1/admin/platform/model-call-budget-settings`无查询参数，返回effective（version/source/limits/effectiveAt）、deploymentDefaults和最多20条已发布历史（version/status/limits/effectiveAt），版本倒序。无ACTIVE文档时version=0/source=DEPLOYMENT_DEFAULT；有则DATABASE_ACTIVE。没有初始化写入、任意键查询、密文/原始JSON/创建人信息返回，成功no-store。

`POST`同路径，只接受严格JSON：

```json
{"confirmed":true,"expectedVersion":0,"chatCalls":200,"embeddingCalls":1000}
```

四个字段必须全部存在，无额外/重复字段、尾随值、浮点或字符串整数；confirmed只能布尔true，无查询参数。正文解析上限1024字符不是网络接收字节限制。expectedVersion为0..2147483646，两项上限为0..1000000整数，0阻止新尝试。返回新effective/no-store，过期版本或并发冲突409；参数400、匿名401、权限不足403、依赖/损坏文档503。

方法权限config:manage，GET/POST均重新查询当前数据库ACTIVE账户、PLATFORM_ADMIN角色及其config:manage授权，不因JWT声明或暖缓存扩权。请求不接受actor/role/configKey/URL/密钥。共享安全链只新增此精确路径GET和POST的authenticated四行；用户就具体补丁答“帮我决定，怎么安全怎么来，”，按最窄决定应用。`model-budget-settings-route-proposal.patch`为已批准应用的审阅材料，不是待批准；许可不扩大到其他路径或真实模型/数据库操作。

## 发布与生效

固定非敏感键`model.daily-call-budget`，复用sys_config及其每键ACTIVE唯一约束，无迁移。不选择value_cipher。READ_COMMITTED事务内校验当前expectedVersion、条件退役旧版本、创建递增ACTIVE版本、写SYS_CONFIG_UPDATE/MODEL_CALL_BUDGET_SETTINGS成功审计；任一步失败全部回滚。审计只写两项整数前后值，操作者服务器确定。历史仅ACTIVE/RETIRED，最多20；不开放草稿、任意配置发布或通用回滚API。

生产RedisModelCallBudget每次consume/snapshot通过共享端口重新读取限额；读取使用独立READ_COMMITTED事务，避免加入外层旧快照。仅无ACTIVE文档时回退部署默认值，数据库或文档损坏503，不装作默认/零。原Redis键、UTC日窗、计数、TTL、重试按尝试计数逻辑不变；发布不写Redis，不重置已用额度。降低上限后已用数可大于新上限。配置读取与Redis准入不是分布式事务，已读取旧限额或已发出的请求不回溯取消；每次新增数据库读取的容量尚未验收。

## 本次证据

首轮33定向通过（新增18、既有15）；新增运行时配置依赖后另做主应用启动/安全MockMvc18项通过，合计51不同检查分两轮，未重跑33或历史728。新ModelBudgetSettingsHttpIT首轮1/1、64应用HTTP含4登录，IT30.616秒/Maven35.427秒，21:22:21结束；主应用18项21:24:23结束。MockMvc不计入64真实HTTP。

真实MySQL/Redis验证默认→发布→旧计数保留、零Chat/Embedding及降低上限的生产内部consume门禁、并发一胜一409、审计拒写回滚退役及插入、暖JWT数据库权限夹具变化403、坏配置/满池/暂停Redis503与恢复。有24次成功API发布、24成功审计、1ACTIVE/23RETIRED、最近20条历史24..5；CHAT已用1/Embedding已用2不变、消息/trace/索引任务0。内部consume/snapshot不计模型HTTP，正式模型调用0。权限/配置故障为隔离SQL夹具，非生产权限API或所有即时撤权证明。

922普通输入来自21:15main快照、批准四行和新IT/helper、主应用测试及两份YAML的分阶段叠加；920声明Java/迁移/POM与3证据一次HASHES_MATCH，两资源及13自有Java匹配。不复制env/认证/前端或共用target。证据`evidence/model-budget-settings-{http,summary,build-inputs,manifest,freshness}-20261026.json`；JUnit/输入/许可范围已归档，临时日志hash仅说明归档时存在。

B21其余功能开关、超时、检索参数的持久发布和实际消费者仍未实现；前端SettingsSkeleton相应发布仍本地状态，本轮不改前端。费用、正式provider、容量/多实例、UI及系统Gate不由此验收。

## 2026-10-30 管理授权与快照更新

管理read现使用短READ_COMMITTED，在ACTIVE/history后重读ACTIVE并复核同actor当前权限；撤权403、ACTIVE变动409，不返回混合快照。publish在审计真实写入后最终复核，已提交撤权/末次依赖故障阻止成功并回滚旧退役/新版本/审计。运行时消费者、默认/额度/超时/入口语义、路由与严格JSON不变。新三参数合并场景34HTTP及原各自场景已回归；完整1483unit/4IT与边界见platform-settings-authority-contract.md及2026-10-30报告。历史证据按原时点保留，系统Gate仍NOT_EVALUATED。
