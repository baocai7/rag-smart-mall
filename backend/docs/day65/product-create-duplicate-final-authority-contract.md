# 商品创建编号冲突当前授权

2026-11-02，延续商品写后缺失详情口径。POST `/api/v1/admin/products` 在 `existsProductNo` 为真或插入撞唯一键时原先直接 409，不复核当前 DB 资格。暖 JWT 在权限撤销后仍能以冲突结束。不触待批 Embedding 客户端/安全匹配。本项只收口编号冲突，不改 SKU/媒体写。

## 行为

既有 POST 保留商品创建。编号冲突先核同一 actor 当前 DB `catalog:manage`：撤权 403 非 409 且不插入；仍授权的冲突 409。插入撞键同样先复核再 409。查找/写入依赖错误 503 脱敏。无新路由/DDL/字段。

新复核只缩小冲突窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：编号已存在后撤权 403 非 409；仍授权的冲突 409；插入撞键后撤权 403 非 409；仍授权的撞键 409；存在性查询失败 503；冲突不读详情。检查异常分类。单元本身不证明数据库隔离。既有创建写后项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `existsProductNo`，完成后由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403 且计数仍为 1；恢复权限后快照 409。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2294/235 类通过，34.743 秒/02:58:26，零失败/错误/跳过；新增七 unit。`ProductCreateDuplicateAuthorityHttpIT` 首轮 1/1 通过 21.04 秒/02:57:45。新行程 11 次 HTTP=2 登录+9 应用。冲突后独立撤权 403 且计数仍 1；恢复后 POST 409，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 productId 997571001、productNo PRODUCT-DUP-AUTH，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `5ffd5a89ba483fc95408e13da52c5b5d51ad5b3c67c453bfe0e5db8fae545125`，证据 `evidence/product-create-duplicate-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
