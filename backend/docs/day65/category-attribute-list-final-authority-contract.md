# 类目属性列表读后当前授权

2026-11-02，延续属性列表读后口径。GET `/api/v1/admin/categories/{categoryId}/attributes` 原先仅 JWT `catalog:manage`，列表 SQL 不复核当前 DB 资格。暖 JWT 在权限撤销后仍能读到绑定。缺失类目原先直接 404。不触待批 Embedding 客户端/安全匹配。本项只收口列表，不改创建/属性字典/文件上传。

## 行为

既有 GET 保留类目属性绑定列表且不是删除授权。类目 ID 先规范化：非法 ID 400，且不访问仓储/授权。读取保持独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务：当前 DB `catalog:manage` 通过后执行真实查找，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回列表。缺失类目在撤权时 403 非 404。读取依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403。

新复核只缩小解析/读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失类目后撤权 403 非 404；列表完成后撤权；缺失主体在查找前拒绝；缺失授权在查找前拒绝；授权依赖失败 503；查找依赖失败 503；读后身份改变拒绝。检查异常分类。单元本身不证明数据库隔离。既有创建项保持。既有类目属性容器 IT 列表改为数值 subject 与当前 `PRODUCT_OPERATOR` 授权。

新增真实 HTTP IT。仓储 spy 委托真实 `findManagedByCategory`，完成后由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2364/241 类通过，34.663 秒/04:29:22，零失败/错误/跳过；新增七 unit。`CategoryAttributeListAuthorityHttpIT` 次轮 1/1 通过 20.34 秒/04:28:31。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 categoryId 997671001、attributeId 997671004，模型调用 0。既有类目属性容器 IT 6/6 同步通过。

5 自有 Java（2 生产修改、3 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `0dc91a0835ced3281526345e1a424a31f2943e0ea505a77829c68823fcf4c5c6`，证据 `evidence/category-attribute-list-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
