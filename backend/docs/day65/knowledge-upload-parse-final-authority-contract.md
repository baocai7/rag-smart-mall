# 知识文件受理解析先于授权

2026-11-02，延续本人失败媒体恢复缺失查找口径。POST `/api/v1/admin/knowledge/sources/{sourceId}/versions` 原先可能在校验 sourceId/文件前就查当前 `knowledge:manage`。本项将非法 sourceId 与文件校验移到 `requireManager`/`currentManagerRole` 之前：非法 ID 400、非法文件 422，且不访问当前授权 SQL。写成功路径的 stage 后再核保持。不触待批 Embedding。本项不改缺失来源 403 非 404 或存储 PUT。

## 行为

既有 POST 保留知识文件受理且不是删除/发布授权。sourceId 先规范化：非法 id 400，且不访问仓储/授权。文件扩展名、大小、MIME 与签名先校验：失败 422，且不调用 `currentManagerRole`。当前 DB `knowledge:manage` 仅在校验通过后执行。JWT 角色不符仍 403。暖 JWT 撤权 403。池满 503。

新顺序只缩小校验前授权窗口，不新增路由/DDL/字段。最终授权之后到暂存/登记/响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 sourceId 在授权前拒绝；不支持扩展名在授权前拒绝；空文件在授权前拒绝；MIME 不一致在授权前拒绝；控制字符文件名在授权前拒绝；合法文件后缺失主体在预检前 401；合法文件后拒绝授权不预检。检查异常分类。单元本身不证明数据库隔离。

新增真实 HTTP IT。仓储 spy 观察 `currentManagerRole`：非法 exe 422 且从未调用。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 sourceId 400。恢复权限后非法文件仍 422。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2408/246 类通过，35.621 秒/09:31:04，零失败/错误/跳过；新增七 unit。`KnowledgeUploadParseAuthorityHttpIT` 首轮 1/1 通过 924.7 秒/07:03:28。新行程 11 次 HTTP=2 登录+9 应用。非法文件在授权前 422 且未调用 `currentManagerRole`；恢复后仍 422，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 sourceId 400 保持。终态 sourceId 997731100、authorizedInvalidFile BUSINESS_RULE_VIOLATION，模型调用 0。

4 自有 Java（2 生产、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `b526939d596e0f35b9a7be954016a244c2ffef449339735338c5a5b368f2dffd`，证据 `evidence/knowledge-upload-parse-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
