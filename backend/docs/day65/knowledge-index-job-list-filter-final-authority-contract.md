# 知识索引任务列表过滤先解析与读后当前授权

2026-11-01，延续平台告警列表过滤先解析口径。GET `/api/v1/admin/knowledge/jobs` 原先先查当前 `knowledge:manage` 再解析 versionId/status/stage/page/size。非法过滤会打到授权查询。详情/重试原先也先授权再解析 jobId；缺失任务在撤权时原先 404。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留知识索引任务队列且不是删除授权。过滤与分页先规范化：未知枚举或越界 400，且不访问仓储/授权。读取保持独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务：当前 DB 知识索引任务权限通过后执行真实 `findPage`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回列表。列表依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403。详情/重试 jobId 先解析；缺失任务在撤权时 403 非 404。

新复核只缩小解析/读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 status/stage/page/size/versionId 在授权前拒绝；非法 jobId 在详情/重试授权前拒绝；缺失详情后撤权 403 非 404。检查异常分类。单元本身不证明数据库隔离。既有重试项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `findPage`，完成后由另线程独立连接提交合成 `knowledge:manage` 撤销。请求应 403；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2083/230 类通过，28.273 秒/22:45:18，零失败/错误/跳过；新增七 unit。`KnowledgeIndexJobListFilterAuthorityHttpIT` 首轮 1/1 通过 18.07 秒/22:44:45。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 total 1，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `c8fd2f60c914036fd4059a5da75453da371ccf122e1b7dc1dbbd42a26b46eeb0`，证据 `evidence/knowledge-index-job-list-filter-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
