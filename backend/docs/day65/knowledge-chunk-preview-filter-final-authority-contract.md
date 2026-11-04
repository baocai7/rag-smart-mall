# 知识块预览过滤先解析与读后当前授权

2026-11-01，延续知识来源列表过滤先解析口径。GET `/api/v1/admin/knowledge/versions/{versionId}/chunks/preview` 原先先查当前 `knowledge:manage` 再解析 versionId/page/size。非法路径或分页会打到授权查询。缺失文档在撤权时原先抛解析失败而非 403。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留知识块预览且不是删除/发布授权。路径与分页先规范化：非法 versionId 或越界 page/size 400，且不访问仓储/授权。读取保持 NEVER 事务（不持久化、不调 ES）：当前 DB 知识管理权限通过后执行真实 `parseVersion`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回预览。解析失败在撤权时 403 非文件不可用。依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403。

新复核只缩小解析/读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 page/size/versionId 在授权前拒绝；缺失/空白 versionId 在授权前拒绝；预览完成后撤权；缺失文档后撤权 403 非解析失败。检查异常分类。单元本身不证明数据库隔离。既有分页与待审空预览项保持。

新增真实 HTTP IT。文档服务 spy 委托真实 `parseVersion`，完成后由另线程独立连接提交合成 `knowledge:manage` 撤销。请求应 403；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2111/230 类通过，25.754 秒/23:00:48，零失败/错误/跳过；新增七 unit。`KnowledgeChunkPreviewFilterAuthorityHttpIT` 首轮 1/1 通过 17.11 秒/23:00:16。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 total 1，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `678480c46a80b6c9a21f613028fec5b3351ee26b76c769dc24e802f88a8a7a40`，证据 `evidence/knowledge-chunk-preview-filter-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
