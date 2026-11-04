# 失败媒资恢复写后的当前授权

2026-11-02，延续失败媒资恢复缺失查找口径。POST `/api/v1/admin/files/{fileId}/recovery` 原先已独立 REQUIRES_NEW/READ_COMMITTED/十秒短事务，并在 `markDeleted` 后再核同一 actor 当前 DB `catalog:manage`，但缺少写后独立提交撤权的后期风格 HTTP 围栏。本项补该围栏，事务无法开启时仍 503；写后撤权 403 且同事务回滚 DELETED。非法 fileId 400 不访问仓储。对象存储 delete 在本项 HTTP IT 中打桩，真实 MinIO 删除围栏保持既有 `OwnedFailedMediaRecoveryHttpIT`。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改上传/发现路径语义。缺失查找 403 非 404 保持既有口径。

## 行为

既有 POST 保留属主失败媒资确认恢复。路径 ID 与 confirmed=true 先规范化，非法字段 400。独立短事务在真实 `markDeleted` 后，再核同一 actor 当前 DB 活跃用户 + 活跃角色上的 `catalog:manage`。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只收紧写后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权、缺失查找与写后撤权；本项新增 `recover` 事务注解为 `REQUIRES_NEW`。单元本身不证明数据库隔离。既有缺失查找 HTTP IT 与 MinIO 实删 HTTP IT 保持。

新增真实 HTTP IT。对象存储 delete 打桩以免依赖 MinIO 容器。仓储 spy 在 `markDeleted` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `catalog:manage`）。请求应 403 且文件仍 FAILED；恢复权限后恢复 200 且 DELETED。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 fileId 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2873/295 类通过，25.520 秒/19:01:47，零失败/错误/跳过；新增一 unit 事务注解。`OwnedFailedMediaRecoveryFinalAuthorityHttpIT` 首轮 1/1 通过 16.01 秒/19:01:15。新行程 11 次=2 登录+9 应用。写后独立撤权 403 且文件仍 FAILED；恢复后 200 且 DELETED。终态 userId 998421、fileId 998421500、recoveryState DELETED、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `34c1b057a454d52a23aba3b5c479308f53408d36aea9431237587b6d9539315a`，证据 `evidence/owned-failed-media-recovery-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
