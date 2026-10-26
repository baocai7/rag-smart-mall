# Day54 可选导购聊天接收、唯一启动与回放

## HTTP

沿用 `POST /api/v1/assistant/chat/stream`，在原sessionId/message/productId/constraints之外新增可选对象：

```json
{
  "sessionId":"01M5N000000000000000000000",
  "message":"保修是什么",
  "guideTurn":{
    "requestId":"00000000-0000-0000-0000-000000000001",
    "expectedRevision":"00000000-0000-0000-0000-000000000002"
  }
}
```

两项均须为小写UUID。必须先通过现有guide-state或明确提案确认取得当前已初始化状态revision；此请求不能设置guideSlots、guideRound或下一revision，未知字段按既有严格JSON契约400拒绝。productId/constraints沿用原验证界限，并参与完整请求的幂等hash。相同requestId在当前session+owner域重复时，message/revision/productId/constraints必须完全一致；变化409，不增加消息、轮次或模型调用。

没有guideTurn的请求保留原聊天接收流程；新增模式使用已存在的JWT或游客cookie，不签发新游客凭据。有效请求缺owner401、非owner/无效会话404；游客还需配置允许的精确Origin，缺失/不可信403；登录owner不需Origin。正常新流/回放200及text/event-stream。状态旧revision、未初始化、超限、SUPERSEDED或待启动记录已不匹配当前状态均409，依赖故障503。SQL或Redis错误不代表未接收，应保留同一requestId和原始输入重试。

成功领取启动权或访问既有领取记录后返回 `X-Assistant-Message-Id`、`X-Assistant-Trace-Id` 及no-store。这两项通过既有CORS配置暴露给受信前端。若领取已完成但事件未保存/窗口已过，返回409 JSON且保留上述标识；调用方读取消息或现有replay入口，不自动换ID再次生成。

## 接收与唯一启动

先按`guide-turn-commit-contract.md`提交两条消息、快照和ledger，再协调Redis；不因重试创建第二对消息。接收的用户轮次计数最多5，失败/取消也占轮次。

随后独立MySQL短事务锁当前会话归属，重新检查记录属于当前owner、APPLIED且未过期、目标revision/轮次/槽位仍是当前Redis事实，消息也仍为PENDING；在排队、accepted事件及provider访问之前，将该助手消息原子变为STREAMING。只有本次赢得该转换的请求会进入worker。其他请求只读取已存在消息并回放，不再领取并发permit、排队或调用模型。Redis自身不承担生成锁。

这提供每个已接收turn的唯一逻辑生成启动，**不保证一次成功回答，也不宣称provider HTTP恰好一次**。Chat适配器已有的重试/超时策略可能产生多个外部请求；本轮测试配置max-retries=0，使用本地合成HTTP计数。进程可能在领取后、排队前或保存事件前退出：STREAMING不自动重领，避免不确定情况下重复调用。现有stale recovery最终将其FAILED；真实崩溃/多实例/提交结果丢失仍须专项验收，本轮用显式停在已领取边界和回放空窗口模拟该未知启动状态。

回放返回Redis当前有界窗口的有限快照并结束，不是订阅原流。生成进行中可以只有accepted/status等部分事件；完成后可重复取回相同事件ID/内容。窗口为空409，窗口或存储故障不触发重新生成。回放只证明历史消息，不把历史APPLIED当作当前状态或新生成授权。reset后仍允许当前owner回放自己的历史流，不恢复旧槽位/轮次。

## 生成和提交屏障

worker开始及provider调用前复核当前归属、未过期目标状态及STREAMING消息。生成后在答案、trace、hits和citations的同一SQL完成事务里，持有会话归属锁再做一次同样检查，然后写入成功事实；reset/claim等操作使用同一会话锁。该检查在消息仍为STREAMING时完成，之后的取消检查保持独立，不能在自身已写COMPLETED后误判冲突。

生成期间reset、状态变化/过期或游客认领会阻止旧轮次写入成功事实；旧助手收敛为CANCELLED，不输出citation/done。provider已发出或token已经传输时无法撤回这些内容；既有回放窗口可能仍有部分token，不能承诺即时中止外部HTTP或擦除历史。旧游客认领后404，新owner也不能凭旧requestId自动导入游客状态重新生成。

并发限制、排队和模型每日预算仍使用既有组件，均可能在已接收轮次后拒绝生成并占用该轮次。新ID使用更新后revision可接收另一轮，未实现整个会话的单独串行生成队列；后续状态推进会使旧轮次失去成功提交资格。完整多轮编排需要在此基础上明确同会话在途策略。

## 本轮边界与验证

最初切片为导购轮次可靠接收及既有RAG传输。后续已把购物搜索和简短偏好续答接到真实候选与模型选题式有限追问，见`guide-shopping-orchestration-contract.md`；明确知识问题仍保留RAG。槽位实际约束候选，返回前3项卡片，但RAG推荐理由、实际普通搜索回退、增量槽位合并和导购UI仍未完成，不能据此称为完整多轮导购。

`GuideChatAdmissionHttpIT` 使用真实回环HTTP、签名JWT/游客Origin、MySQL归属/状态/消息/trace、Redis Lua/回放/故障，以及生产Chat客户端到本地合成provider。检索端是明确的合成fixture，对应真实登记的知识source/version/chunk，未声称本轮经过ES或候选向量搜索。证据`evidence/guide-chat-admission-{http,summary,manifest}-20261024.json`；既有真实知识发布/检索整链证据保持独立历史记录。

本轮不新增迁移，继续使用V16。公开OpenAPI的请求类型通过现有DTO自动派生，新增guideTurn对象；项目默认关闭运行时OpenAPI页面，本轮未修改这个配置或声称已探测文档服务。所有测试仅使用隔离合成资源，不访问正式provider、密钥或现有业务库。Day54/G4/P0继续保持部分完成。
