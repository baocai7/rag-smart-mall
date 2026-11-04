# 商品重建预览读后的当前授权

2026-11-01，延续工作台快捷入口读后复核口径。GET `/api/v1/admin/catalog/index-rebuilds/preview` 原先只靠 JWT `maintenance:manage` 与读前 `mayManage`，随后直接返回最坏预留。目录计数完成后若另一事务提交撤权，自然重放仍可能把预览交给已失权调用方。列表/详情/受理写、清理与单品修复本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B05 最坏预留、无 query、执行未启用 503。筛选仍在服务前完成，额外 query 400 且不访问仓储。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：JWT 通过后，再核当前 DB 平台管理员与 `maintenance:manage`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回预览。最终授权依赖错误 503 脱敏。成功 no-store。JWT 角色不符仍 403，不调用目录计数。

新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：当前授权不足在计数前拒绝；计数完成后撤权、改变身份；最终授权数据库失败；读后授权依赖失败；当前认证缺失；请求身份与当前主体不一致。检查异常分类。单元本身不证明数据库回滚。既有最坏预留项保持。

新增真实 HTTP IT。目录计数 spy 委托真实 `projectionCounts`，在当前事务内完成后由另线程独立连接提交合成 `maintenance:manage` 撤销。请求应 403，不返回预览；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1929/230 类通过，25.184 秒/20:57:50，零失败/错误/跳过；新增七 unit。`ProductRebuildPreviewAuthorityHttpIT` 首轮 1/1 通过 16.37 秒/20:57:18。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 activeGeneration 1，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `75551d6a06d6a0342394d7e0624f876a81e52fde709e4a5d3f97079f7f496c9b`，证据 `evidence/product-rebuild-preview-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对商品重建列表/详情或受理写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
