# FAQ 审批写后的当前授权

2026-11-01，延续提交写后复核口径。POST `/api/v1/admin/cs/faqs/{faqId}/versions/{versionId}/approve` 原先只靠 JWT `@PreAuthorize("hasAuthority('faq:manage')")`，校验编号后直接 `findDetail` 并 `approveAndEnqueue`。SQL 完成后若另一事务提交撤权，自然重放仍可能把审批结果与知识入队交给已失权调用方。列表/详情 GET 与 FAQ 创建/草稿/更新/提交写后授权保持既有口径。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 POST 保留乐观版本、作者不可自审、知识版本与索引作业入队。校验仍在授权前完成，非法参数 400 且不访问仓储。审批改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `faq:manage`（ACTIVE 用户 + ACTIVE 角色）通过后读取待审版本并执行真实 `approveAndEnqueue`，写入完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，审批标记、知识版本、索引作业与审批审计同事务回滚，不返回已审详情。FAQ 查无也先复核再 404。最终授权依赖错误 503 脱敏。成功 no-store。

成功角色范围与自审冲突保持。新复核只缩小写后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法字段在写入前拒绝；缺认证与当前授权不足在写入前拒绝；`approveAndEnqueue` 完成后撤权、改变身份；FAQ 查无后撤权须 403 而非 404；审批最终授权数据库失败。检查异常分类。单元本身不证明数据库回滚。

在既有 FaqListAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `approveAndEnqueue`，在当前事务内完成写入后再由另线程独立连接提交合成 `faq:manage` 撤销。请求应 403，审批人仍为空；FAQ 查无后撤权同样 403。恢复权限后原审批 202。保留匿名 401、错误角色 403、作者自审 409、查无 404、非法编号 400。

只有新合成容器/账户/`ai_faq` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1845/229 类通过，24.266 秒/18:01:41，零失败/错误/跳过；新增七 unit。`FaqListAuthorityHttpIT` 首轮 1/1 通过 17.03 秒/18:02:10。新行程 61 次 HTTP=3 登录+58 应用。审批写后独立撤权 403 且审批人为空；FAQ 查无后撤权 403 而非 404；恢复后 POST 202，匿名 401、错误角色 403、自审 409、查无 404、非法编号 400 保持。终态合成 FAQ 3、已审版本 2，模型 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `0289b8ea7a17e4edfc42a7cbe2fd2f221143b552131a25a79d3b9ee1cbf13fce`，证据 `evidence/faq-approve-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和审批 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
