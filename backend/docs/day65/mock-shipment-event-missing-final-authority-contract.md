# Mock 物流事件缺失当前授权

2026-11-02，延续商城运单事件缺失口径。POST `/api/v1/admin/fulfillment/shipments/{shipmentId}/mock-events` 原先空 `findShipment` 虽已复核 mock 范围，但缺少独立 HTTP 证据，且事务未独立 REQUIRES_NEW。本项将 mock 写入改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，并用 mock 权限窗口证明空运单撤权 403 非 404。字段仍先规范化。不触待批 Embedding。本项不改商城运单事件或发货/认领路径语义。

## 行为

既有 POST 保留 mock 物流事件且不是删除授权。shipmentId 与 eventType 先规范化：非法字段 400，且不访问仓储/授权。写入保持独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务：当前 DB `fulfillment:manage` 加 PLATFORM_ADMIN 通过后，真实 `findShipment` 为空再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失运单 404。JWT 角色不符仍 403。

新复核只缩小 mock 缺失运单窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在查找前拒绝；伪造权限在查找前拒绝；非法 ID 在授权前拒绝；仍授权缺失 404；缺失后撤权 403 非 404；缺失后身份改变 403 非 404；缺失 eventType 在授权前拒绝。检查异常分类。单元本身不证明数据库隔离。既有商城运单事件缺失项保持。

新增真实 HTTP IT。仓储 spy 在 `findShipment` 后由另线程独立连接提交合成 `fulfillment:manage` 撤销。请求应 403 非 404；恢复权限后缺失仍 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2464/254 类通过，33.963 秒/10:18:45，零失败/错误/跳过；新增七 unit。`MockShipmentEventMissingAuthorityHttpIT` 首轮 1/1 通过 20.64 秒/10:18:08。新行程 11 次 HTTP=2 登录+9 应用。缺失运单后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 shipmentId 997821004、source MOCK_LOGISTICS、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `c3f9d844d1d12b5b1fd592c30aa18930575be80f45d7c5c14f913df77d6ebd52`，证据 `evidence/mock-shipment-event-missing-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
