# 顾客购物车读当前授权

2026-11-02，延续资料更新写口径。GET `/api/v1/cart` 原先仅 JWT `CUSTOMER` 且 `cart:manage-own`，查找后不再核当前 DB 顾客购物车权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，并以同 actor 当前 DB `CUSTOMER` + `cart:manage-own` 复核：读后撤权 403。空车仍返回空快照后再核。加购/改数量/删行保持既有 `lockActiveUser`。不触待批 Embedding。本项不改购物车写路径语义。

## 行为

既有 GET 保留本人购物车读取且不是删除授权。独立短事务在真实 `findActiveCart` 后，再核同一 actor 当前 DB 活跃用户 + 活跃 `CUSTOMER` + `cart:manage-own`。撤权或身份改变 403 且不返回购物车。依赖错误 503。JWT 角色或权限不符仍 403。匿名 401。响应 `Cache-Control: no-store`。

新复核只缩小购物车读窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在查找前拒绝；伪造购物车授权在查找前拒绝；仍授权读取空车成功；读后撤权 403；读后身份改变 403；授权库失败 503；查找库失败 503。检查异常分类。单元本身不证明数据库隔离。既有 CartIT 与资料/地址路径保持。

新增真实 HTTP IT。仓储 spy 在 `findActiveCart` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `cart:manage-own`）。请求应 403；恢复权限后读取 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2549/264 类通过，37.272 秒/14:21:23，零失败/错误/跳过；新增七 unit。`CartReadAuthorityHttpIT` 首轮 1/1 通过 22.53 秒/14:20:38。新行程 10 次 HTTP=2 登录+8 应用。读后独立撤权 403；恢复后读取 200，匿名 401、错误角色 403、暖 JWT 403、池满 503 保持。终态 userId 997921、listed 0、readAfterRevocation true，模型调用 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `65b33c33dba5cfed8b04c2050d5549babf947827216f7900c0660c94a52b975c`，证据 `evidence/cart-read-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；购物车写与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
