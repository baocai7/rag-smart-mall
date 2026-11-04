# 库存调整缺失查找当前授权

2026-11-02，延续库存台账缺失查找口径。POST `/api/v1/admin/inventory/{inventoryId}/adjustments` 原先空 `lockAccessibleInventory` 直接 404。本项在查找后再核同 actor 当前 DB `inventory:manage`：空结果撤权 403 非 404。字段与幂等键仍先规范化。写后复核保持。不触待批 Embedding。本项不改仓库列表、库存列表或台账读。

## 行为

既有 POST 保留库存调整且不是删除授权。inventoryId、delta、version、reason 与 Idempotency-Key 先规范化：非法字段 400，且不访问仓储/授权。调整保持独立 READ_COMMITTED/五秒短事务：当前 DB `inventory:manage` 通过后执行真实 `lockAccessibleInventory`，缺失时再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失余额 404。依赖错误 503 脱敏。JWT 角色不符仍 403。

新复核只缩小缺失查找窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：缺失主体在查找前拒绝；伪造权限在查找前拒绝；非法 ID 在授权前拒绝；仍授权缺失 404；缺失后撤权 403 非 404；缺失后身份改变 403 非 404；缺失幂等键在授权前拒绝。检查异常分类。单元本身不证明数据库隔离。既有写后撤权项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `lockAccessibleInventory`，完成后由另线程独立连接提交合成 `inventory:manage` 撤销。请求应 403 非 404；恢复权限后缺失余额 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2415/247 类通过，35.861 秒/09:41:50，零失败/错误/跳过；新增七 unit。`InventoryAdjustmentMissingAuthorityHttpIT` 首轮 1/1 通过 21.11 秒/09:41:08。新行程 11 次 HTTP=2 登录+9 应用。缺失查找后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 inventoryId 997751004、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `de9900c65d62552742eee4bb26931351ad897c4bfebfd0bb51d00530f22b9cab`，证据 `evidence/inventory-adjustment-missing-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
