# 商品写后缺失详情当前授权

2026-11-02，延续类目软删除写后口径。商品创建/更新在真实 `insert`/`update` 后调用 `requireDetail`，空结果原先直接 404，不复核当前 DB 资格。暖 JWT 在权限撤销后，若详情读取失败会以 404 结束并可能提交写入。不触待批 Embedding 客户端/安全匹配。本项只收口写后缺失详情，不改 SKU/媒体 `requireDetail` 或编码冲突窗口。

## 行为

既有 POST `/admin/products` 与 PATCH `/admin/products/{productId}` 保留商品创建/更新。写入完成后读取详情：空结果先核同一 actor 当前 DB `catalog:manage`，撤权 403 非 404 且同事务回滚；仍授权的缺失详情 404。查找依赖错误 503 脱敏。成功路径仍在详情之后再复核一次。无新路由/DDL/字段。

新复核只缩小写后缺失窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：创建/更新缺失详情后撤权 403 非 404；仍授权的缺失 404；详情查找失败 503。检查异常分类。单元本身不证明数据库隔离。既有创建/更新写后项保持。

新增真实 HTTP IT。仓储 spy 在真实 `insert` 后返回空详情，并由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403 且计数仍为 0；恢复权限后快照 201。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2287/235 类通过，34.183 秒/02:53:07，零失败/错误/跳过；新增七 unit。`ProductWriteMissingDetailAuthorityHttpIT` 首轮 1/1 通过 20.47 秒/02:52:20。新行程 11 次 HTTP=2 登录+9 应用。缺失详情后独立撤权 403 且计数仍 0；恢复后 POST 201，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法请求体 400 保持。终态 productId 2116966588574113793、status DRAFT，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `e2330bdad6e1dedfef8769275616a17007efc4fcf79b3970f47ce92fd1ac5ed9`，证据 `evidence/product-write-missing-detail-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
