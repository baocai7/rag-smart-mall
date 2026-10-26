# Day54 自然语言增量提案与明确确认（2026-10-25–26）

## 入口与兼容

`POST /api/v1/assistant/sessions/{sessionId}/guide-proposals` 新增可选 updateMode，大小写严格为 REPLACE 或 MERGE；缺省/null沿用REPLACE。非字符串、未知值或小写返回400，不能通过枚举序号/布尔强转选择模式。响应附updateMode。确认接口及服务端proposalToken不变，仍需原expectedRevision和JSON布尔true。

REPLACE保持已有整份替换语义，不因增量功能改变旧调用。MERGE在短事务中读取当前owner/revision对应的完整已确认槽位；释放owner锁后，仅把当前消息交给既有ACTIVE模板/hash门禁、真实Chat客户端及严格引用解析器。模型看不到会话历史、用户身份或已确认槽位，也不能输出目录ID。服务端使用已确认分类解析新规格名称，合并后再次验证完整目录。

## MERGE 语义

- 未提及的分类、预算、场景、规格、排除品牌及onlyInStock保留。
- 明确的新分类/场景替换对应字段。分类变化也不自动清空旧规格；继承规格在新分类无效时整体拒绝，交由用户完整替换/显式编辑。
- budget.min/max分别更新：模型输出null表示本消息未提及该边界，保留旧值，不表示清除。合并后下限高于上限或超出金额/数量限制返回MERGED_SLOTS_INVALID，不重排、不推断清除。
- specs按映射后的规格code覆盖/新增；排除品牌按原顺序去重追加，不自动撤销旧排除。完整集合仍受最多10项限制。
- onlyInStock在V1抽取中没有自然语言字段，MERGE始终保留；库存偏好变更、删除规格/品牌或清除边界仍通过已有完整显式PUT/REPLACE并由用户审阅，不从自然语言空值推断删除。
- 未产生语义变化（金额忽略小数位差异）返回NO_SLOT_CHANGES，不签发新token或续状态TTL。

V1继续要求值/字段名及引文在当前消息中真实出现。增量模式只放行窄形式的明确赋值，例如“颜色改为蓝色”“场景改为运动”“分类改为平板”“预算上限改为200元”“预算下限改为50元”及明确双边预算区间。去除这一已验证赋值连接词后，剩余否定/取消/替代/不确定范围仍受原保守规则阻断；模型不得反转显式上限/下限。旧REPLACE规则不变。这不是完整自然语言语义判定或省略语句推理。

## 提案、并发和失败

成功MERGE返回REVIEW_REQUIRED、完整proposedSlots及requiresConfirmation=true，预览不应用这些槽位、不推进guideRound、不写聊天消息/trace。不接受客户端提供的baseSlots/proposedSlots覆盖服务端基线。初始空状态签发时沿用旧空revision fence；短期token TTL及Redis两键Lua不变。

模型调用后签发前重新检查owner/revision，签发和确认时复核完整目录指纹。并发编辑、reset/claim、超时或源目录变化不能以旧基线覆盖当前状态；原单token幂等确认及失效规则保留。模型调用不持MySQL owner锁，已经发出的调用可能仍消耗配额。

无显式槽位、模糊/取消语义、映射不唯一、合并目录失效、无变化及依赖错误均不签发可确认状态。此接口沿用SEARCH_FALLBACK结果类型表示无法形成提案，并不会自行执行聊天普通搜索；具体原因如SEMANTIC_REVIEW_REQUIRED、MERGED_CATALOG_REVIEW_REQUIRED、NO_SLOT_CHANGES供调用端解释。跨owner/失效session仍404，revision冲突409，依赖失败沿用既有语义。读取不续TTL，SQL/Redis仍非分布式事务。

## 验收边界

合成目录与本地HTTP模型用于验证真实JWT/游客Origin/归属、MySQL、Redis提案消费及并发防覆盖。未调用正式provider或读取真实秘密，无新增迁移/前端接入；不宣称中文开放语义、自然语言删除/库存切换、综合推荐质量、真实多实例/故障转移或完整G4/P0通过。

2026-10-25全量673单测及目录/抽取/购物链/状态4个集成通过；确认HTTP首轮因测试夹带未知proposedSlots却期待200而失败。2026-10-26仅修测试，客户端槽位改为预期400，正常请求发送白名单字段，并补空状态首次MERGE与模型仅接收当前消息；最终确认1IT、98次应用HTTP、24次本地合成Chat/预算一致通过。合计最终5个集成用例，分两次执行，不把失败或重跑重复计入。详见evidence/guide-incremental-*20261026.json。
