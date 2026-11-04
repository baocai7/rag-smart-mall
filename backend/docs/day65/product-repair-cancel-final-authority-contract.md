# 单品修复取消写后的当前授权

2026-11-01，延续单品修复详情读后复核口径。POST `/api/v1/admin/catalog/products/{productId}/index-repairs/{jobId}/cancel` 原先只靠 JWT `catalog:manage` 与 `index-job:manage` 及写前 `mayRepair`，随后直接 `terminate` 并审计。写入完成后若另一事务提交撤权，自然重放仍可能把 CANCELLED 交给已失权调用方并留下已提交取消。预览/受理写/发布、清理受理本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 POST 保留 B05 确认词 `confirmed:true`、商品绑定 PENDING/BUILDING/READY 可取消、CANCELLED 幂等。路径与请求体仍在服务前完成，非法 productId/jobId/额外 query/确认词 400 且不访问仓储。写入改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB 运营/平台管理员与 `catalog:manage`+`index-job:manage` 通过后执行真实 `terminate`/`audit` 或 CANCELLED replay，完成后再复核同一 actor 当前资格，包括空 Optional。权限撤销或身份改变抛 403，终止与审计同事务回滚，不返回 CANCELLED；缺失任务撤权时 403 而非 404。最终授权依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403，不调用写入 SQL。

新复核只缩小写后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法路径在授权前拒绝；当前授权不足在写入前拒绝；`audit` 完成后撤权、改变身份；缺失任务后撤权为 403 非 404；写后授权依赖失败；当前认证缺失。检查异常分类。单元本身不证明数据库回滚。既有商品绑定幂等取消项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `audit`，在当前事务内完成后由另线程独立连接提交合成 `catalog:manage`/`index-job:manage` 撤销。请求应 403，任务仍 PENDING；恢复权限后原快照 200 CANCELLED。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2006/230 类通过，27.461 秒/21:52:44，零失败/错误/跳过；新增七 unit。`ProductRepairCancelAuthorityHttpIT` 首轮 1/1 通过 16.82 秒/21:52:12。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且任务仍 PENDING；恢复后 POST 200 CANCELLED，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 jobId 997161001，productId 997161002 CANCELLED，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `1fc8dc118a479298cba08d4dc62607b8b9902284f118e219a613d8673bd40d2b`，证据 `evidence/product-repair-cancel-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和写入 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理受理写/恢复或单品修复预览/受理写/发布剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
