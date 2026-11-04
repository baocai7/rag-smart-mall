# 索引清理工人目标加载当前授权

2026-11-02，延续知识停用缺失查找口径。工人 `loadTargetForActor` 原先先查当前 `maintenance:manage` 再校验目标 id，缺失 `find` 直接 404。本项先规范化 id，再在查找后复核同 actor 当前 DB 权限：空结果撤权 403 非 404；找到后撤权 403 且不返回快照。不触待批 Embedding。本项不改 HTTP `load`/`loadTarget`。

## 行为

既有工人预览保留清理候选观察且不是删除授权。目标 id 先规范化：非法 id 400，且不访问仓储/授权。读取保持独立短事务 READ_COMMITTED/五秒：当前 DB `maintenance:manage` 通过后执行真实 `find`，完成后再复核同一 actor。空结果在撤权时 403 非 404。找到后撤权 403，不返回快照。仍授权的缺失任务 404。查找依赖错误 503 脱敏。无 JWT 的工人路径不走 `principals.current()`。

新复核只缩小解析/查找后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 id 在授权前拒绝；缺失目标后撤权 403 非 404；找到后撤权 403；仍授权的缺失 404；仍授权的找到返回快照；查找后授权查询失败 503；无权限 actor 在查找前拒绝。检查异常分类。单元本身不证明数据库隔离。既有 HTTP 快照项保持。

新增真实容器 IT。仓储 spy 委托真实 `find`，完成后由另线程独立连接提交合成 `maintenance:manage` 撤销。请求应 403 非 404；恢复权限后缺失任务 404。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法目标 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-02 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2189/232 类通过，36.417 秒/00:24:33，零失败/错误/跳过；新增七 unit。`ProductCleanupWorkerTargetAuthorityHttpIT` 次轮 1/1 通过 16.41 秒/00:06:57。新行程 11 次=2 登录+9 应用。缺失查找后独立撤权 403；恢复后 404，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法目标 400 保持。终态 sourceJobId 997421000、authorizedMissing NOT_FOUND，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `b5b1b2e8e816397977dd96c32604b530a6e92a3f13c39d97f23222aabfa4cdbe`，证据 `evidence/product-cleanup-worker-target-final-authority-*20261102.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
