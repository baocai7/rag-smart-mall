# 顾客地址列表读当前授权

2026-11-02，延续模型预算快照读口径。GET `/api/v1/users/me/addresses` 原先仅 JWT `CUSTOMER`，列表 SQL 后不再核当前 DB 顾客身份。本项改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，并以同 actor 当前 DB `CUSTOMER`（ACTIVE 用户+ACTIVE 角色）复核：列表后撤权 403。创建/更新/默认/删除写路径保持既有 `lockActiveUser`。不触待批 Embedding。本项不改地址写或资料/购物车路径语义。

## 行为

既有 GET 保留本人地址列表且不是删除授权。读取保持独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务：当前 DB 顾客资格通过后，真实 `findActiveByOwner` 再复核同一 actor。撤权或身份改变 403 且不返回行。依赖错误 503。JWT 角色不符仍 403。匿名 401。响应 `Cache-Control: no-store`。

新复核只缩小地址列表读窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在查找前拒绝；伪造顾客角色在查找前拒绝；仍授权列表成功；列表后撤权 403；列表后身份改变 403；授权库失败 503；列表依赖失败 503。检查异常分类。单元本身不证明数据库隔离。既有 UserAddressIT 保持。

新增真实 HTTP IT。仓储 spy 在 `findActiveByOwner` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销。请求应 403；恢复权限后列表 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503。创建 201 仅作夹具。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2486/257 类通过，24.550 秒/13:16:10，零失败/错误/跳过；新增七 unit。`UserAddressListAuthorityHttpIT` 首轮 1/1 通过 13.32 秒/13:15:37。新行程 11 次 HTTP=2 登录+9 应用。列表后独立撤权 403；恢复后列表 200，匿名 401、错误角色 403、暖 JWT 403、池满 503 保持。终态 addressId 2117123439114657794、listed 1、readAfterRevocation true，模型调用 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `f02c98c82d7291c1b781d36a70036caac68945170e574273d1621e62e73a2f8c`，证据 `evidence/user-address-list-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；地址写/B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
