# Day54 短期导购槽位与重置

本切片提供现有会话下的显式状态API。认证沿用登录JWT或已有 `rag_guest_key` HttpOnly cookie；不会因读取状态签发游客cookie。每次操作先在MySQL核验当前ACTIVE、未软删、未过期会话的实际owner；管理员没有他人会话的全局读取权。JWT优先于游客cookie，既有认领接口完成后旧游客身份不能继续操作。

| 方法 | 路径 | 请求/结果 |
|---|---|---|
| GET | `/api/v1/assistant/sessions/{sessionId}/guide-state` | 返回当前快照；缓存缺失为明确空状态 |
| PUT | 同上 | `{"expectedRevision":null或当前修订号,"guideSlots":{...}}`，完整替换显式槽位 |
| POST | 同路径后加 `/reset` | `{"expectedRevision":null或当前修订号}`，写入新修订号、空槽位、轮次0 |

成功为200及既有ApiResponse信封，`Cache-Control: no-store`。无owner证明401；他人、关闭、删除或过期会话404。游客PUT/POST必须携带与配置允许列表精确匹配的Origin；缺失或不可信403。登录JWT请求不依赖cookie认证。全局CORS继续限制跨域。

## 槽位与输出

`guideSlots`包含可选categoryId、budgetMin/budgetMax、scenario、specs、excludeBrands及onlyInStock。categoryId为支持范围内正数ID；预算非负、包含边界、最多2位小数且最小不超过最大；场景最多200字符。规格最多10项，编码为1–64位字母/数字/下划线/短横线，值最多128字符；排除品牌最多10项，每项最多128字符并去重。文本非空、无首尾空白或控制字符；集合为不可变副本。这里做Schema校验，分类/品牌是否存在、语义映射与候选资格仍由后续流程处理。

PUT是完整替换，省略的可选字段清空，不进行含糊的增量合并。请求不能设置guideRound。服务端内部 `advance` 在一次带修订号的提交中保存显式槽位并将轮次加一，默认最多5轮，可配置1–5；达到上限409，普通槽位编辑保留现有轮次，reset才清零。该内部计数边界尚未连接生成式追问，不把5次应用调用描述为5轮真人导购。

快照字段为 `revision/guideRound/guideSlots/initialized`。revision是随机UUID，仅作乐观并发修订号，不是owner证明。全局NON_NULL会省略空字段：

```json
{"guideRound":0,"guideSlots":{"specs":{},"excludeBrands":[],"onlyInStock":false},"initialized":false}
```

这是Redis缺失/过期的响应；没有修订号，不会读取消息历史或长期偏好回填。显式reset后的空状态 `initialized=true` 并带新revision，可区分“已重置”和“短期状态不存在”。状态API不写聊天消息或审计中的原文。

## 并发、生命周期与故障

状态按会话数据库ID及带用户/游客域前缀的owner SHA-256指纹隔离；Redis key不含明文用户ID或游客cookie。MySQL会话行锁序列化归属认领/失效和短Redis访问；锁内没有模型、Embedding或ES调用。Lua CAS按expectedRevision原子替换，随机新修订号及TTL随值一起写入。只有缺失状态接受null，已存在状态必须匹配当前revision；并发写入一胜一409，迟到更新无法越过reset或过期边界恢复旧槽位。

reset写新空记录作为隔离屏障，不删除key。读取不续期；PUT/reset/内部advance续期，默认30分钟、配置范围10秒至1小时，并截短到当前会话剩余有效期。游客→用户认领后采用新owner key，默认空状态，不自动导入游客槽位；旧key自然到期且被当前MySQL归属拒绝访问。

Redis故障、格式损坏、无TTL或非法快照返回503 ERR-009，不能伪装为成功空状态；MySQL归属查询不可用同样503。修订号冲突409 ERR-006，格式错误400；字段无法反序列化沿用ERR-002，服务端校验沿用ERR-001。响应不携带缓存原始值、连接串或异常原因。

MySQL与Redis没有分布式事务。状态写入后的连接/响应错误可能具有未知结果，客户端应先GET当前revision再决定重试，不能假定503表示缓存从未更新。当前只有短期状态写入，不写持久业务或消息事实。

## 待接线

自然语言意图/槽位提取、生成式有限追问、候选调用与Top-3、消息metadata的guideSlots/guideRound快照、RAG解释、导购聊天入口的整体限流、前端及正式provider/数据仍未验收。已完成的是状态API与内部轮次提交边界，完整Day54、G4及P0继续保持待办。
