# 商品媒体上传写后当前授权

2026-11-02，延续类目列表读后口径。POST `/api/v1/admin/files/product-media` 原先仅 JWT `catalog:manage`，上传 SQL 不复核当前 DB 资格。暖 JWT 在权限撤销后仍能写入 ACTIVE 文件行。不触待批 Embedding 客户端/安全匹配。本项只收口上传，不改内容读取或媒体关联写。

## 行为

既有 POST 保留商品媒体上传且不是删除授权。文件名、类型、大小与内容签名先规范化，非法文件 422 不访问仓储。写入保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `catalog:manage` 通过后执行真实 `insertUploading`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，并将未激活行标为 FAILED，不返回 ACTIVE。读取/写入依赖错误 503 脱敏。成功 201 no-store。JWT 角色不符仍 403。

新复核只缩小写后窗口，不新增路由/DDL/字段。最终授权之后到对象存储激活与响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法文件名在授权前拒绝；上传完成后撤权；缺失主体在写入前拒绝；缺失授权在写入前拒绝；actor 不一致在写入前拒绝；授权依赖失败 503；写后身份改变拒绝。检查异常分类。单元本身不证明数据库隔离。既有对象存储失败与激活失败项保持。既有上传容器 IT 改为当前 `PRODUCT_OPERATOR` 授权。

新增真实 HTTP IT。仓储 spy 委托真实 `insertUploading`，完成后由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403 且 ACTIVE 计数为 0；恢复权限后原快照 201。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法文件名 422。对象存储 put 在本项中桩掉，不连真实 MinIO。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2385/243 类通过，49.550 秒/04:51:27，零失败/错误/跳过；新增七 unit。`ProductMediaUploadAuthorityHttpIT` 次轮 1/1 通过 15.78 秒/04:52:16。新行程 11 次 HTTP=2 登录+9 应用。写后独立撤权 403 且 ACTIVE 仍 0；恢复后 POST 201，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法文件名 422 保持。终态 originalName cover.png、status ACTIVE、listed ACTIVE 1，模型调用 0。既有上传容器 IT 4/4 同步通过。

5 自有 Java（2 生产修改、3 测试）、当前 30 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `bf0e16ac37c485d34ad15ceb10dccabddac98ab3a1b6edf4386788582adbd469`，证据 `evidence/product-media-upload-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
