# Day 64 · 核心链路 SQL 与性能基线

首轮覆盖 JDBC Repository 读取：目录分页、搜索商品卡批量补齐、商品详情、购物车、订单分页。该首轮不包含 HTTP、认证、Redis、ES、模型调用或并发容量，不作为生产 SLA。后续真实 HTTP 与资源边界切片见下节。

## 复现

需要 Java 21、Maven 3.9+ 和 Docker。测试新建独立 MySQL 8.0.36 容器，生成合成数据，结束后清理该容器及其数据；不读取开发数据库配置或使用真实凭据。

从 `backend/` 执行：

```bash
mvn -o -pl smart-mall-app test-compile failsafe:integration-test failsafe:verify \
  -Dit.test=CoreReadPathBaselineIT \
  -Dsmartmall.perf.output=target/performance/core-read-latest.json
```

数据固定为 10,000 商品、30,000 SKU/库存/规格行、10,000 文件/商品媒体、100 条购物车行、1,000 订单/3,000 订单行。每个路径预热 5 次、顺序测量 30 次；p50/p95 使用升序样本的 nearest-rank 分位数。包含 JDBC SQL 捕获开销，不能将单次本地比较推广为生产性能提升比例。

测试先在 V14 上加载数据，再应用最新迁移并验证文件行数；因此 V15 索引在已有 10,000 条合成文件上创建。读取阶段使用 HikariCP（最大 10、最小空闲 2），本切片不进行连接池并发饱和测试。

## 已发现与修复

- 原目录列表的 SQL 往返为 2 次，但 `EXPLAIN ANALYZE` 显示封面和默认 SKU 子查询各执行 10,000 次后才取 20 条。现在先筛选、排序和物化页面 ID，再计算该页展示字段。无价格条件的默认目录不再先聚合全部 SKU；价格排序/筛选继续基于完整匹配集的最低有效 SKU 价格。
- 原订单行使用 `object_key` 查文件，但既有唯一索引以 `bucket` 开头，单独按 key 无法有效定位。V15 新增 `(object_key,deleted_at,id)` 普通索引，保留跨桶选择最小未删除文件 ID 的语义。原计划每个订单行平均扫描约 2,970 条主键记录，修复后使用新索引定位 1 条。
- 当前路径 SQL 次数分别为 2、1、5、2、3，测量中无额外逐条 SQL 往返。固定 SQL 次数仍可能隐藏数据库内部重复工作，必须结合实际执行计划检查。

## 证据

`evidence/` 保留修改前、仅目录改动、最终改动三个阶段的原始样本、SQL、参数、JSON EXPLAIN 与实际 EXPLAIN ANALYZE；最终阶段另保留空库建索引与已有数据升级两次观测。`manifest.json` 记录证据及最终相关源文件的 SHA-256。参数均为固定合成 ID，不含真实用户或凭据。

## 后续真实 HTTP 与资源边界

`CoreHttpBaselineIT` 复用 `CorePerformanceDataset`，经回环 TCP 请求真实应用、JWT 验证、MySQL 和 Redis，记录目录、详情、购物车、订单列表、字典和管理员预算 6 条读取路径。每路径预热 5 次/测量 30 次，另用 8 客户端完成 160 次混合读取；均验证响应内容，全部 340 次测量请求成功。没有模拟业务服务或访问真实 provider，商品图片仅检查引用路径，不下载 MinIO 内容。

```bash
mvn -o -pl smart-mall-app test-compile failsafe:integration-test failsafe:verify \
  -Dit.test=CoreHttpBaselineIT,HttpResourceBoundariesIT
```

`HttpResourceBoundariesIT` 使用单独的 3 连接测试池和既有 3 秒获取超时，验证满池故障与恢复、热缓存不借数据库连接、字典过期/损坏修复、同 JWT 撤权生效，以及 20 个真实 HTTP 搜索请求恰好放行 5 个。限流场景仅检索服务为合成桩，Redis/Controller/过滤器/HTTP 均真实；该场景不声明 ES 性能。

实测修复：RBAC/字典缓存查询不再包在数据库事务中，只读事务移至数据库 Repository。冷缓存鉴权遇到连接资源不可用时稳定返回脱敏 503；非法 JWT 继续 401、撤权继续 403。新版过滤链使用可控鉴权异常标记，避免服务异常被框架重新抛出后进入错误页的 401。

HTTP 原始数据、资源故障前后状态和源码 hash 见 `evidence/*http*20261022*`。暖缓存有限闭环测量不代表生产吞吐容量。Day 64 继续结算/下单等写链路及 AI 首 token/延迟基线，尚未整体关闭。

## 结算与下单写链路

`OrderWriteHttpBaselineIT` 使用相同 1 万商品数据，经真实 HTTP/JWT、MySQL 和 Redis 测量 1、20、100 条购物车明细的预览、建单和同键重放。每场景预热 5 次、测量 30 次，补齐购物车不计入计时；另同时发出 8 个同键请求，验证 1 次创建、7 次重放和唯一订单 ID。全部业务调用真实执行，Repository spy 仅记录 SKU 事实读取调用次数，因此包含 spy 开销。

```bash
mvn -o -pl smart-mall-app test-compile failsafe:integration-test failsafe:verify \
  -Dit.test=OrderWriteHttpBaselineIT,CheckoutPreviewIT \
  -Dsmartmall.perf.write-output=target/performance/order-write-http.json
```

SKU 事实从逐条 SQL 改为去重后分批读取，每批最多 500 个 ID；1/20/100 条场景均只读一批。逐条校验价格、商品/SKU/分类状态和 SKU 归属，库存仍在事务内按既有顺序加锁并重新核验，订单与库存流水、地址快照和 Outbox 保持同一事务。库存预占、订单项写入仍随明细数增长，本次不声称整条建单只有固定 SQL 次数。

测试同时核对合计 106 张新增订单、4,335 条订单项/库存流水、4,335 件预占库存、106 条 ORDER Outbox 和空购物车；另验证跨 500 边界、重复/缺失 ID、封面快照和禁用仓库库存排除。`CheckoutPreviewIT` 的变更后冲突用例检查价格、禁用/软删除 SKU、下架商品、禁用分类和 SKU 归属变化均拒绝建单，购物车与预览保留且无半写入。原始延迟和源码 hash 归档为 `evidence/order-write-*20261022.json`；本机暖缓存结果不表示生产 SLA 或支付链路验收。

## AI HTTP/SSE 延迟补证（2026-10-23）

Docker 恢复后，`RagHttpStreamIT` 12/12 通过，原有单调计时实现经真实应用回环 HTTP/SSE、临时 MySQL/Redis 和本地合成 Chat provider 验证。每次调用核对消息、引用与 `ai_trace` 的首 token/生成/总耗时；检索端仍为合成 fixture，不测 ES/Embedding。

```bash
mvn -o -pl smart-mall-app test-compile failsafe:integration-test failsafe:verify \
  -Dit.test=RagHttpStreamIT \
  -Dsmartmall.perf.rag-output=target/performance/rag-sse-http.json
```

执行需依运行时审批创建、写入并清理本轮隔离测试容器及数据。正式测量30次、预热5次：客户端首内容token p50/p95为107.218/115.658ms，done为203.059/222.755ms，0错误。provider在首内容token前等待80ms、DONE前再等待80ms；结果仅用于验证计时和传输，不代表真实provider、容量或SLA。原始样本、脱敏测试摘要与源码hash见`evidence/rag-sse-*20261023.json`，系统P0 Gate仍未关闭。
