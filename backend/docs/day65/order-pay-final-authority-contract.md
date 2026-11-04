# 顾客订单支付写后当前授权

2026-11-02，延续订单确认写口径。POST `/api/v1/payments/mock-pay` 原先仅 JWT `CUSTOMER` 且 `order:pay-own`，`markOrderPaid` 后不再核当前 DB 支付权限。本项改为独立 REQUIRES_NEW/READ_COMMITTED/十秒事务，并以同 actor 当前 DB `CUSTOMER` + `order:pay-own` 复核：写后撤权 403 且同事务回滚。空订单后再核，撤权 403 非 404。状态冲突后再核，撤权 403 非 409。订单 ID 先解析，非法 ID 400。幂等键仍必填。不触待批 Embedding。本项不改支付最新读路径语义。

## 行为

既有 POST 保留本人模拟支付待支付订单且不是删除授权。幂等键与结果先规范化，非法字段 400 不访问仓储。actor 与命令 userId 必须一致。独立短事务在真实 `markOrderPaid` 完成后，再核同一 actor 当前 DB 活跃用户 + 活跃 `CUSTOMER` + `order:pay-own`。撤权或身份改变 403 且同事务回滚，订单仍为 PENDING_PAYMENT、支付行不落库。依赖错误 503。JWT 角色或权限不符仍 403。匿名 401。响应 `Cache-Control: no-store`。

新复核只缩小订单支付窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增十项：缺失主体在写入前拒绝；伪造支付授权在写入前拒绝；actor 不符在写入前拒绝；仍授权支付成功；写后撤权 403；写后身份改变 403；空订单后撤权 403 非 404；仍授权缺失 404；冲突后撤权 403 非 409；授权库失败 503。检查异常分类。单元本身不证明数据库隔离。既有订单确认路径保持。

新增真实 HTTP IT。仓储 spy 在 `markOrderPaid` 后由另线程独立连接提交合成 actor CUSTOMER 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `order:pay-own`）。请求应 403 且状态仍为 PENDING_PAYMENT、支付行 0；恢复权限后支付 201。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2646/274 类通过，58.624 秒/15:21:21，零失败/错误/跳过；新增十 unit。`OrderPayAuthorityHttpIT` 首轮 1/1 通过 16.63 秒/15:20:06。新行程 12 次 HTTP=2 登录+10 应用。写后独立撤权 403 且状态回滚；恢复后支付 201，匿名 401、错误角色 403、暖 JWT 403、池满 503、缺失 404、非法 ID 400 保持。终态 orderId 998021100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型调用 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `92d9b21107e967a61d0359c0f36fa14831fabae48459417d040e464dd239b3a2`，证据 `evidence/order-pay-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；支付最新读或死代码助手清理与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
