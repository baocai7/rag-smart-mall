# 知识版本发布写后的当前授权

2026-11-02，延续知识版本停用写后口径。POST `/api/v1/admin/knowledge/versions/{versionId}/publish` 原先已在仓储 `activate` 写入 ACTIVE 后经 `audit` 再核同一 actor 当前 DB `knowledge:manage`（PLATFORM_ADMIN 或 PRODUCT_OPERATOR），服务层事务为 NEVER，但仓储写事务未独立 REQUIRES_NEW，也缺少写后独立提交撤权的后期风格 HTTP 围栏。本项补该围栏，事务无法开启时仍 503；写后撤权 403 且同事务回滚 ACTIVE。非法 expectedSourceVersion 400 不访问仓储。索引核验在本项 HTTP IT 中打桩。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改停用/来源 CRUD 语义。回滚与发布共用 `activate` 写事务，本项覆盖发布路径。缺失查找 403 非 404 保持既有口径。

## 行为

既有 POST 保留已索引知识版本发布。路径 ID 与确认体先规范化，非法字段 400。独立短事务在真实 `SET status = 'ACTIVE'` 后，再核同一 actor 当前 DB 活跃用户 + 活跃 PLATFORM_ADMIN/PRODUCT_OPERATOR 角色上的 `knowledge:manage`。撤权或身份改变 403 且同事务回滚。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只收紧写后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权与缺失查找；本项新增仓储 `activate` 事务注解为 `REQUIRES_NEW`。单元本身不证明数据库隔离。既有缺失查找 HTTP IT 保持。

新增真实 HTTP IT。索引核验打桩以免依赖 Elasticsearch。仓储 JDBC spy 在 `SET status = 'ACTIVE'` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `knowledge:manage`）。请求应 403 且版本仍 INDEXING；恢复权限后发布 200 且 ACTIVE。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法确认体 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2875/295 类通过，25.208 秒/19:10:21，零失败/错误/跳过；新增一 unit 事务注解。`KnowledgePublicationActivateFinalAuthorityHttpIT` 首轮 1/1 通过 17.36 秒/19:09:49。新行程 11 次=2 登录+9 应用。写后独立撤权 403 且版本仍 INDEXING；恢复后 200 且 ACTIVE。终态 userId 998441、sourceId 998441100、versionId 998441200、status ACTIVE、writeAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `033af65c8c56d8203d34bf0b6e97e2081435ea7988d84a3e432df5d6267d3e4f`，证据 `evidence/knowledge-publication-activate-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
