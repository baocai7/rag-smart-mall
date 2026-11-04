# B21 订单支付保留时长

2026-10-30。管理页面 orderRetentionMinutes 初始 30，范围 5..120；原任务只使用部署属性 pendingPaymentTimeout，未读取版本化 sys_config。本项连接该参数与既有扫描取消消费者。

## 生效模型

沿用已有订单模型和公共 API §5.37：订单没有逐单冻结的支付期限，扫描按 `created_at <= scanNow - retention` 选择仍为 PENDING_PAYMENT 的订单。每批在选择任何订单之前，读取一次当前保留策略，再读取一次 Clock 并计算 cutoff；查询和每个订单行锁内复核使用同一个 cutoff。新参数作用于下一批扫描中的所有待支付订单，包括发布之前创建的订单。缩短可使这些订单在下一扫描符合取消条件，延长可保留尚未取消的订单；不复活已经取消的订单。

发布本身只提交版本/审计，不触发扫描、取消、库存释放或调度启停；enabled、扫描频率、批大小保持原部署配置。已开始的批次即使随后发布更长保留时间，也按原快照完成；下一批重新读取。该语义不是“创建订单时承诺固定支付期限”，不新增到期字段/倒计时承诺或回填历史。不能用当前参数重算并宣称旧订单从未具有不同的扫描规则。

超时取消仍复用 OrderLifecycleService：逐单锁定订单，复核状态/创建时间，再以系统身份同事务取消、释放预占、登记库存流水和状态变更。支付与取消沿用行锁唯一胜者，非待支付/已取消订单跳过，同订单不重复释放；一个订单失败仍继续剩余订单。读取配置或选单前依赖故障会终止该批，不回退到 30 或旧值、不先取消再补配置。

## 管理契约

GET/POST `/api/v1/admin/platform/order-payment-retention-settings`，固定非敏感键 `trade.pending-payment-retention`，审计 target_type=ORDER_PAYMENT_RETENTION_SETTINGS。POST 精确接受 confirmed=true、expectedVersion、orderRetentionMinutes 三字段，保留时长必须 JSON 整数 5..120。拒绝查询参数、额外/重复字段、尾随 JSON、字符串/浮点/溢出与越界。成功 200/no-store，非法 400，未认证 401，当前授权不足 403，版本冲突 409，依赖/损坏文档 503。

复用已有部署属性 `smart-mall.trade.order-timeout.pending-payment-timeout` / ORDER_TIMEOUT_PENDING_PAYMENT_TIMEOUT（application.yml 默认 30m）；不另设竞争默认来源。部署值也必须 5..120 整分钟，4m/121m/301s/带小数分钟等阻止启动。原先“任意正时长”的绑定范围明确收紧至页面支持范围。数据库 ACTIVE 版本优先；损坏、敏感标志或故障不伪装成缺省值。

当前 ACTIVE 未删管理员/config:manage、读后同 actor 授权与 ACTIVE 双读、写后授权、expectedVersion CAS、版本退役/插入与审计同事务，和先前 B21 参数一致。GET 给有效版本/部署默认及最近二十条历史。读取固定 JSON 列，不读任意配置键或 value_cipher。最后复核至 commit/响应的窗口以及 REQUIRED 外层事务限制保持，不能推断永久原子撤权。

无新 DDL、迁移或既有库操作；前端发布与风险说明接线、真实调度时钟/正式容量、多实例与系统 Gate 单独验收。

## 验证设计

新单元覆盖管理文档/范围/最终授权、部署范围、每批一次快照/相同 cutoff/下一批新值、配置故障先于任何选单、单订单异常隔离。新集成场景以真实治理 HTTP/认证/MySQL/Redis发布，固定测试时钟与明确订单/预占夹具，直接调用真实调度方法；仓储 spy 委托真实 SQL，仅在选单结束后持有屏障，便于期间另 HTTP 发布。

检查默认30、延至120、缩至5、精确边界取消/差1ms仍保留、发布不立即取消、批次内发布后仍按旧cutoff取消、下一批新值、损坏配置/池耗尽不选单、不重复释放、已付订单保留、审计拒写回滚、并发CAS、撤权及历史20。自动调度初始延迟拉长，未证明墙钟触发频率；新订单为明确SQL夹具，不把该场景说成新checkout覆盖。另重跑已有生命周期支付/取消竞争、完整购物与上次引用场景，平台最终授权扩第六类。

## 2026-10-30 固定输入结果

首轮独立 unit 快照 1615 项全过（30.834 秒，19:06:54），当时尚无新 HTTP 类和第六授权参数；不与最终数量相加。最终独立快照 `/private/tmp/backend-order-retention-final-20261030` 首轮全过：1615 unit/219 类、11 相关 IT/5 类，02:25，19:11:11 完成。新增 30 unit/4 类及一个 HTTP IT，旧生命周期七项包含真实支付与超时取消并发唯一胜者。

新治理场景 51 次应用 HTTP 含四登录，真实调度方法与 SQL 保证 11 个订单最终 9 CANCELLED、1 PAID、1 PENDING_PAYMENT；九条 RELEASE/九条 SYSTEM 状态变更，actor_user_id NULL，剩余 reserved_qty=4。默认/长短值、精确边界/差1ms、在途批次一致 cutoff、下批新值、发布不取消、坏配置/池耗尽不选单、不重复释放均通过。最终 v24/24 审计/历史20；模型 HTTP 零。

六类当前授权回归 64 HTTP，六组读后撤权/六组审计后撤权回滚/六组读取期间发布冲突，最终十二版本/十二审计。上次引用 70 与完整购物 155 为旧回归，四场景共 340 次 TCP HTTP 观察；七项旧 MockMvc/SQL 生命周期用例单列，不加到此观察数。旧引用本机合成 Chat/Embedding5/11、购物15/45，不能说整个命令模型零；无外部 provider。

16 自有 Java（12 新4改）、1470 输入复制前后稳定；当前41声明输入/6数据证据与快照1453/6均 HASHES_MATCH，17 配置/资源/seed 单列哈希。V1–V22、三 POM、原 Embedding 客户端不变，Security 只新增本参数精确 GET/POST 路由；其余两个生产修改为 OrderTimeoutJob/OrderTimeoutProperties，另一既有修改为平台授权测试。待批 Embedding 超时补丁未应用。

证据 `evidence/order-payment-retention-settings-*20261030.json`，主 manifest SHA256 `ad7577b45c772f7110f05f8d7d706d53f903c4a0ec60e6b82d582cb82140dffb`，快照 manifest `a31d38cef58c712fbaf7273f9d30a3882f4d8222832c373a664f40b499d83065`。哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；无安装、新 DDL、既有业务库迁移、前端接线、真实秘密、提交推送或部署。下一项只读核对 B21 原相似度/两路 topK 配置的真实消费者与单回答一致性，继续后端开发。
