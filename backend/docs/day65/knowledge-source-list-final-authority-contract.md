# 知识来源列表读后的当前授权

2026-11-02，延续知识来源列表既有过滤围栏。GET `/api/v1/admin/knowledge/sources` 原先已在 `findPage` 后再核同一 actor 当前 DB `knowledge:manage`（PLATFORM_ADMIN/PRODUCT_OPERATOR/CUSTOMER_SERVICE），列表服务已独立 REQUIRES_NEW，但授权 SQL `currentManagerRole` 未独立 REQUIRES_NEW/READ_COMMITTED，也缺少读后独立提交 actor 角色撤销的后期风格 HTTP 围栏（既有过滤 HTTP 仍全局剥离角色权限）。本项补该围栏，事务无法开启时仍 503；读后撤权 403 且不返回来源页。非法 status 400 不访问仓储。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改来源详情/CRUD 语义。既有全局权限剥离 HTTP IT 保持。

## 行为

既有 GET 保留知识来源分页列表。查询字段先规范化，非法字段 400。独立短只读事务在真实 `findPage` 后，再核同一 actor 当前 DB 活跃用户 + 活跃 PLATFORM_ADMIN/PRODUCT_OPERATOR/CUSTOMER_SERVICE 角色上的 `knowledge:manage`。授权查找本身也独立 REQUIRES_NEW/READ_COMMITTED/五秒。撤权或身份改变 403 且不返回页。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只收紧读后围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖入口授权；本项新增 `currentManagerRole` 事务注解为 `REQUIRES_NEW` 只读。单元本身不证明数据库隔离。既有过滤 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在 `findPage` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `knowledge:manage`）。请求应 403；恢复权限后列表 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法 status 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2879/295 类通过，26.427 秒/19:25:50，零失败/错误/跳过；新增一 unit 事务注解。`KnowledgeSourceListFinalAuthorityHttpIT` 首轮 1/1 通过 16.08 秒/19:25:15。新行程 11 次=2 登录+9 应用。读后独立撤权 403；恢复后 200 且 total 1。终态 userId 998481、sourceId 998481100、total 1、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `10051c2a1558725267a89757d407ad1ffcfa8615948009921009e6d359e439e5`，证据 `evidence/knowledge-source-list-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
