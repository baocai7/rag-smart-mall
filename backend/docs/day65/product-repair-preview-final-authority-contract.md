# 单品修复预览读后的当前授权

2026-11-01，延续单品修复发布写后复核口径。GET `/api/v1/admin/catalog/products/{productId}/index-repairs/preview` 原先只靠 JWT `catalog:manage` 与 `index-job:manage` 及读前 `mayRepair`，随后直接读已发布代数、目录快照与投影计数。读完后若另一事务提交撤权，仍可能把预览交给已失权调用方。清理受理写/恢复、修复受理写本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B05 商品绑定修复预览、已发布代数与当前模型指纹对齐。路径仍在服务前完成，非法 productId/额外 query 400 且不访问仓储。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务：当前 DB 运营/平台管理员与 `catalog:manage`+`index-job:manage` 通过后执行真实 `publishedGeneration`/`snapshot`/`projectionCounts`，完成后再复核同一 actor 当前资格，包括空 Optional。权限撤销或身份改变抛 403，不返回预览；缺失商品撤权时 403 而非 404。最终授权依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403，不调用读取 SQL。平台管理员 `previewRepair` 同步改为读后 `mayManage` 复核。

新复核只缩小读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法路径在授权前拒绝；当前授权不足在读取前拒绝；`projectionCounts` 完成后撤权、改变身份；缺失商品后撤权为 403 非 404；读后授权依赖失败；当前认证缺失。检查异常分类。既有预算与运营员预览项保持。

新增真实 HTTP IT。目录 `snapshot` spy 委托真实 SQL，在当前事务内完成后由另线程独立连接提交合成 `catalog:manage`/`index-job:manage` 撤销。请求应 403；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2020/230 类通过，27.635 秒/22:03:26，零失败/错误/跳过；新增七 unit。`ProductRepairPreviewAuthorityHttpIT` 首轮 1/1 通过 17.08 秒/22:02:52。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 productId 997181001，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `3716423f0acf49ea8d15752d8dc2e95e2b093b2555e8330f60bc77710b6495d6`，证据 `evidence/product-repair-preview-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和读取 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理受理写/恢复或单品修复受理写剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
