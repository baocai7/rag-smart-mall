# 平台告警列表过滤先解析与读后当前授权

2026-11-01，延续商品索引诊断读后复核口径。GET `/api/v1/admin/platform/alerts` 原先先查当前 `alert:manage` 再解析 status/severity/component/limit。非法过滤会打到授权查询。列表读后复核已有；缺失告警在确认/关闭时原先 404 不复核。不触待批 Embedding 客户端/安全匹配。

## 行为

既有 GET 保留运营告警队列且不是删除授权。过滤与 limit 先规范化：未知枚举或越界 400，且不访问仓储/授权。读取改为独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务：当前 DB 告警权限通过后执行真实 `find`，完成后再复核同一 actor 当前资格。权限撤销或身份改变抛 403，不返回列表。列表依赖错误 503 脱敏。成功 200 no-store。JWT 角色不符仍 403。确认/关闭缺失告警在撤权时 403 非 404。

新复核只缩小解析/读后窗口，不新增路由/DDL/字段。最终授权之后到响应仍有窗口，不宣称撤权与返回全程永久互斥。

## 验证设计

新增七项：非法 status/severity/component/limit/非数字 limit 在授权前拒绝；列表完成后撤权；缺失告警后撤权 403 非 404。检查异常分类。单元本身不证明数据库隔离。既有告警授权项保持。

新增真实 HTTP IT。仓储 spy 委托真实 `find`，完成后由另线程独立连接提交合成 `alert:manage` 撤销。请求应 403；恢复权限后原快照 200。保留匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400。

只有新合成容器/账户，真实 JWT、SQL、Redis、事务；无真实 provider/业务库、DDL、新路由或权限。测试只验证当前单进程受控竞争。结果和固定输入哈希另见本项 evidence 与报告。

## 2026-11-01 固定输入结果

工作区 `mvn -f backend/smart-mall-app/pom.xml test` 全量单测 2076/230 类通过，28.971 秒/22:41:51，零失败/错误/跳过；新增七 unit。`AlertListFilterAuthorityHttpIT` 首轮 1/1 通过 17.68 秒/22:41:12。新行程 11 次 HTTP=2 登录+9 应用。读后独立撤权 403；恢复后 GET 200，匿名 401、错误角色 403、暖 JWT 403、池满 503、非法查询 400 保持。终态 alertId 997261001，模型调用 0。

3 自有 Java（1 生产修改、2 测试）、当前 28 声明输入/4 数据证据 HASHES_MATCH，V1–V22/三 POM/安全/Embedding 保持；原待批 Embedding 超时补丁未应用。本轮未做独立 `/private/tmp` 全树副本。主 manifest SHA256 `5a369eb4a8b1189e6254ea22c81056b1b4b560234ca01779b52bd78bc03c7ad0`，证据 `evidence/alert-list-filter-final-authority-*20261101.json`。

哈希仅声明字节完整性，Gate 仍 NOT_EVALUATED；末次检查/响应窗口保持。无新 DDL/路由/既有业务库/真实秘密/提交推送部署。下一项只读核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，继续后端开发。
