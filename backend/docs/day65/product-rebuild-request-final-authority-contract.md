# 商品重建受理写后的当前授权

2026-11-01，延续商品重建详情读后复核口径。POST `/api/v1/admin/catalog/index-rebuilds` 原先只靠 JWT `maintenance:manage` 与写前 `mayManage`，随后直接插入任务、绑定世代并审计。写入完成后若另一事务提交撤权，自然重放仍可能把 PENDING 任务交给已失权调用方并留下已提交的重建。取消/发布、清理与单品修复本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 POST 保留 B05 幂等键、确认词 `REBUILD` 与预览上限。请求体仍在服务前完成，非法 JSON/额外 query 400 且不访问仓储；`command==null` 在授权前拒绝。写入改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB 平台管理员与 `maintenance:manage` 通过后执行真实 `insert`/`bind`/`audit` 或幂等 replay，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，插入、绑定与审计同事务回滚，不返回 PENDING。最终授权依赖错误 503 脱敏。成功 202 no-store。JWT 角色不符仍 403，不调用写入 SQL。

新复核只缩小写后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：空命令在授权前拒绝；当前授权不足在写入前拒绝；`audit` 完成后撤权、改变身份；幂等 replay 后撤权；写后授权依赖失败；当前认证缺失。检查异常分类。单元本身不证明数据库回滚。既有绑定/审计/冲突项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `audit`，在当前事务内完成后由另线程独立连接提交合成 `maintenance:manage` 撤销。请求应 403，任务行回滚为 0；恢复权限后原快照 202 PENDING。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1950/230 类通过，24.392 秒/21:14:19，零失败/错误/跳过；新增七 unit。`ProductRebuildRequestAuthorityHttpIT` 首轮 1/1 通过 16.27 秒/21:13:50。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且任务回滚 0；恢复后 POST 202 PENDING，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 jobCount 1，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `75d0c6c4474879fc12f548a4802ef86e889e8db9e2fb361c13e6011d89b18b93`，证据 `evidence/product-rebuild-request-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和写入 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对商品重建取消/发布写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
