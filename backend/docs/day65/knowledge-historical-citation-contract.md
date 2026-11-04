# B08 历史引用的真实HTTP追溯验证

2026-10-30，接续动作结果核实，落实实施计划中旧引用可追溯的后端HTTP证据。仅验证已存在的消息读取/owner/claim/删除行为，不新增P1历史页面、接口、DDL或通用角色读取权；B08全角色UI、正式资料质量容量及系统Gate继续待验。

## 现有契约

GET /api/v1/assistant/sessions/{sessionId}/messages 由有效JWT或已有游客cookie确定owner。无有效owner401且不新发cookie；有owner但不匹配/已删除/不可读会话按既有契约200空items/hasMore=false，不因管理员/运营角色绕过。limit1..100，先限制消息再联接citation，成功no-store。

消息正文、ordinal/sourceTitle/sourceVersion/pageNo/quote/productId从ai_chat_message与ai_message_citation持久快照返回，不与当前ACTIVE知识版本联接。新检索仍只用ACTIVE，不能为历史追踪放开检索状态规则。历史快照表明当时回答依据，不代表内容现在仍有效，也不提供新私有文件下载或动态跳转权限。

## 真实旅程验证范围

扩展现有实际FAQ审核→索引executor/ES→发布→真实SSE问答的旅程。保留两个原实际答案的游客session/事件/cookie，仅在测试内存使用；立即通过HTTP读取基线并逐字段核对持久citation与原知识版本。随后在原版本停用、重新ACTIVE、新版替换以及结果核实终态，重复读取并比较整个items/hasMore快照，且每次GET前后完整消息/citation SQL行相等、模型调用不变。

实际Redis事件缓存到期后，原replay409而SQL历史仍可读；暂停合成Redis时游客历史仍可读，恢复后不留暂停。四连接SQL池满时503而不是空成功，恢复后原消息一致。其他游客/JWT运营/管理员均不能读取；1条边界分页不拆分citation，超限400。

已有claim路径将原游客会话交给真实登录顾客后，顾客读取保持原内容，旧cookie和其他principal无内容，重复claim404/仅一条claim审计。顾客通过现有DELETE软删该合成会话后读为空，另一游客会话仍可读，物理消息/引用快照保持。该步骤为测试合成会话的明确删除验证，不是删除业务数据。

## 计数与限制

本项仅两份测试源码（新helper及既有旅程插桩），生产代码与UI不改；无新增JUnit类或unit，新增HTTP观察独立保存，不改变此前27/31/30/22阶段的请求计数或事实。最终24项既有定向单测与1个扩展集成测试通过，新增32HTTP观察（含1管理员登录），并非32个JUnit测试。缓存TTL/暂停/池满均为受控依赖故障，两个合成答案不等于正式provider质量或所有文档格式；所有会话生命周期/任意长历史容量/跨实例/UI与系统Gate不由本项关闭。

## 最终证据（2026-10-30）

固定副本24unit/2类（conversation16、owner8）、1个既有完整发布旅程IT全过，0失败/错误/跳过，37.886秒、12:04:05结束。新helper跨旅程阶段独立记录32观察，原27/31/30/22阶段记录保持，共142观察；不相加先前1459unit/85IT，也未重跑前端342。两次真实SSE完成答案生成四条消息/两条citation，baseline逐字段匹配实际原版本SQL快照；后续读整个HTTP数据相等且完整消息/引用SQL行不变。

最终原版本DISABLED、新版ACTIVE/来源13、版本审计13保持；已有claim另增加1条RAG_SESSION_CLAIMED审计，非版本审计。顾客认领后经现有DELETE软删一个合成会话，其历史读为空，另一游客会话保持可读；两条citation和四条消息物理快照保留。所有新增历史读取模型调用0，新检索的ACTIVE过滤保持；已存摘要内容不是当前真实性认证。原答案HTTP/SQL快照只存SHA-256，无cookie/JWT/消息ID/正文或引用原文。

首轮24unit通过/1IT失败发生在历史baseline之前：测试误把内部RagSseEvent封装的traceId当作accepted wire字段。实际wire只有sessionId/messageId，修夹具按accepted message ID查真实持久trace，未改业务代码；保留首失败副本/日志，另冻final后同范围通过，不累计尝试。

1421后端复制输入前后稳定，和前结果核实快照相比仅两测试文件差异，所有生产/DDL/POM不变。当前2测试+22迁移+3POM=27声明输入与7份证据HASHES_MATCH；快照1404 Java/迁移/POM与5证据另核，额外17资源/config/seed单核，pending SQL未执行。无UI改动/新unit/JUnit类/迁移/现有业务库操作/提交推送/部署。

knowledge-historical-citation-*20261030共9文件（7数据+主manifest/integrity），Gate均NOT_EVALUATED。主manifest SHA-256 6d509d79cf9c38679e28ea45e3a9827bc45428956ca9735c080b07fdf6db26b2，快照47b745164c803e715f679903dab74df7c9d085d477546162190b32ec3c31a054。完整case/状态/事实、输入和XML/日志hash见summary/snapshot-inputs；哈希仅证明声明时点范围完整性。

后续核实发现现有P0商城SSE引用映射仍直读sourceFile/page/version，而真实Java输出sourceTitle/pageNo/sourceVersion，导致标题退化ID、页码/版本未显示。继续修此已有契约接线及版本展示；不借此新增P1会话历史界面或关闭UI系统验收。
