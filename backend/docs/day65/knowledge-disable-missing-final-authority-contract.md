# 知识停用缺失查找当前授权

2026-11-01，延续知识发布缺失查找口径。POST `/api/v1/admin/knowledge/versions/{versionId}/disable` 原先先查当前 `knowledge:manage`，缺失 `findPublication` 直接进入仓储并 404。本项在查找后复核同 actor 当前 DB 权限：空结果撤权 403 非 404；找到后撤权 403 且不调用 `disable` 写入。解析/确认仍在授权前。不触待批 Embedding。本项不改发布/回滚。

## 行为

既有 POST 保留停用且不是删除/发布授权。versionId、sourceVersion 与确认先规范化：非法字段 400，且不访问仓储/授权。停用保持 NEVER 事务：当前 DB `knowledge:manage` 通过后执行真实 `findPublication`，完成后再复核同一 actor。空结果在撤权时 403 非 404。找到候选后撤权 403，不进入仓储写入。仍授权的缺失版本 404。查找依赖错误 503 脱敏。JWT 角色不符仍 403。仓储内二次查找窗口仍在，本项不改 JDBC `disable`。

新复核只缩小查找/写入前窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 versionId 在授权前拒绝；缺失停用后撤权 403 非 404；找到后撤权 403 且不写入；仍授权的缺失停用 404；仍授权的找到停用到达仓储；查找失败 503；查找后授权查询失败 503。检查异常分类。单元本身不证明数据库隔离。既有确认/发布项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `findPublication`，完成后由另线程独立连接提交合成 `knowledge:manage` 撤销。请求应 403 非 404；恢复权限后缺失版本 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2182/232 类通过，23.995 秒/23:58:49，零失败/错误/跳过；新增七 unit。`KnowledgePublicationDisableMissingAuthorityHttpIT` 首轮 1/1 通过 16.29 秒/23:58:19。新行程 11 次 HTTP=2 登录+9 应用。缺失查找后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 versionId 997411200、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `4d675b1e7033e0c0eb188a1ded0fc4849fe1907b0b457c92f6ce1af13bba7aae`，证据 `evidence/knowledge-disable-missing-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
