# 单品修复详情读后的当前授权

2026-11-01，延续单品修复列表读后复核口径。GET `/api/v1/admin/catalog/products/{productId}/index-repairs/{jobId}` 原先只靠 JWT `catalog:manage` 与 `index-job:manage` 及读前 `mayRepair`，随后直接返回命名空间绑定修复任务。查询完成后若另一事务提交撤权，自然重放仍可能把修复详情交给已失权调用方。预览/受理写、清理受理本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 B05 命名空间绑定详情与无 query。路径与筛选仍在服务前完成，非法 productId/jobId 或额外查询 400 且不访问仓储。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：校验通过后，再核当前 DB 运营/平台管理员与 `catalog:manage`+`index-job:manage`，真实 `find` 完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回任务。最终授权依赖错误 503 脱敏。成功 no-store。JWT 角色不符仍 403，不调用详情 SQL。缺失任务撤权时 403 非 404。

新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法路径在授权前拒绝；当前授权不足在查询前拒绝；`find` 完成后撤权、改变身份；缺失任务再撤权为拒绝而非 404；读后授权依赖失败；当前认证缺失。检查异常分类。单元本身不证明数据库回滚。既有商品绑定详情项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `find`，在当前事务内完成后由另线程独立连接提交合成 `catalog:manage`/`index-job:manage` 撤销。请求应 403，不返回任务；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1992/230 类通过，25.838 秒/21:42:10，零失败/错误/跳过；新增七 unit。`ProductRepairDetailAuthorityHttpIT` 首轮 1/1 通过 16.64 秒/21:41:40。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 jobId 997141001，productId 997141002，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `0ed85fb4fc335df4f12e06c802820382a39fbc9293d695458609a0a878ea4309`，证据 `evidence/product-repair-detail-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和详情 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对清理受理写或单品修复预览/写后剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
