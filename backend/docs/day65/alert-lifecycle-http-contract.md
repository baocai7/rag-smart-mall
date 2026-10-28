# 平台告警操作与审计 HTTP 验证

2026-10-26 新增 `AlertLifecycleHttpIT`，验证现有接口；生产源码、路由、配置和迁移均未修改。

- `GET /api/v1/admin/platform/alerts`：沿用 status/severity/component/limit 筛选；非法筛选400/ERR-001。
- `POST /api/v1/admin/platform/alerts/{alertId}/acknowledgement`：只允许 OPEN→ACKNOWLEDGED，保存当前操作者和确认时间。
- `POST /api/v1/admin/platform/alerts/{alertId}/closure`：只允许 ACKNOWLEDGED→CLOSED，保留原确认信息并记录关闭时间。
- 沿用 `alert:manage` 方法权限和数据库授权。匿名401、无权角色及伪高JWT403；缺失404、零ID400、状态不符409。没有新增工作角色限制、权限模型或缓存失效规则。

成功操作与一条ALERT_EVENT审计在同一MySQL事务内完成。查询核对操作者948001、单一PLATFORM_ADMIN、SUCCESS、目标ID、action_code、after_json.status及审计trace与HTTP响应X-Trace-Id一致。重复操作无新增审计；两个真实并发确认一项200、一项409，只产生一条成功审计。

故障夹具只在本轮隔离库新增控制表/触发器，限948103的确认/关闭审计插入返回SQLSTATE45000。确认失败后仍OPEN、确认人/时间空、审计0；关闭失败后仍ACKNOWLEDGED、原确认时间保留、关闭时间空、已有审计1。关闭故障后恢复成功。预期500/ERR-017脱敏，无触发器消息/SQL；这不是数据库断连或未知提交证明。暖授权耗尽真实连接池，关闭503且状态/审计不变，连接恢复后成功。

工作台计数随业务操作依次3→3（确认仍待办）→2→1→0，明细同步移除已关闭告警。最终3告警CLOSED、成功审计6、聊天消息/trace/索引任务0。初始告警为SQL夹具，非自动监控生成；身份实际登录、状态变更均使用业务HTTP。

首轮8项服务/架构通过；新IT前两轮分别因测试误期望422及无符号BIGINT对象类型比较失败，仅修断言，失败保留。随后仅重编译/重跑新IT，最终1/1、36次应用HTTP含3登录通过，IT17.177秒/Maven19.330秒，19:45:47结束。前11/16次失败请求不计通过样本，8检查未重复，不运行正式模型、UI、真实断连、进程死亡、多实例或系统Gate。

908份普通输入独立当前快照，907份Java/迁移/POM与3证据一次HASHES_MATCH，默认YAML另绑hash、新IT匹配。输出`/private/tmp/backend-alert-lifecycle-20261026`，无共享target/env/认证/前端。运行批准仅当轮新MySQL/Redis及合成数据自动清理，不授权既有数据库/Docker数据操作。证据`evidence/alert-lifecycle-{http,summary,build-inputs,manifest,freshness}-20261026.json`；临时日志hash仅表归档时存在，JUnit/HTTP/分轮输入已保存。
