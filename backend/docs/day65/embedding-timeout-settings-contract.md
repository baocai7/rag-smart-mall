# B21 Embedding请求超时：候选契约，待限定补丁批准

2026-10-27 13:51：独立管理/版本审计/运行时读取端口代码及候选消费者测试完成。共享Embedding客户端及新增精确安全匹配尚未应用；管理Controller或sys_config表存在不代表动态超时已生效。本轮没有实际环境HTTP或模型HTTP。

## 参数与权限

固定非敏感键 `model.embedding-request-timeout`，GET/POST `/api/v1/admin/platform/embedding-timeout-settings`。GET返有效version/source/ISO-8601 requestTimeout、部署默认和最多20条ACTIVE/RETIRED历史；无ACTIVE为版本0并精确保留部署Duration（包括毫秒），不强制改写成整数秒默认。

POST严格唯一JSON `confirmed=true`、`expectedVersion`、`requestTimeoutSeconds`（3..60整数），拒绝query/未知字段/重复键/尾随值/字符串或浮点数；512字符是解析上限而非网络体积上限。方法config:manage，服务同时复核当前DB ACTIVE账户、PLATFORM_ADMIN和config权限；不接受任意配置键、URL、密文或凭据。

READ_COMMITTED事务内条件退役旧ACTIVE、递增版本/插入和SYS_CONFIG_UPDATE/EMBEDDING_REQUEST_TIMEOUT_SETTINGS审计；旧版本/并发冲突409，坏文档或DB503，匿名401/无权403/无效400，成功no-store。历史坏值不静默忽略；仅无ACTIVE使用部署默认。

## 拟议消费者的准确边界

每次新Embedding HTTP尝试构造请求时，通过共享端口独立READ_COMMITTED读当前超时；读取失败在每日预算/发送前拒绝，且不被适配器当成传输故障重试。正常重试每次再读，沿用原重试次数及每日实际尝试预算。

补丁只注入该端口和替换HttpRequest.timeout，保留旧显式构造器、部署时connectTimeout、provider URL校验、模型/维度/批次、向量协议、配额及重试规则。已构建/在途请求保留自身超时，配置读/额度/HTTP非分布式事务；不是索引worker整项或整个重建任务的期限，也不是正式provider可用性保证。该超时设置不改变向量契约/索引代际。

需具体批准的保护补丁 `embedding-timeout-consumer-route-proposal.patch` 仅上述Embedding客户端接线及该管理GET/POST authenticated四行；此前Chat超时/AI入口授权不扩展到本补丁，现已提出一次具体批准问题。待答复时不重复询问、不应用保护文件或复用旧管理路径绕审批。

## 候选验证

73不同逻辑用例分轮通过：首轮70通过/3新消费测试Mockito嵌套设桩错误，先构造mock响应后仅补跑失败3通过，不重复已过70/不计76/不称首轮全绿。新服务11/参数4/消费者4共19；原Embedding适配器49/模块边界5共54。所有HTTP transport为mock，无正式网络请求。

新EmbeddingTimeoutSettingsHttpIT在候选独立快照编译成功（1.421秒，13:51:15结束），尚未执行；预备真实登录/DB权限/版本/审计回滚/并发/坏配置/满池，以及本机合成3.4秒响应在默认6秒/发布3秒/提高4或5秒的行为。不能将准备或旧Chat延迟样本计作Embedding验收。

证据 `evidence/embedding-timeout-proposal-validation-20261027.json` 保存首失败/补跑/最终逐例、966初始/968预备输入、保护文件未改hash与精确补丁hash。输出 `/private/tmp/backend-embedding-timeout-settings-20261027`，普通Java/迁移/POM/两YAML白名单，不复制env/认证/前端或共享target；包含并行B05普通代码不代表其业务验收。候选输入不锁定根工作区，日志hash只说明归档时存在。

## 未执行和下一步

获得本补丁具体许可后才接线，随后按实际范围另审查/审批新隔离MySQL/Redis、合成配置/审计/故障夹具、本机Embedding服务及其线程/容器清理；当前没有这些运行操作、真实凭据、正式provider、现有数据库写入或提交/推送。

本轮另核对订单超时目前是created_at统一cutoff扫描，直接动态改时长可能影响既有订单，故未修改订单/迁移或照搬前端30分钟Mock。B21其余参数、独立质量/正式provider资料/UI/容量/多实例/全角色系统验收继续待办，P0未关闭。

## 13:53新增配置Bean后的启动回归

候选快照主应用启动/安全18/18通过（6.325秒，Maven8.672秒，13:53:57结束），未重复之前已通过的73项。累计91不同定向用例跨阶段；HTTP仍仅预备/编译，实际集成和模型请求0。追加证据embedding-timeout-candidate-startup-20261027.json（969普通输入）绑定原候选证据和新启动JUnit，原73项hash不覆盖。具体保护补丁许可仍待答复，不因新增回归而重复询问或应用保护文件。
