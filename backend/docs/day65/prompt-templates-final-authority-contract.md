# Prompt 模板列表读后的当前授权

2026-11-01，延续模型列表读后复核口径。GET `/api/v1/admin/ai/prompt-templates` 原先只靠 JWT `@PreAuthorize("hasAuthority('config:manage')")`，解析筛选后直接 `findTemplates` 返回。SQL 完成后若另一事务提交撤权，自然重放仍可能把模板配置交给已失权调用方。模型 GET 读后授权保持；版本 GET 与草稿/激活写接口保持既有口径。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留 status 筛选，ENABLED|DISABLED。筛选仍在授权前完成，非法参数 400 且不访问仓储。列表改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读事务：当前 DB `config:manage`（ACTIVE 用户 + ACTIVE `PLATFORM_ADMIN`）通过后执行真实 `findTemplates`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回模板。最终授权依赖错误 503 脱敏。成功 no-store。

成功角色范围保持持有 `config:manage` 的当前 PLATFORM_ADMIN 关系。新复核只缩小读后窗口，不新增路由/DDL/字段。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法筛选在查询前拒绝；缺认证与当前授权不足在查询前拒绝；`findTemplates` 完成后撤权；读后身份改变；列表最终授权数据库失败。检查异常分类。单元本身不证明数据库回滚。既有模型列表与草稿创建项保持。

在既有 PromptModelsAuthorityHttpIT 增真实 HTTP 观察。仓储 spy 委托真实 SQL `findTemplates`，在当前事务内完成后由另线程独立连接提交合成 `config:manage` 撤销。请求应 403，不返回模板；恢复权限后原列表 200。保留匿名 401、错误角色 403、暖 JWT 403、非法 status 400。模型列表既有观察保持。

只有新合成容器/账户与参考 `ai_prompt_template` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1859/229 类通过，31.968 秒/18:54:19，零失败/错误/跳过；新增七 unit。`PromptModelsAuthorityHttpIT` 首轮 1/1 通过 19.42 秒/18:53:40。新行程 18 次 HTTP=2 登录+16 应用。模板读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、非法 status 400 保持。终态参考模型配置 2、模板 1，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `50c5f01189fd52989ae91bc5d632da6f95f1b97695f3c017dd8d42fc38a95aae`，证据 `evidence/prompt-templates-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对 Prompt 版本读后授权或 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
