# B01 商品运营授权待办明细契约

`GET /api/v1/admin/dashboard?view=tasks&metric=CATALOG_REVIEW&page=1&size=10`为本切片入口，继续使用已有JWT、数据库角色/权限及已认证dashboard路径，成功200/no-store。本契约描述商品运营的三类指标；2026-10-25后续平台告警扩展另见dashboard-platform-tasks-contract.md，客服扩展另见dashboard-support-tasks-contract.md，履约后续见dashboard-fulfillment-tasks-contract.md。

| metric | 工作角色 | 所需权限 | 与已有计数完全相同的筛选 |
|---|---|---|---|
| CATALOG_REVIEW | PRODUCT_OPERATOR | catalog:manage | mall_product未软删且PENDING_REVIEW |
| PRODUCT_INDEX_FAILURES | PRODUCT_OPERATOR | catalog:manage和index-job:manage | ops_index_job为PRODUCT_UPSERT/PRODUCT_DELETE且FAILED |
| KNOWLEDGE_INDEX_FAILURES | PRODUCT_OPERATOR | knowledge:manage和index-job:manage | ops_index_job为KNOWLEDGE_INDEX/KNOWLEDGE_DELETE且FAILED |

三类计数与明细共用`DashboardTaskReadSql`筛选片段；RETRY_WAIT/SUCCEEDED/CANCELLED及FULL_REBUILD不混入失败列表。失败任务本身没有软删过滤，关联商品已软删的失败任务仍保留，与原计数口径一致；这不保证关联业务资源仍可打开。

单一平台管理员即使拥有相应权限，也不借此取得其他工作角色的明细；明确兼任PRODUCT_OPERATOR时可按逐项权限读取。商品运营目录/索引是该工作角色的全局工作区，不臆造按创建人私有的owner过滤。JWT自报角色不扩权。客服、履约、消费者或缺任一权限均403；无身份401。这里只读元数据，不授予审核、重试、发布、删除或其他业务动作权限。

## 参数与分页

- 只接受view、metric、page、size，各最多一个；view必须是tasks，metric必须为上表精确大写值。
- page默认1，范围1–200；size默认10，范围1–50。仅接受无前导零的正十进制整数字符串，最大offset9950。
- 不接受客户端userId/warehouseId/status或其他筛选，重复参数、未实现metric、未知/注入式值、越界或非法数字均400。
- 返回generatedAt、metric、total、page、size及items；每项为字符串id/resourceId、taskType、status、updatedAt、可选errorCode和服务端固定route。
- 按updated_at DESC、id DESC稳定排序；total和当前页在同一只读REPEATABLE_READ事务中查询。权限检查先于查询事务，未授权不访问明细仓储。不同HTTP请求之间不冻结业务变化，不能把跨页多次请求当作统一快照。
- 超过末页时200、items为空但保留真实total；查询或取连接失败503/ERR-009，不返回伪成功的空页或total=0。

## 输出与动作边界

产品待审核route为`/catalog/products/{resourceId}`；商品和知识索引任务分别指向`/index-sync`与`/knowledge/jobs`，没有为前端尚未支持的jobId查询参数编造深链。目标页面及业务API仍须独立检查当前权限与状态。

SQL不选择商品标题、知识正文、job_no、requested_by或error_message。只读取error_code并映射白名单：EMBEDDING_UNAVAILABLE、INDEX_UNAVAILABLE、MODEL_QUOTA_EXHAUSTED、MODEL_DAILY_CALL_LIMIT、WORKER_TIMEOUT、LEASE_EXPIRED、KNOWLEDGE_SOURCE_DISABLED；未知/空值统一INDEX_JOB_FAILED。查询结果类型、状态、ID或错误码不合契约时失败封闭，不外传不可信投影。

本次只交付商品运营三类待办；履约、客服与平台后续独立契约均已补，不能用本列表代替其范围校验。没有修改迁移、前端或触发模型/外部任务。

## 验证与当前编译阻塞

最新共享源码快照的编译失败来自另一聊天未完成的导购历史投影（GuidePlanSnapshot.Card方法解析及RagMessageView构造参数不一致）。本轮未修改、回滚或覆盖这些文件。

专项兼容性验证采用保留的2026-10-24 23:36已通过依赖快照，叠加本轮商品待办源码与必要测试。测试结论只适用于这份明确绑定的快照，**不能证明当前共享工作区已编译通过或完成系统验收**。原始当前源码失败构建及基线验证分别保留输入hash和日志记录。

专项包括服务权限/参数/失败封闭单测、既有计数/健康/快捷入口及架构回归，以及真实HTTP、隔离MySQL/Redis的分页/状态筛选/计数一致性、逐项权限变化与数据库故障恢复。权限变化是在隔离库临时更改权限码并显式失效合成用户缓存的夹具，不等同生产权限定义变更或全局即时撤权验收。

证据见`evidence/dashboard-product-tasks-{http,summary,build-inputs,manifest,freshness}-20261025.json`。商品运营待办、其他工作区明细、前端接入、当前导购编译修复、正式provider/索引数据与系统P0仍各有独立边界。
