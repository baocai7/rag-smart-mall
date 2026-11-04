# FAQ 列表读后的当前授权

2026-11-01，GET `/api/v1/admin/cs/faqs` 原先只靠 JWT `@PreAuthorize("hasAuthority('faq:manage')")`，解析筛选后直接 `findPage` 返回。SQL 完成后若另一事务提交撤权，自然重放仍可能把 FAQ 页交给已失权调用方。详情 GET 与写接口保持既有口径。本项只收紧列表返回前的授权窗口。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 productId/status 筛选、分页默认 1/20、上限 10000/100、ENABLED|DISABLED。筛选仍在授权前完成，非法参数 400 且不访问仓储。列表改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：当前 DB `faq:manage`（ACTIVE 用户 + ACTIVE 角色）通过后执行真实 `findPage`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回页。最终授权依赖错误 503 脱敏。成功 no-store。

成功角色范围保持 CUSTOMER_SERVICE/PLATFORM_ADMIN 等持有 `faq:manage` 的当前关系。新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法筛选在查询前拒绝；缺认证与当前授权不足在查询前拒绝；`findPage` 完成后撤权；读后身份改变；列表最终授权数据库失败。检查异常分类。单元本身不证明数据库回滚。

新增真实 HTTP IT。仓储 spy 委托真实 SQL `findPage`，在当前事务内完成后由另线程独立连接提交合成 `faq:manage` 撤销。请求应 403，不返回页；恢复权限后原列表 200。保留匿名 401、错误角色 403、非法 status 400、池满 503。

只有新合成容器/账户/`ai_faq` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1804/229 类通过，32.593 秒/17:19:01，零失败/错误/跳过；新增七 unit。`FaqListAuthorityHttpIT` 首轮 1/1 通过 16.29 秒/17:19:25。新行程 11 次 HTTP=2 登录+9 应用。列表读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、非法 status 400 保持。终态合成 FAQ 1，模型 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `21b8a7f0301cd7a960c597c6ab1f8510df96b14e45c55f923c13b6b3c7e7f0a1`，证据 `evidence/faq-list-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
