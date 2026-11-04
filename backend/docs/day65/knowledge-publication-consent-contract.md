# B08 明确确认与回滚原因的事务审计契约

2026-10-29，接续知识版本/任务公开失败摘要。本项依据功能分配B08回滚确认、管理员高风险二次确认、前端基础架构高风险确认组件及当前回滚弹窗的原因要求。旧客户端只发expectedSourceVersion，实际回滚原因未传后端；现同步修正后端与管理端调用，不回填历史审计。

## 请求与来源版本绑定

现有 POST /api/v1/admin/knowledge/versions/{versionId}/publish、rollback、disable 路径不变；成功仍200/no-store、响应字段不变。

| 操作 | 严格JSON字段 | confirmation 精确值 |
|---|---|---|
| publish | expectedSourceVersion、confirmation | PUBLISH_KNOWLEDGE_VERSION:{versionId}:{expectedSourceVersion} |
| disable | expectedSourceVersion、confirmation | DISABLE_KNOWLEDGE_VERSION:{versionId}:{expectedSourceVersion} |
| rollback | expectedSourceVersion、confirmation、reason | ROLLBACK_KNOWLEDGE_VERSION:{versionId}:{expectedSourceVersion} |

路径ID为规范正signed Long，拒绝前导零/加号/负数/溢出。expectedSourceVersion必须JSON整数0..2147483646，不接受字符串、浮点、布尔/null；拒绝未知/重复字段、尾随JSON、查询参数及超过8192 UTF-16单元的请求文本。确认文本不得trim、大小写转换或跨操作/目标/来源版本复用。发布/停用不接收无用reason；旧未确认请求400，不保留绕过入口。

回滚reason必填：CRLF规范为LF后按String.strip去边缘空白，非纯Unicode空白，1..500 Unicode code point；禁止除LF外的ISO控制字符。超长拒绝而不截断；多行中文/emoji按UTF-8审计与hash。JSON schema公开闭合的二字段动作请求和三字段回滚请求，实际OpenAPI已专项断言。

KnowledgeVersionActionConsent 是带构造校验的不可变值，服务与最终JDBC生命周期事务入口均复查它与实际方法参数一致。没有保留未确认的旧service/repository重载。客户端不能指定actor、真实审计角色、trace或审计hash。

## 授权、状态与同事务审计

当前DB ACTIVE未删除用户、ACTIVE PRODUCT_OPERATOR/PLATFORM_ADMIN及活动角色赋予的knowledge:manage；R3客服即使有知识grant也不能执行B08。角色选择与审计仍取当前DB事实，管理员无状态机例外。

沿用来源乐观版本、启用要求及发布INDEXING/回滚DISABLED/停用ACTIVE规则；发布与回滚先在实际SQL事务外完成真实ES分块/溯源核验，再进入短READ_COMMITTED/5秒最终事务锁来源并重查快照、权限及状态。停用不依赖ES核验。SQL原子地停用此前ACTIVE、激活目标或停用当前目标、增加来源版本、最后复查当前权限并追加审计。单来源ACTIVE唯一与全部既有规则保持。

原 KNOWLEDGE_VERSION_PUBLISHED/KNOWLEDGE_VERSION_ROLLBACK/KNOWLEDGE_VERSION_DISABLED 动作代码保持。before仍含status/sourceVersion；after保留status/sourceVersion/replacedVersionId，新增confirmedAction、confirmationSha256、reason、reasonSha256。确认文本不落原文，仅SHA-256；reason只在回滚保存规范原文与UTF-8 SHA-256，其他动作两字段null。当前actor/实际角色/请求trace和所有状态事实同提交；审计拒写或写后撤权会回滚目标、被替换版本、来源版本及审计。

原因是管理员审计业务内容，只有既有audit:read权限查询可见；动作成功响应不新增原因/hash字段。无需新迁移，已有JSON审计扩展承载新字段；历史行不补写reason/hash，也不将缺新字段解释为旧操作未经授权。

## 管理端接入

发布与停用沿用原弹窗，改为输入“发布 vN”/“停用 vN”确认；回滚对话框同时要求原因与“回滚 vN”。请求协议确认文本由API客户端绑定当前目标ID与来源版本号，不在用户流程展示协议拼接细节。来源版本在打开确认交互时捕获，等待期间页面状态变化不偷偷替换确认对象的并发版本；旧版本号由后端409处理。取消不发动作请求，后端拒绝保留回滚输入/弹窗供核对；成功后再刷新。

回滚原因现在传入真实API客户端，服务端规范并落审计；演示分支仅提示演示状态变化，不再虚称原因已经写入真实审计。移除弹窗“切换alias”的实现细节表述：本动作改变SQL生效版本与检索资格，已索引物理文档保留；已有引用仍有独立追溯事实。实际索引/别名由既有流水线管理。

## 验证口径与限制

新增62单元（控制器46、consent16），原发布服务增加6个缺失/错配确认保护，共68新增unit；首101定向含原发布15/启动18全部通过。最终数据库补查直接调用生命周期仓储不能绕过空/错配consent。

知识发布旅程以第三阶段追加30HTTP观察=29业务API（含1登录）+1OpenAPI；前27旅程/31权限阶段独立留证。第三阶段通过实际FAQ新草稿/提交/审核和真实索引executor/ES构建第二个版本，不直接改知识状态造两个版本。确认发布新版后回滚到旧版，再停用与管理员恢复；真实拒写审计及真实写后独立连接撤权均回滚两个版本/来源；并发同来源确认只有200+409/一次审计。已有2条旧版本citation保留。

第三阶段终态来源version11、版本审计11（前阶段7+本阶段4）、两个版本/唯一ACTIVE、两个物理ES文档、两条旧citation；其中5个回滚审计带规范reason及hash。实际ES核验6次均在SQL事务外，新Embedding HTTP1/Chat0为回环合成模型。原阶段source3/audit3、source7/audit7为先后事实，不混写为同一终态。这里以SQL引用保留证明持久追踪，旧引用全套用户HTTP/UI追溯仍需独立验收。

不承诺服务端证明真人实际输入了确认文本；协议保证操作/目标/来源版本一致，UI测试验证对应交互。没有新增跨请求成功重放或提交确认丢失的回执恢复；同旧来源版本重试409，不能重复写入。当前授权/ES核验/提交间仍有窗口，SQL与ES非分布式事务；多实例、OS死亡、任意外部索引修改、正式资料/provider质量与容量未由本项证明。B08/UI系统级验收及G3/G4/P0仍部分完成。

请求变更需后端与管理端协调发布：新客户端配旧后端时，旧服务可能忽略额外字段，不能据此声称原因已入审计；旧客户端配新服务将400。此次没有部署，也不以兼容回退放开确认。结果不确定时须核对当前版本/审计，不把503当作确定未提交；该结果核实能力继续待办。

## 最终固定输入与回归（2026-10-29）

最终同一后端命令1405应用unit/201类、70相关IT/22类全部通过，无失败/错误/跳过，14:05，于21:28:16结束。自身新增68unit、1个直接仓储IT用例；第三阶段30观察不当作30个JUnit测试。首101定向、初16IT不累加。相对前1246基线的其余91unit来自并行履约/客服改动，15个外部Java差异列于summary，不归本项实现。

管理端独立最终副本类型检查通过，333测试/40文件通过，新增B08测试9项/2文件；传输与DOM组件测试使用mock，真实后端HTTP另验，未声称部署后浏览器端到端。维护1个既有目录页测试的过时选择器/标签，目录组件未改；首332/333失败副本及日志保留，修复后另冻最终副本，7/9定向和失败尝试不累加。

后端1410复制输入执行后无漂移；独立校验器核对1393 Java/迁移/POM，额外17资源/config/seed另核，pending SQL未执行。当前24自有Java（7新17改）+22迁移+3POM=49声明输入与14份证据经v2 manifest核对HASHES_MATCH；V1–V22未改。管理端179输入执行后无漂移，当前5自有文件另核与最终副本匹配（4个B08实现/测试，1个既有测试维护）；校验器不支持前端，未扩宽其白名单。

证据knowledge-publication-consent-*20261029共18文件：14数据（包括归属补充说明）+原/v2 manifest与integrity各2份。原summary的“support work”表述用追加attribution-addendum明确为并行履约及客服，没有覆盖原证据或改变测试结果。当前主manifest SHA-256为57e8e7d23e92af257dda4eea28ef08ac4dfada1420853693ddf8ee216ae49c9f；后端快照manifest为5516a51622c69cc7ee0620f92bc2f357765cda95c590d1643e352a8eee054607，分别49输入/14证据与1393输入/11证据。Gate始终NOT_EVALUATED，完整测试case、XML/日志hash与输入范围见summary/snapshot-inputs/frontend-validation。
