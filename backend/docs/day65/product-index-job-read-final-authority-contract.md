# 商品索引任务列表/详情读后的当前授权

2026-11-01，延续失败媒体读后复核口径。GET `/api/v1/admin/catalog/index-jobs` 与 `/{jobId}` 原先只在读前核对当前 `index-job:manage`/`catalog:manage`，再于默认隔离只读事务中直接返回装配页或详情；列表/详情 SQL 完成后若另一事务提交撤权，自然重放仍可能把任务元数据交给已失权调用方。重试 POST 写后授权、Outbox 原子性与审计边界保持既有口径，本项只收紧列表/详情返回前的授权窗口。

## 行为

既有 GET 保留 productId/jobType/status/stage、page/size、字段与只返回 PRODUCT_UPSERT/PRODUCT_DELETE。列表/详情改为独立只读 REQUIRES_NEW/READ_COMMITTED/五秒短事务：真实 `findPage`/`findDetail` 装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，最终授权依赖错误保持原 503 脱敏，不返回已读页或详情。查无详情也先复核再 404。

成功角色范围、no-store、筛选归一化保持。新复核只缩小读后窗口，不新增路由/DDL/字段，不改变 retry。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。

## 验证设计

新增列表/详情共六项：`findPage`/`findDetail` 完成后撤权、改变身份，以及列表最终授权数据库失败；缺失详情读后撤权须 403 而非 404。检查异常分类，且读后复核已执行。单元本身不证明数据库回滚。最终授权依赖失败保持既有 503 脱敏。

在既有 ProductIndexJobRetryHttpIT 增三次真实 HTTP 观察。仓储 spy 委托真实 SQL `findPage`/`findDetail`，在当前事务内完成读取后再由另线程独立连接提交合成权限撤销。请求应 403，不返回页/详情；缺失详情不回 404。恢复权限后原非商品/缺失 404 与重试链仍通过。

只有新合成容器/账户/失败任务夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1751/228 类通过，23.858 秒/16:21:56，零失败/错误/跳过；新增六 unit。`ProductIndexJobRetryHttpIT` 首轮 1/1 通过 16.29 秒/16:22:19。重试行程 33 次 HTTP=前阶段 30+本项 3。列表/详情/缺失详情读后独立撤权三次 403；恢复后原 404/重试/审计链保持。终态 4 队列对/4 审计，模型 0。

3 自有 Java（1 生产修改、2 测试扩展）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `1b6b05940024356da0a8ebc30465787e74cf36f570d5b43c014b199185932466`，证据 `evidence/product-index-job-read-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
