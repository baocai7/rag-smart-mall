# Day54 导购预览与明确确认 HTTP 契约

## 请求与响应

新增两个会话子资源，使用当前登录JWT或已有游客cookie；不创建游客凭据。游客两类POST均须精确匹配配置允许的Origin。缺owner为401，其他owner、管理员非owner、已关闭/过期/已删会话为404，成功200且`Cache-Control: no-store`。

`POST /api/v1/assistant/sessions/{sessionId}/guide-proposals`

```json
{"expectedRevision":null,"message":"耳机，预算80到120元，通勤，颜色黑色，不要品牌A"}
```

message为1–2000字符，expectedRevision为当前状态revision，状态尚未初始化时可为null。先短事务校验当前owner/revision，释放锁后调用既有模型提案与目录映射服务，完成后再次校验owner/revision。成功时返回`outcome=REVIEW_REQUIRED`、`requiresConfirmation=true`、`proposalToken`、`expectedRevision`、`proposedSlots`、`expiresInMillis`与Prompt版本ID/版本号。

首次成功预览会初始化**空槽位、轮次0的revision屏障**；提案槽位尚未应用。确认必须使用本次响应的expectedRevision。这样，最初缺状态的预览不能跨越后来的重置/过期重新应用。已有状态保持槽位、轮次和原TTL，预览不续期。每个session+owner最多保存一份成功预览；后续成功预览替换之前的令牌。

模型/目录映射不能产生待确认结果时返回`outcome=SEARCH_FALLBACK`、固定reason与Prompt版本身份（如果已取得），不签发新令牌、不初始化状态、不执行普通搜索。之前仍有效的成功预览不会因此被自动应用或消费。每日模型调用门禁保留429/Retry-After；其他owner、状态或依赖门禁不伪装回退成功。

`POST /api/v1/assistant/sessions/{sessionId}/guide-proposals/confirm`

```json
{"proposalToken":"<预览返回的UUID>","expectedRevision":"<预览返回的revision>","confirmed":true}
```

confirmed必须是JSON布尔true；缺少、false、字符串或数字均400。只接收以上三个字段；不能提交guideSlots、guideRound或Prompt身份，未知字段400。确认采用服务端预览中的完整槽位替换当前槽位，保留当前guideRound，返回既有`GuideStateSnapshot`结构。确认不会推进聊天轮次、生成回答或写消息。

## 当前目录与状态约束

成功预览时重新验证规范分类ID、SKU规格code/OPTION值及排除品牌，并保存目录指纹。确认前再做同样校验，要求指纹一致；指纹覆盖分类ID/当前名称、所选轴code/type/完整选项定义/所选值及品牌ID/名称。分类/祖先停用、目录歧义、选项移除、选项定义变化、品牌身份替换等拒绝409；目录异常503。预算/场景仍须用户明确确认，词法阻断不证明语义质量。

目录查询使用MySQL短事务的一致性视图，并不锁住全部目录写入，也不冻结后续商品事实。后续候选检索仍必须按当前商品/SKU/分类/品牌/库存重新复核；此确认不能作为持续有效的目录授权证明。

预览令牌与MySQL当前会话owner、Redis状态revision绑定。认领后不转移旧游客预览，旧owner404，新owner也不能凭旧令牌导入。模型调用期间认领或重置可正常完成，模型返回后的第二次校验拒绝迟到结果。

## Redis 原子性与重试

状态和提案均按会话及owner域指纹隔离；提案记录只含UUID令牌、base revision、规范槽位、目录指纹、Prompt身份及可选已应用快照，不保存消息/模型原文或认证内容。提案TTL不超过3分钟、当前状态剩余TTL与会话剩余寿命；读、失败确认和已应用重试不续期。令牌失效/过期/被替换404，revision变化409，坏缓存或Redis故障503。

当前部署使用standalone Redis。双key Lua将状态新revision与提案已应用快照一起写入，无DEL。正常命令执行下并发确认只应用一次；同一令牌重复确认若状态仍等于已应用快照，返回同一revision，供响应丢失后重试。状态被编辑、重置、过期或清空后不恢复历史状态，返回409。提案期限届满后，即使曾成功应用也返回404，调用方应读取guide-state。

Lua执行和MySQL归属锁不是分布式事务。Redis/网络响应丢失、Redis运行时写入异常或MySQL结束事务失败时，调用方不能仅凭错误认定未应用，应先读guide-state再使用相同令牌重试；不要换revision盲写。Redis Cluster跨槽、持久化/故障转移及重启丢数据不在本轮验证范围。

## 验证与接续

证据为`evidence/guide-confirmation-{http,summary,manifest}-20261024.json`，专项为`GuideProposalHttpIT`。使用真实回环HTTP、登录JWT、游客Origin、隔离MySQL/Redis、生产Chat适配器及本地合成模型，无业务mock。验证服务端槽位、确认布尔类型、owner/session/revision绑定、目录变化、并发/响应重试、重置/过期/认领屏障、模型期间owner/revision变化、坏缓存及Redis/MySQL故障恢复。

本切片是确认状态提交，确认本身不提交聊天轮次。后续内部轮次/消息快照及公开聊天可选guideTurn的幂等接收、唯一逻辑启动已接，分别见`guide-turn-commit-contract.md`与`guide-chat-admission-contract.md`；仍未用槽位编排有限追问、候选或Top-3/RAG解释，真实搜索回退、正式provider/索引数据与UI继续独立待验，G4/P0保持未关闭。
