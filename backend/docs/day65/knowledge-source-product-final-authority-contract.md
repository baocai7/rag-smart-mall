# 知识来源商品绑定写后当前授权

2026-11-01，延续知识来源元数据更新写后口径。PUT `/api/v1/admin/knowledge/sources/{sourceId}/product` 原先先查当前 `knowledge:manage` 再解析 productId。非法字段会访问授权。缺失来源/商品/已收版本原先直接 404/422。写后 `finish` 已复核，本项只把解析前移并补缺失/已收版本复核。不触待批 Embedding。本项不改创建/元数据/状态。

## 行为

既有 PUT 保留商品绑定且不是删除/发布授权。sourceId、version 与 productId 先规范化：非法字段 400，且不访问仓储/授权。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `knowledge:manage` 通过后执行真实 `updateProduct`，`finish` 再复核同一 actor。权限撤销或身份改变抛 403 且同事务回滚，不返回改后快照。缺失来源/商品在撤权时 403 非 404。已收版本在撤权时 403 非 422。写入依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403。

新复核只缩小解析/写后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 productId/version 在授权前拒绝；写入完成后撤权；缺失来源/商品后撤权 403 非 404；已收版本后撤权 403 非 422；查找失败 503。检查异常分类。单元本身不证明数据库隔离。既有绑定与已收版本项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `updateProduct`，完成后由另线程独立连接提交合成 `knowledge:manage` 撤销。请求应 403 且 productId 仍为空、版本仍为原值；恢复权限后快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2161/232 类通过，23.663 秒/23:43:19，零失败/错误/跳过；新增七 unit。`KnowledgeSourceProductAuthorityHttpIT` 首轮 1/1 通过 16.35 秒/23:42:40。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且 productId 仍为空；恢复后 PUT 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 sourceId 997381100、productId 997381001、version 1，模型调用 0。既有 `AdminKnowledgeSourceIT` 17/17 同步通过。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `ced74314e446461722de6313bff542f3b86dee42c69ed8321237d50d6bdfd19f`，证据 `evidence/knowledge-source-product-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对知识来源状态写或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
