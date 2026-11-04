# 履约认领缺失订单当前授权

2026-11-02，延续履约发货缺失查找口径。POST `/api/v1/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim` 原先 `startPickingByStaff` 空 `lockOrder` 直接 404。本项在缺失订单后再核同 actor 当前 DB `fulfillment:manage`：空结果撤权 403 非 404。字段仍先规范化。写后复核保持。不触待批 Embedding。本项不改发货、发货事件或 mock 物流写路径语义。

## 行为

既有 POST 保留商场认领且不是删除授权。orderId 与 warehouseId 先规范化：非法字段 400，且不访问仓储/授权。写入保持独立 READ_COMMITTED/五秒短事务：当前 DB 履约权限与仓库范围通过后执行真实 `lockOrder`，缺失时再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失订单 404。JWT 角色不符仍 403。订单状态冲突仍 409。

新复核只缩小缺失订单窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在查找前拒绝；伪造权限在查找前拒绝；非法订单 ID 在授权前拒绝；仍授权缺失 404；缺失后撤权 403 非 404；缺失后身份改变 403 非 404；非法仓库 ID 在授权前拒绝。检查异常分类。单元本身不证明数据库隔离。既有写后授权项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `lockOrder`，完成后由另线程独立连接提交合成 `fulfillment:manage` 撤销。请求应 403 非 404；恢复权限后缺失订单 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2436/250 类通过，35.444 秒/09:56:54，零失败/错误/跳过；新增七 unit。`FulfillmentClaimMissingAuthorityHttpIT` 首轮 1/1 通过 19.20 秒/09:56:09。新行程 11 次 HTTP=2 登录+9 应用。缺失查找后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 orderId 997781004、warehouseId 997781003、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `fc8a9995b65def9bdeb59288d4b7cac179cddf2e2defcbc5bea62d68b8541175`，证据 `evidence/fulfillment-claim-missing-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
