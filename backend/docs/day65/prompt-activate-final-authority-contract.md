# Prompt 激活写后的当前授权

2026-11-01，延续草稿写后复核口径。POST `/api/v1/admin/ai/prompt-versions/{versionId}/activation` 原先只靠 JWT `@PreAuthorize("hasAuthority('config:manage')")`，解析编号后直接 `activate`。SQL 完成后若另一事务提交撤权，自然重放仍可能把 ACTIVE 正文交给已失权调用方。模型/模板/版本 GET 与草稿 POST 保持；不触待批 Embedding 客户端/安全匹配。

## 行为

既有 POST 保留仅 DRAFT/RETIRED 可激活、当前 ACTIVE 幂等、作者不得自审。编号仍在授权前完成，非法参数 400 且不访问仓储。写入改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `config:manage`（ACTIVE 用户 + ACTIVE `PLATFORM_ADMIN`）通过且与请求 actor 一致后执行真实 `activate`，写入完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，激活、旧 ACTIVE 退役与激活审计同事务回滚，不返回 ACTIVE。版本查无也先复核再 404。最终授权依赖错误 503 脱敏。成功 no-store。自审仍 422。

成功角色范围保持持有 `config:manage` 的当前 PLATFORM_ADMIN 关系，且不得为该版本 created_by。新复核只缩小写后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法编号在写入前拒绝；缺认证与当前授权不足在写入前拒绝；`activate` 完成后撤权、改变身份；版本查无后撤权须 403 而非 404；激活最终授权数据库失败。检查异常分类。单元本身不证明数据库回滚。既有模型/模板/版本列表、草稿哈希与自审项保持。

在既有 PromptModelsAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `activate`，在当前事务内完成后由另线程独立连接提交合成 `config:manage` 撤销。请求应 403，目标仍 DRAFT；版本查无后撤权同样 403。恢复权限后原草稿由第二 PLATFORM_ADMIN 审阅者 200。保留匿名 401、错误角色 403、作者自审 422、查无 404、非法编号 400。

只有新合成容器/账户与参考 `ai_prompt_version` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1880/229 类通过，24.180 秒/20:18:17，零失败/错误/跳过；新增七 unit。`PromptModelsAuthorityHttpIT` 首轮 1/1 通过 16.74 秒/20:17:46。新行程 43 次 HTTP=3 登录+40 应用。激活写后独立撤权 403 且目标仍 DRAFT；版本查无后撤权 403 而非 404；第二管理员恢复后 POST 200，匿名 401、错误角色 403、自审 422、查无 404、非法编号 400 保持。终态参考模型配置 2、模板 1、已保留草稿 2、已激活 2，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `2ed5e137580c06d688a01eb4290583da95865b33743031a15e04862d1d7058c3`，证据 `evidence/prompt-activate-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和写入 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
