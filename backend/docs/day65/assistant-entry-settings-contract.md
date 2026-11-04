# B21 AI入口开关：版本发布与入口准入契约

2026-10-27 12:47：限定接线补丁已获用户明确“允许这份限定补丁”并接通，实际HTTP专项通过。Oct26候选阶段的待批准报告及证据保留为历史；当前不再等待这份接线许可。首次环境验证请求被中断，原临时目录随后不存在，未据此记执行或重造日志；本轮从当前普通源码建立新快照。

## 入口与状态边界

固定非敏感键 `assistant.entry-flags`，三个独立布尔值：`aiChat` 控制普通聊天POST；`aiGuide` 控制带guideTurn的聊天POST和导购提案/确认POST；`guestAiChat` 额外限制上述游客入口。无ACTIVE时默认三个true，保留原有后端行为，未使用前端Mock作为策略。普通商品问答不按关键词自动划为多轮导购。

关闭后，对应新POST（包含幂等POST重发）在生成/消息/轮次/提案写入前503/ERR-009；已接受流不被取消，GET回放/历史、guide-state读取及显式重置保留。导购提案仍先验证游客Origin；关闭503可能优先于后续业务资源/版本检查，开启后原归属、限流和版本门禁仍生效。开关只约束这些HTTP入口，不是模型健康、后台worker、MCP/P1或全局模型总开关，也不涉及首页推荐位。

入口检查独立READ_COMMITTED读当前配置，不持有跨模型请求的配置锁；检查与之后业务操作并非原子切换，已通过检查的请求不会回溯取消。

## 管理与公开投影

GET/POST `/api/v1/admin/platform/assistant-entry-settings`：方法 `config:manage`，同时复核当前数据库ACTIVE账户、PLATFORM_ADMIN角色及config权限。GET返有效来源/版本/三个开关、兼容默认及最多20条ACTIVE/RETIRED历史。POST严格唯一JSON：`confirmed=true`、`expectedVersion`、三个布尔字段；拒绝query、未知/重复字段、尾随值、字符串或整数布尔，512字符是解析校验非网络字节限额。退役旧ACTIVE、递增版本、新ACTIVE和SYS_CONFIG_UPDATE/ASSISTANT_ENTRY_FLAGS审计同事务；400/401/403/409/503按输入、身份、权限、冲突和依赖区分，成功no-store。

公开GET `/api/v1/assistant/capabilities` 无query，只返三个布尔，不返版本/配置键/操作者/地址/密文。缺ACTIVE才默认；DB或坏文档503，不伪装成功默认值。消费者同样拒绝坏值。

本任务获批范围仅RagChatController新POST、RagGuideProposalController提案/确认门禁，及该公开GET permitAll两行/管理GET-POST authenticated四行。应用时共享安全中已有相同六行，仅保留；另一个聊天的 `/admin/ai/**` 规则完整保留。本任务接入两Controller并添加已验证bootstrap接线测试；未扩大其他安全路径授权、读取真实秘密、调用正式模型或修改现有数据库。

## 实际证据与限制

- Oct26候选30个不同逻辑用例分轮通过：初29通过/1架构失败，跨模块测试归bootstrap后只重跑接线6/架构5共11，服务14/控制器5未重复，未放宽规则。原失败及输入见 `assistant-entry-proposal-validation-20261026.json`。
- Oct27当前普通源码快照主应用启动/安全18/18通过，10.986秒，12:46:07结束；新AssistantEntrySettingsHttpIT首轮1/1通过，23.422秒/Maven24.871秒，12:47:26结束。合计48不同定向逻辑用例跨阶段引用，不是一次全绿或新全量；Oct26的30项未重新覆盖新B05代码。
- 新实际应用HTTP61（含5登录）：200×28、201×2、400×9、401×1、403×5、404×2、409×1、503×13；另3次本机合成Chat HTTP分列。真实MySQL/Redis、生产配置/准入/Chat客户端/SSE/SQL引用持久化；检索端口与知识内容为合成夹具，未接真实ES或正式provider。
- 持有已接受流时成功关闭问答，释放后token/citation/done完成；新用户/游客问答拒绝且生成事实不增加。问答关而导购开时显式清预算预览/确认成功、轮次仍0；导购/游客关而登录问答开时仍可回答。关闭全部后所属用户/游客历史、GET回放和状态重置可用，外人回放404。
- 管理严格参数、伪高JWT/非管理员拒绝；同JWT暖缓存权限仍在时，隔离权限码改变使当前DB门禁403并可恢复。审计拒写回滚、坏配置/满池503及恢复、并发发布200/409通过；4成功版本/4审计/1ACTIVE，公开投影等于胜者。历史上限20是实现边界，本键只4版本实测。
- 最终断言消息6/trace3/引用3/guideTurn提交0、ChatUsed3/EmbeddingUsed0；被拒请求和历史/回放/重置不增加生成。显式提案确认不是本轮完整多轮导购质量验收。

证据 `evidence/assistant-entry-settings-{http,summary,build-inputs,manifest,freshness}-20261027.json`：948实际运行输入，949声明Java/迁移/POM（含3份未重跑的既有本轮单测源码）与3证据一次HASHES_MATCH，14自有Java/两YAML匹配。运行包含捕获的V17/V18与并行B05普通源码，其业务不由本专项验收。快照不锁定持续共享根；无共享target/env/认证/前端拷贝，原临时日志hash只说明归档时存在。

运行时另批准本次新MySQL/Redis及合成数据清理、5身份、固定开关/限定审计拒写触发器、隔离权限/坏配置修复、本机Chat服务与自身线程关闭、新会话/提案/回放Redis键的正常重置清理。不触及既有数据。正式provider/正式资料、独立质量、UI/容量/多实例与全角色系统Gate仍待；不自动提交或推送。

## 2026-10-30 管理授权与快照更新

管理read现使用短READ_COMMITTED，在ACTIVE/history后重读ACTIVE并复核同actor当前权限；撤权403、ACTIVE变动409，不返回混合快照。publish在审计真实写入后最终复核，已提交撤权/末次依赖故障阻止成功并回滚旧退役/新版本/审计。运行时消费者、默认/额度/超时/入口语义、路由与严格JSON不变。新三参数合并场景34HTTP及原各自场景已回归；完整1483unit/4IT与边界见platform-settings-authority-contract.md及2026-10-30报告。历史证据按原时点保留，系统Gate仍NOT_EVALUATED。
