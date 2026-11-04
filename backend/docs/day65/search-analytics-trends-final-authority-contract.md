# 搜索分析趋势读后的当前授权

2026-11-01，延续搜索分析列表读后复核口径。GET `/api/v1/admin/catalog/search-analytics/trends` 原先只靠 JWT `@PreAuthorize("hasAuthority('catalog:manage')")`，再于默认隔离只读事务中直接返回按日填空聚合；趋势 SQL 完成后若另一事务提交撤权，自然重放仍可能把日聚合交给已失权调用方。列表 GET 读后授权保持既有口径，本项只收紧趋势返回前的授权窗口。

## 行为

既有 GET 保留 from/to 必填 ISO 日期、最多 90 天闭区间、缺日填零与字段。日期解析仍在授权前完成，非法或超范围 400 且不访问仓储。趋势改为独立只读 REQUIRES_NEW/READ_COMMITTED/五秒短事务：当前 DB `catalog:manage`（ACTIVE 用户 + ACTIVE 角色，不额外过滤 role_code）通过后执行真实 `findDailyTrends`，装配完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，最终授权依赖错误 503 脱敏，不返回已读点。

成功角色范围、no-store、缺日填零保持。新复核只缩小读后窗口，不新增路由/DDL/字段，不改变列表。最终复核之后到响应仍有窗口，不宣称撤权与返回全程永久互斥；外部任意修改历史权限也不在本项范围。

## 验证设计

新增五项：缺认证与当前授权不足在查询前拒绝；`findDailyTrends` 完成后撤权、改变身份，以及趋势最终授权数据库失败。检查异常分类，且读后复核已执行。单元本身不证明数据库回滚。最终授权依赖失败包装为 503 脱敏。

在既有 SearchAnalyticsAuthorityHttpIT 增七次真实 HTTP 观察。仓储 spy 委托真实 SQL `findDailyTrends`，在当前事务内完成读取后再由另线程独立连接提交合成权限撤销。请求应 403，不返回点；恢复权限后原趋势 200。保留匿名 401、错误角色 403、暖 JWT 撤权、非法区间 400。

只有新合成容器/账户/`mall_search_log` 夹具，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争，不证明正式资料质量、容量、多实例或整个系统 Gate。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 1761/228 类通过，24.233 秒/16:33:26，零失败/错误/跳过；新增五 unit。`SearchAnalyticsAuthorityHttpIT` 首轮 1/1 通过 16.03 秒/16:33:56。分析行程 18 次 HTTP=前阶段 11+本项 7。趋势读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、非法区间 400 保持。终态合成检索日志 2 行，模型 0。

6 自有 Java（4 生产修改、2 测试）、当前 31 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `dc327c931fef077bcb941b60cf73cde001675df0e6ed9df8f85c106f205a89c4`，证据 `evidence/search-analytics-trends-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口和趋势 REQUIRES_NEW 外层限制保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，继续后端开发。
