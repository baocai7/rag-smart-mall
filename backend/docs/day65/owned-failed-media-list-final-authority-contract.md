# 本人失败媒体列表读后的当前授权

2026-11-01，延续知识清理读后复核口径。GET `/api/v1/admin/files/product-media/failed` 原先只在读前核对 `catalog:manage`，再于 REPEATABLE_READ 只读事务中直接返回装配页；列表 SQL 完成后若另一事务提交撤权，自然重放仍可能把本人 FAILED 元数据交给已失权调用方。恢复 POST、上传补偿、静默期与对象存储事务外边界保持既有口径，本项只收紧列表返回前的授权窗口。

## 行为

既有 GET 保留 page/size、字段白名单、创建人/配置桶/PRODUCT_MEDIA/FAILED 未软删范围，不允许客户端范围参数。列表改为独立只读 REQUIRES_NEW/READ_COMMITTED/五秒短事务：真实 `countOwnedFailed`/`findOwnedFailed` 装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，最终授权依赖错误保持原 DataAccess 传播（不伪装成空成功或固定 503 文案），不返回已读页。查空页同样先复核。

成功角色范围、no-store、未知 MIME 归一、MinIO 暂停仍可返回数据库元数据保持。新复核只缩小读后窗口，不新增路由/DDL/字段，不改变恢复 POST。列表仍不探测对象存在、不查询引用、不承诺可恢复。

最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。恢复写路径仍是读前授权后直接调用内核，本项不覆盖。

## 验证设计

新增列表一项三参数化执行：`findOwnedFailed` 完成后撤权、改变身份或使最终授权数据库读取失败。检查异常分类，且读后复核已执行。单元本身不证明数据库回滚。最终授权依赖失败保持 DataAccess，不包装成空成功。

在既有 OwnedFailedMediaDiscoveryHttpIT 增一次真实 HTTP 观察。仓储 spy 委托真实 SQL `findOwnedFailed`，在当前事务内完成读取后再由另线程独立连接提交合成权限撤销。请求应 403，不返回页；恢复权限后原发现/恢复链仍通过。保留旧暖 JWT 当前撤权、满池 503、非法 query、归属隔离与确认恢复。

只有新合成容器/账户/PNG，真实 JWT、SQL、MinIO、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1742/228 类通过，24.777 秒/16:11:48，零失败/错误/跳过；新增三 unit（列表读后撤权/身份改变/授权依赖失败）。`OwnedFailedMediaDiscoveryHttpIT` 首轮 1/1 通过 23.84 秒/16:12:18。发现旅程 28 次 HTTP=前阶段 27+本项 1。列表读后独立撤权 403；恢复后发现 ID 仍来自 GET、确认恢复 200，终态本人可见 FAILED 2、外人 FAILED 保留、1 ACTIVE 对象。3 登录，模型 0。

3 自有 Java（1 生产修改、2 测试扩展）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `a9581a5ee3499dc2bf55475a567cc0ed49d2482d8ec14e92783677fdc8b53b72`，证据 `evidence/owned-failed-media-list-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和列表 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对本人失败媒体恢复写后授权或其它独立当前授权窗口，不触待批 Embedding，继续后端开发。
