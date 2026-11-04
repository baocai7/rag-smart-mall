# 模型预算快照读当前授权

2026-11-02，延续用户角色替换缺失口径。GET `/api/v1/admin/platform/model-budget` 原先仅 JWT `config:manage`，Redis 快照后不再核当前 DB 权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，并以同 actor 当前 DB `config:manage` 复核：快照后撤权 403。设置读写路径保持既有 `mayManage`。不触待批 Embedding。本项不改预算限额发布或其它平台配置写路径语义。

## 行为

既有 GET 保留模型预算计数快照且不是删除授权。读取保持独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务：当前 DB `config:manage` 通过后，真实 Redis `snapshot` 再复核同一 actor。撤权或身份改变 403 且不返回计数。依赖错误 503。JWT 角色不符仍 403。匿名 401。响应 `Cache-Control: no-store`。池满时即使 RBAC 缓存仍热也走 DB 复核，不再把预算读当缓存命中。

新复核只缩小模型预算快照读窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在快照前拒绝；伪造权限在快照前拒绝；仍授权快照成功；快照后撤权 403；快照后身份改变 403；授权库失败 503；快照依赖失败 503。检查异常分类。单元本身不证明数据库隔离。既有设置发布 HTTP 保持。

新增真实 HTTP IT。Redis 快照 spy 后由另线程独立连接提交合成 actor `config:manage` 撤销。请求应 403；恢复权限后快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503。设置 GET 仍 200。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2479/256 类通过，31.270 秒/13:08:56，零失败/错误/跳过；新增七 unit。`ModelBudgetSnapshotAuthorityHttpIT` 修齐后 1/1 通过 16.12 秒/11:20:15。新行程 10 次 HTTP=2 登录+8 应用。快照后独立撤权 403；恢复后快照 200，匿名 401、错误角色 403、暖 JWT 403、池满 503 保持。终态 chatLimit 2、embeddingLimit 3、readAfterRevocation true，模型调用 0。

7 自有 Java（2 生产修改、5 测试）、当前 32 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `408ec05824b761f2a369ca31692666e44430ce7cf02bc087bf1bd49191e6e4cf`，证据 `evidence/model-budget-snapshot-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
