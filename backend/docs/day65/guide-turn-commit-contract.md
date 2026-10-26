# Day54 内部导购轮次提交与消息快照

## 应用边界

`GuideTurnCommitService.commit(sessionNo, owner, requestId, expectedRevision, message)` 是内部应用服务；后续新增commitChat变体已经接到既有公开聊天的可选guideTurn模式，参见`guide-chat-admission-contract.md`，不新增HTTP endpoint。提交服务本身不启动生成，外层必须没有现存MySQL事务。requestId 是调用方持有的 UUID 幂等标识，expectedRevision 必须是当前已初始化短期状态的 UUID，message 为非空且不超过4000字符。槽位从服务端当前状态取得，调用方不能传入槽位、轮次或下一 revision。

该切片把一个**已接收的用户轮次**记为一次：包括后续生成失败、取消或未启动的轮次，不等于成功回答次数。上限沿用1–5轮配置；只有显式 reset 或短期状态自然过期后才能开始新的轮次窗口。后续公开接线已补每turn唯一逻辑生成启动和回放边界；provider恰好一次、真实崩溃/HTTP结果丢失、多实例及候选/追问策略仍须独立定义验证。

## SQL 先提交，Redis 后推进

1. 短事务锁定当前有效会话归属，先协调该 owner 的既有 PENDING 记录；无权限、失效/已删/关闭会话均拒绝。其他 owner（含认领后的新 owner）不能读取或投影旧记录。
2. 查找 `(session_id, owner_hash, request_id)`。相同ID和原始输入（revision、message）返回原记录；不同输入409。request hash 不含模型、JWT或游客凭据原文。
3. 读取并校验当前 Redis revision、槽位和轮次。尚无状态、旧 revision 或超上限409，坏缓存或Redis故障503，不作为空状态成功。
4. 同一 MySQL 事务创建 COMPLETED 用户消息、空 PENDING 助手消息及 `ai_guide_turn_commit` PENDING记录。两条消息各自保存同一 `metadata_json.guideTurnId/guideSlots/guideRound/guideRevision` 快照；轮次为当前值加一，下一 revision由服务端产生。未在这一事务里投影本轮新记录。
5. 上述事务完成后，另一个短事务重锁当前归属，投影已提交记录。Lua仅在缓存仍为base revision时写入固定的新快照；已是相同目标则验证结构后返回APPLIED，不重复加一、不续TTL；已缺失或是其他revision则SUPERSEDED，不能从SQL恢复旧短期状态。
6. SQL投影状态写回APPLIED或SUPERSEDED。期限已过的intent直接SUPERSEDED，不改Redis。消息及ledger中的历史快照保持不变，APPLIED是历史投影结果，不表示它仍是当前状态，也不是生成授权。

SQL admission失败会一起回滚两条消息和新记录，不推进本轮缓存。SQL提交结果、Redis网络响应或投影状态更新失败时不能根据异常推断“没有提交”；调用方必须保留同一requestId与完全相同输入重试。Redis可能已经推进而SQL仍PENDING，协调会验证相同目标再确认，而不会再次加一。事务状态标记失败时缓存结果仍可能已生效，故不宣称跨存储原子事务。

## 协调、重置和归属

现有guide-state读/写/reset以及提案check/issue/confirm在同一会话归属锁下先协调既有PENDING记录。协调失败会阻止状态读取或更新，而不是返回旧轮次。旧revision reset若碰到已提交的新轮次会409，调用方重新读后再明确重置；reset后重放历史提交只返回历史记录，不能重写已变化状态。协调的SQL状态更新也可能被后续请求校验回滚；已写缓存的相同revision仍可在下一次协调中确认。

协调按当前owner指纹隔离。游客认领后旧游客不能再投影，新用户也不能凭旧requestId导入记录或槽位；旧记录可能保留PENDING作为历史，受原期限约束。本轮未引入后台轮次扫描器、物理删除或记录保留期任务；只有再次操作当前owner的状态/提案/提交才触发协调。会话删除/到期不从历史恢复，不承诺无访问时的即时标记。

Redis仍为带TTL的短期状态，不因ledger变成持久偏好。目标TTL以SQL接收时刻固定，最长为stateTtl且不超过会话寿命；投影延迟减少剩余TTL，幂等重试不延长。缓存先到期时直接SUPERSEDED。当前部署为standalone Redis，未验收Cluster、持久化/故障转移或缓存回滚到历史revision。

## 消息与迁移

助手PENDING→STREAMING→终态、已有失败恢复SQL都只替换worker自己的metadata，并从既有消息保留这四个guide字段；worker传入的同名字段不能改写快照。普通非导购消息沿用原metadata替换语义。此处仅保存接收时偏好，不证明目录仍有效，候选搜索仍必须重新核对当前目录、商品、SKU和库存。

V16只新增表、唯一键、待协调索引和外键，不修改V1–V15、不回填旧消息。先应用迁移再部署新代码。应用回退须停用/排空新导购工作，保留表和所有消息；不得drop表或改写旧迁移。需要改变结构时另写前向迁移。外键阻止先单独物理删除被引用消息，未来保留期清理需另行设计按依赖顺序处理ledger和消息；本轮没有执行物理清理。共享/正式环境DDL的metadata lock、数据量和回退演练不由小型隔离库证据替代。

内部专项历史为`GuideTurnCommitIT`，最初结果与源码校验见`evidence/guide-turn-commit-{observations,summary,manifest}-20261024.json`；后续源码变更及重放以新`guide-chat-admission-manifest-20261024.json`为准。内部专项不调用Chat/Embedding、ES或业务HTTP；公开接线证据按其独立契约理解，不据此关闭Day54/G4/P0。
