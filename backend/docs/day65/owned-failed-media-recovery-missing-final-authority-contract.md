# 本人失败媒体恢复缺失查找当前授权

2026-11-02，延续商品媒体内容读后口径。POST `/api/v1/admin/files/{fileId}/recovery` 原先在确认与当前 `catalog:manage` 之后，空 `findOwnedKey` 直接 404。本项在查找后再核同 actor 当前 DB 权限：空结果撤权 403 非 404。写成功路径的写后复核保持。不触待批 Embedding。本项不改列表发现或存储 DELETE。

## 行为

既有 POST 保留本人失败媒体恢复且不是删除授权。fileId 与确认先规范化：非法 id/未确认 400，且不访问仓储/授权。恢复保持独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务：当前 DB `catalog:manage` 通过后执行真实 `findOwnedKey`，缺失时再复核同一 actor。空结果在撤权时 403 非 404。仍授权的缺失文件 404。JWT 角色不符仍 403。授权依赖失败保持 DataAccess，不改写为 503。

新复核只缩小缺失查找窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增两项：缺失查找后撤权 403 非 404；缺失查找后身份改变 403 非 404。既有仍授权缺失 404、确认先于授权、写后撤权保持。单元本身不证明数据库隔离。

新增真实 HTTP IT。仓储 spy 委托真实 `findOwnedKey`，完成后由另线程独立连接提交合成 `catalog:manage` 撤销。请求应 403 非 404；恢复权限后缺失文件 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2394/244 类通过，37.487 秒/05:19:54，零失败/错误/跳过；新增二 unit。`OwnedFailedMediaRecoveryMissingAuthorityHttpIT` 首轮 1/1 通过 19.43 秒/05:18:54。新行程 11 次 HTTP=2 登录+9 应用。缺失查找后独立撤权 403；恢复后 POST 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 ID 400 保持。终态 fileId 997721004、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `f0ffa776a9cb41d1d096d7bb7647bb48290853c9766c4f03cf5b74535fe8602a`，证据 `evidence/owned-failed-media-recovery-missing-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
