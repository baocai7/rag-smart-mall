# 商品索引清理确认读后的当前授权

2026-11-02，延续商品索引清理预览既有列表读后围栏。GET `/api/v1/admin/catalog/index-cleanup-candidates` 原先已在快照 `load` 后再核同一 actor 当前 DB `maintenance:manage`，但 ES 观察之后的 `confirm` 未独立 REQUIRES_NEW，也未在路由核对后再核当前授权，缺少确认阶段独立提交 actor 角色撤销的后期风格 HTTP 围栏。本项补该围栏：确认事务独立 REQUIRES_NEW/READ_COMMITTED/五秒，路由核对后再核同一 actor；撤权 403 且不返回预览页，事务无法开启 503。非法查询 400。不触待批 Embedding。售后仍属 P1。模型耦合的聊天 POST 生成本项不扩。本项不改领取/取消/恢复。既有预览列表读后 HTTP IT 保持。

## 行为

既有 GET 保留已知任务目标的有界预览，预览本身不能删除索引。查询字段先规范化，非法字段 400。快照加载后观察 ES，再进入独立确认短事务：先核当前 actor，再核对路由，然后再核同一 actor 当前 DB 活跃用户 + 活跃 PLATFORM_ADMIN 角色上的 `maintenance:manage`。撤权或身份改变 403 且不返回页。依赖错误 503。JWT 权限不符仍 403。匿名 401。成功 200。

新复核只收紧确认阶段围栏，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

既有 unit 已覆盖加载前后授权；本项新增 `confirm` 事务注解为 `REQUIRES_NEW` 只读 READ_COMMITTED，以及确认阶段路由核对后撤权。单元本身不证明数据库隔离。既有预览列表读后 HTTP IT 保持。

新增真实 HTTP IT。仓储 spy 在确认事务内第二次 `activeJob` 后由另线程独立连接提交合成 actor PLATFORM_ADMIN 角色撤销（删除该用户 `sys_user_role`，不全局剥离 `maintenance:manage`）。请求应 403；恢复权限后预览 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2883/295 类通过，26.305 秒/19:38:07，零失败/错误/跳过；新增两 unit。`ProductCleanupConfirmFinalAuthorityHttpIT` 1/1 通过 16.27 秒/19:37:35。新行程 11 次=2 登录+9 应用。确认后独立撤权 403；恢复后 200。终态 userId 998501、itemCount 0、readAfterRevocation true，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `6ac94bd17711296f5c3243278956dbd3f3bfd08cecdeaa67f4132fe326abf94c`，证据 `evidence/product-cleanup-confirm-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，继续后端开发。
