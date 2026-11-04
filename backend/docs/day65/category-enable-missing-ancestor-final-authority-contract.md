# 类目启用缺失祖先当前授权

2026-11-02，延续类目写后缺失详情口径。PATCH `/api/v1/admin/categories/{categoryId}/status` 启用时，原先 `requireForUpdate` 空祖先直接 404。本项在祖先查找后再核同 actor 当前 DB `catalog:manage`：空祖先撤权 403 非 404。字段仍先规范化。写后复核保持。不触待批 Embedding。本项不改创建/更新/软删除或品牌写路径语义。

## 行为

既有 PATCH 保留类目启停且不是删除授权。categoryId 与 version 先规范化：非法字段 400，且不访问仓储/授权。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB 目录权限通过后，启用路径真实查找祖先，缺失时再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失祖先 404。JWT 角色不符仍 403。

新复核只缩小启用缺失祖先窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在查找前拒绝；伪造权限在查找前拒绝；缺失 version 在授权前拒绝；仍授权缺失祖先 404；缺失后撤权 403 非 404；缺失后身份改变 403 非 404；actor 不符在查找前拒绝。检查异常分类。单元本身不证明数据库隔离。既有写后授权项保持。

新增真实 HTTP IT。仓储 spy 对父类目 `findForUpdate` 返回空，并由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403 非 404 且子类目仍 DISABLED；恢复权限后启用 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2457/253 类通过，34.976 秒/10:13:59，零失败/错误/跳过；新增七 unit。`CategoryEnableMissingAncestorAuthorityHttpIT` 首轮 1/1 通过 18.84 秒/10:13:19。新行程 11 次 HTTP=2 登录+9 应用。缺失祖先后独立撤权 403 且子类目仍 DISABLED；恢复后 PATCH 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 categoryId 997811002、parentId 997811001、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `1137c415d59290536b4fb2220a57a2c28c75d16da76e7a7b2917e391391c4e49`，证据 `evidence/category-enable-missing-ancestor-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
