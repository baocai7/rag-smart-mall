# 类目启停写后当前授权

2026-11-02，延续类目创建写后口径。PATCH `/api/v1/admin/categories/{categoryId}/status` 原先仅 JWT `catalog:manage`，启停后不复核当前 DB 资格。暖 JWT 在权限撤销后仍能改状态。缺失类目原先直接 404，仍有启用子孙原先直接 422。不触待批 Embedding 客户端/安全匹配。本项只收口启停，不改创建/更新/软删除。

## 行为

既有 PATCH 保留类目启停且不是删除授权。版本先规范化：非法字段 400，且不访问仓储/授权。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `catalog:manage` 通过后执行真实 `updateStatus`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403 且同事务回滚，不返回改后快照。缺失类目在撤权时 403 非 404。仍有启用子孙在撤权时 403 非 422。写入依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403。

新复核只缩小解析/写后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失版本在授权前拒绝；写入完成后撤权；缺失类目后撤权 403 非 404；仍授权的缺失 404；启用子孙停用后撤权 403 非 422；actor 不一致拒绝；授权依赖失败 503。检查异常分类。单元本身不证明数据库隔离。既有创建与更新项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `updateStatus`，完成后由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403 且状态仍为 ENABLED；恢复权限后快照 200 DISABLED。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2273/235 类通过，35.335 秒/02:43:34，零失败/错误/跳过；新增七 unit。`CategoryStatusAuthorityHttpIT` 首轮 1/1 通过 20.62 秒/02:42:43。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且状态仍为 ENABLED；恢复后 PATCH 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 categoryId 997541001、enabled false、version 2，模型调用 0。既有类目容器 IT 7/7 同步通过。

6 自有 Java（3 生产修改、3 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `02ca92e2170fbb020fc91205a859f1895f42829bd5e2490e5a9f94d87d14de4b`，证据 `evidence/category-status-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
