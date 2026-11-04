# 顾客购物车删行写后当前授权

2026-11-02，延续购物车改数量写口径。DELETE `/api/v1/cart/items/{skuId}` 原先仅 JWT `CUSTOMER` 且 `cart:manage-own`，删除后不再核当前 DB 顾客购物车权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务，并以同 actor 当前 DB `CUSTOMER` + `cart:manage-own` 复核：写后撤权 403 且删行回滚。空用户或空行后再核，撤权 403 非 404。路径 ID 先解析，非法 ID 400。不触待批 Embedding。本项不改购物车读或加购/改数量路径语义。

## 行为

既有 DELETE 保留本人购物车行删除。actor 与命令 userId 必须一致。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB 顾客购物车资格通过后，真实 `deleteItem` 再复核同一 actor。撤权或身份改变 403 且同事务回滚，行仍存活。依赖错误 503。JWT 角色或权限不符仍 403。匿名 401。成功仍 200 并返回购物车快照，响应 `Cache-Control: no-store`。

新复核只缩小购物车删行写窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十项：缺失主体在写入前拒绝；伪造购物车授权在写入前拒绝；actor 不符在写入前拒绝；仍授权删除成功；写后撤权 403；写后身份改变 403；空用户后撤权 403 非 404；空行后撤权 403 非 404；仍授权缺失行 404；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有 CartIT 与读/加购/改数量保持。

新增真实 HTTP IT。仓储 spy 在 `deleteItem` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `cart:manage-own`）。请求应 403 且行仍存活；恢复权限后删除 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2579/267 类通过，26.326 秒/14:36:22，零失败/错误/跳过；新增十 unit。`CartDeleteAuthorityHttpIT` 首轮 1/1 通过 17.40 秒/14:35:52。新行程 13 次 HTTP=2 登录+11 应用。写后独立撤权 403 且行仍存活；恢复后删除 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400 保持。终态 skuId 997951030、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型调用 0。

4 自有 Java（2 生产修改、2 测试）、当前 29 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `158a00057db266fc5efe0fd8661f573405819d64115e2fc87a3dc74510e92ab6`，证据 `evidence/cart-delete-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；死代码助手清理与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
