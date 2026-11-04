# FAQ 提交写后的当前授权

2026-11-01，延续草稿更新写后复核口径。POST `/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/submit` 原先只靠 JWT `@PreAuthorize("hasAuthority('faq:manage')")`，校验编号后直接 `submit` 把 DRAFT 改为 PENDING_REVIEW。SQL 完成后若另一事务提交撤权，自然重放仍可能把待审状态交给已失权调用方。列表/详情 GET 与 FAQ 创建/草稿/更新写后授权保持既有口径。审批本项不覆盖。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 POST 保留乐观版本与 DRAFT→PENDING_REVIEW。校验仍在授权前完成，非法参数 400 且不访问仓储。提交改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `faq:manage`（ACTIVE 用户 + ACTIVE 角色）通过后执行真实 `submit`，写入完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，状态改写、FAQ 版本号与提交审计同事务回滚，不返回 PENDING_REVIEW。FAQ 查无也先复核再 404。最终授权依赖错误 503 脱敏。成功 no-store。

成功角色范围保持。新复核只缩小写后窗口，不新增路由/DDL/字段，不改变审批。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法字段在写入前拒绝；缺认证与当前授权不足在写入前拒绝；`submit` 完成后撤权、改变身份；FAQ 查无后撤权须 403 而非 404；提交最终授权数据库失败。检查异常分类。单元本身不证明数据库回滚。

在既有 FaqListAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `submit`，在当前事务内完成写入后再由另线程独立连接提交合成 `faq:manage` 撤销。请求应 403，不返回 PENDING_REVIEW，对应版本仍为 DRAFT；FAQ 查无后撤权同样 403。恢复权限后原提交 200。保留匿名 401、错误角色 403、查无 404、非法编号 400。

只有新合成容器/账户/`ai_faq` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1838/229 类通过，24.882 秒/17:55:21，零失败/错误/跳过；新增七 unit。`FaqListAuthorityHttpIT` 首轮 1/1 通过 16.83 秒/17:55:48。新行程 51 次 HTTP=2 登录+49 应用。提交写后独立撤权 403 且版本仍为 DRAFT；FAQ 查无后撤权 403 而非 404；恢复后 POST 200，匿名 401、错误角色 403、查无 404、非法编号 400 保持。终态合成 FAQ 3、待审版本 2，模型 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `47cd311ef616647b40d6d888ed039ebbf26a5a42011214bbfb4263e67d927c4d`，证据 `evidence/faq-submit-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和提交 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
