# 知识停用仓储内部缺失查找当前授权

2026-11-02，延续知识上传缺失来源查找口径。仓储 `disable` 原先在 `requirePublisher` 后二次 `findPublication`，空结果直接 404。本项在内部查找后复核同一 actor 当前 DB 权限：空结果撤权 403 非 404。解析/确认仍在授权前。不触待批 Embedding。本项不改服务层缺失查找、发布/回滚激活。

## 行为

既有 POST `/admin/knowledge/versions/{versionId}/disable` 保留知识停用且不是删除/发布授权。字段先规范化：非法确认 400，且不访问仓储。仓储独立 READ_COMMITTED/5 秒：当前 `knowledge:manage` 通过后执行真实 `findPublication`，缺失时再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失版本 404。查找依赖错误 503 脱敏。JWT 角色不符仍 403。

新复核只缩小仓储内部查找后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失内部查找后撤权 403 非 404；仍授权的缺失 404；保留原 404 文案；无当前授权时查找前 403；非法确认 400 且不查权限；复核使用同一 actor；缺失时不写 JDBC。单元本身不证明数据库隔离。既有服务层缺失查找项保持。

新增真实 HTTP IT。仓储 spy 让服务层先看到合成已找到版本，再在仓储内部第二次 `findPublication` 返回空，并由另线程独立连接提交合成 `knowledge:manage` 撤销。请求应 403 非 404；恢复权限后缺失版本 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2210/233 类通过，44.252 秒/01:33:17，零失败/错误/跳过；新增七 unit、一测试类。`KnowledgeDisableInnerFindAuthorityHttpIT` 首轮 1/1 通过 21.50 秒/01:32:28。新行程 11 次 HTTP=2 登录+9 应用。内部缺失查找后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 versionId 997451200、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `6ce106a7296143a44dbdbb35cca7b92086f49141a93ec40928e9f23cc3ab550f`，证据 `evidence/knowledge-disable-inner-find-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
