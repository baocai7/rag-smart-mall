# B11 物流事件毫秒精度与自然重放

## 输入与行为

现有普通 `POST /api/v1/admin/fulfillment/shipments/{id}/events` 和模拟物流 `POST /api/v1/admin/fulfillment/shipments/{id}/mock-events` 接受 ISO Instant。`mall_shipment_event.event_time` 为既有 `DATETIME(3)`；服务在参数校验时统一 `truncatedTo(MILLIS)`，丢弃毫秒之后的部分，不舍入到下一毫秒。

例如 `2026-10-30T08:09:10.123456789Z` 与 `.123999999Z` 都规范为 `.123Z`。查重参数、与最新事件比较、新事件写入和首次响应使用同一值，避免数据库缩减精度后原请求不能重放。原本已对齐毫秒的输入不变；空值仍为校验失败。

| 条件 | 结果 |
| --- | --- |
| shipment/type/毫秒时间/location/description/visibility/source 全部相同 | 返回原事件及 `replayed=true`，200，无新行 |
| 只有毫秒之后的小数不同 | 按同一自然键重放 |
| 同毫秒但描述等其他自然键字段不同 | 允许新事件，201 |
| 原事件后已有更新事件，再重试原自然键 | 查重仍先于时间顺序校验，200 |
| 新事件规范后的时间早于最新事件 | 保留 422 / ERR-007，不插入 |
| 同一 shipment 上并发提交同毫秒的相同自然键 | 既有 shipment 行锁串行化；本轮实际 SQL 验证一条 201、一条 200、同 ID、一行 |

MALL 与 MOCK_LOGISTICS 仍是自然键的不同 source。普通入口当前双权限、Mock 当前管理员及 fulfillment 权限、仓库范围、写后/重放后复核、可见性及事件类型保持原约定，详见 `fulfillment-queue-event-authority-contract.md`。本轮没有修改 Controller、安全规则、SQL/DDL 或订单核心。

## 验证

- 独立基线 `6734f35aefa76dfe73be2306fd36ba8c6c11bdd4` 加三份自有源码；1349 个普通输入执行前冻结、执行后无漂移，当前三份源码与已测快照相同。并行 B21/知识/UI/V22 工作区修改未进入副本，不能据此宣称共享根全量通过。
- 首轮 60 项单测全过：新 8 个参数化方法、16 次执行，以及原授权 38 / Mock 门禁 6；7.845 秒。
- 首轮选定 8 项 `FulfillmentQueueIT` 全过：新 2、受影响旧 6；14.940 秒。新方法各循环两种 source，循环不另计 JUnit。测试实际落库精度、自然重放、同毫秒不同内容、旧键晚重放、早时间拒绝和两线程并发。
- 新场景为 MockMvc + 实际签名 Bearer、验签、RBAC、MySQL/Redis；部分旧回归使用注入 JWT principal。无真实登录或 TCP 应用请求，模型请求 0。旧用例真实 JDBC 写后独立连接撤权及回滚恢复也再次通过；唯一键异常回退仅单元分支验证。
- 本次具体运行审批仅覆盖新 MySQL/Redis、固定合成夹具、临时撤权恢复、四个合成缓存键、按固定 ID 清理夹具及新容器自动清理；禁止镜像拉取，没有使用现有业务库、真实凭证或正式 provider。

索引：`evidence/shipment-event-precision-validation-20261030.json`，原始日志、逐例结果、前后输入清单、三源字节包及 integrity 同前缀归档。60 与 8 分别报告，不并入旧阶段或其他聊天全量计数。

## 范围限制

本轮只规范两个 append 入口的新请求，不迁移历史行，不改自动领取/发货服务自身的时间戳。已有最终授权到提交/响应的窗口及外层事务继承限制保持。测试中的并发是隔离进程内线程和实际数据库行锁，不等同多实例验收。B11 整项、全角色 UI、正式数据/provider、独立质量容量及 P0/G4/G5 不由此关闭。
