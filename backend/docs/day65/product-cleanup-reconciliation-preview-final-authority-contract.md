# 索引清理对账预览读后的当前授权

2026-11-01，延续清理候选预览读后复核口径。GET `/api/v1/admin/catalog/index-cleanups/{taskId}/reconciliation-preview` 原先只靠 JWT `maintenance:manage` 及详情读后核权，随后直接观察索引元数据并返回。观察完成后若另一事务提交撤权，仍可能把 INDEX_ABSENT/UUID_REPLACED 交给已失权调用方。清理对账写本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B05 缺席/替换观察且不是删除授权。路径先校验，非法额外 query/taskId 400 且不访问仓储。读取：当前 DB 平台维护权限通过后执行真实 `detail`/`inspect`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回观察。缺失任务在详情层撤权时 403 非 404。最终授权依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403，不调用观察。

新复核只缩小读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 id 在授权前拒绝；当前授权不足在观察前拒绝；`inspect` 完成后撤权、改变身份；详情层撤权不进入观察；读后授权依赖失败；当前认证缺失。检查异常分类。单元本身不证明数据库隔离。既有对账写/候选预览项保持。

新增真实 HTTP IT。库存 spy 委托观察完成后由另线程独立连接提交合成 `maintenance:manage` 撤销。请求应 403；恢复权限后原快照 200 INDEX_ABSENT。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。索引观察由测试替身提供缺席结果，不把真实 Elasticsearch 当作本项验收。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2062/230 类通过，28.017 秒/22:30:57，零失败/错误/跳过；新增七 unit。`ProductCleanupReconciliationPreviewAuthorityHttpIT` 首轮 1/1 通过 17.86 秒/22:30:26。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200 INDEX_ABSENT，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 taskId 997241001，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `7f5f38ecc35cf601df56fac28ddd8487a043b8d082c297405d2a88142593e0a4`，证据 `evidence/product-cleanup-reconciliation-preview-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
