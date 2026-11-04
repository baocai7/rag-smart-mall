# 索引清理候选预览读后的当前授权

2026-11-01，延续清理对账写后复核口径。GET `/api/v1/admin/catalog/index-cleanup-candidates` 原先只靠 JWT `maintenance:manage`，SQL 快照 `load` 先授权再校验 cursor/limit，读完列表后若另一事务提交撤权，仍可能把候选页交给已失权调用方。清理对账写本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B05 候选预览、默认 limit 10/最大 20，且预览不是删除授权。筛选先校验，非法额外 query/cursor/limit 400 且不访问仓储。读取改为独立 REQUIRES_NEW/REPEATABLE_READ/五秒只读短事务：当前 DB 平台维护权限通过后执行真实 `list`/`collect`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回页。缺失目标在撤权时 403 非 404。最终授权依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403，不调用列表 SQL。

新复核只缩小读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 cursor/limit/target 在授权前拒绝；当前授权不足在读取前拒绝；`list` 完成后撤权、改变身份；缺失 target 后撤权 403 非 404；读后授权依赖失败；当前认证缺失。检查异常分类。单元本身不证明数据库隔离。既有对账/恢复/受理项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `list`，在当前事务内完成后由另线程独立连接提交合成 `maintenance:manage` 撤销。请求应 403；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。索引观察由测试替身提供，不把真实 Elasticsearch 当作本项验收。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2055/230 类通过，26.949 秒/22:25:29，零失败/错误/跳过；新增七 unit。`ProductCleanupPreviewAuthorityHttpIT` 首轮 1/1 通过 16.98 秒/22:24:59。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 items 0，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `2915cbef2ebf4d3643ea5c1bfa19f7b5a2484ba06f4ecb6e6e8411f08191a69f`，证据 `evidence/product-cleanup-preview-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和读取 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
