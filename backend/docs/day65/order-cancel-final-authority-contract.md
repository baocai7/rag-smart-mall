# 顾客订单取消写后当前授权

2026-11-02，延续订单详情读口径。POST `/api/v1/orders/{orderId}/cancel` 原先仅 JWT `CUSTOMER` 且 `order:cancel-own`，`cancelOrder` 后不再核当前 DB 取消权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒事务，并以同 actor 当前 DB `CUSTOMER` + `order:cancel-own` 复核：写后撤权 403 且同事务回滚。空订单后再核，撤权 403 非 404。状态冲突后再核，撤权 403 非 409。路径 ID 先解析，非法 ID 400。不触待批 Embedding。本项不改订单确认路径语义。

## 行为

既有 POST 保留本人取消待支付订单且不是删除授权。原因先规范化，非法字段 400 不访问仓储。actor 与命令 userId 必须一致。独立短事务在真实 `cancelOrder` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 `CUSTOMER` + `order:cancel-own`。撤权或身份改变 403 且同事务回滚，订单仍为 PENDING_PAYMENT。依赖错误 503。JWT 角色或权限不符仍 403。匿名 401。响应 `Cache-Control: no-store`。

新复核只缩小订单取消窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十项：缺失主体在写入前拒绝；伪造取消授权在写入前拒绝；actor 不符在写入前拒绝；仍授权取消成功；写后撤权 403；写后身份改变 403；空订单后撤权 403 非 404；仍授权缺失 404；冲突后撤权 403 非 409；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有订单读路径保持。

新增真实 HTTP IT。仓储 spy 在 `cancelOrder` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `order:cancel-own`）。请求应 403 且状态仍为 PENDING_PAYMENT；恢复权限后取消 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2626/272 类通过，26.989 秒/15:11:43，零失败/错误/跳过；新增十 unit。`OrderCancelAuthorityHttpIT` 首轮 1/1 通过 16.75 秒/15:11:03。新行程 12 次 HTTP=2 登录+10 应用。写后独立撤权 403 且状态回滚；恢复后取消 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400 保持。终态 orderId 998001100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型调用 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `d8c6bb06a16097f36da61bc3ccc8c5abeca6c0763fc9439a357fb513179d663f`，证据 `evidence/order-cancel-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；订单确认或支付与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
