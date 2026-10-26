# B01 客服活跃咨询待办明细契约

`GET /api/v1/admin/dashboard?view=tasks&metric=SUPPORT_ACTIVE&page=1&size=10` 返回客服工作区活跃咨询的最小元数据，成功200/no-store。

当前数据库身份必须同时具有CUSTOMER_SERVICE工作角色及cs-conversation:read权限。单一管理员即使拥有该权限，也需明确兼任客服工作角色才能取得此B01明细；原CS-01队列API的授权不在本切片更改。JWT声明不能扩权，缺角色或权限403，无身份401。

## 可见范围与状态口径

现有CS-01后台只读咨询队列允许获授权员工跨用户、游客读取结构化元数据，本工作台沿用该全局客服工作范围；不按客服本人user_id筛选，也不接客户端owner或仓库范围。消费者个人会话的owner校验保持独立；这里不授权读取会话正文、用户身份或接管。

与B01原计数共用DashboardTaskReadSql，限定ai_chat_session.status=ACTIVE、deleted_at为空、expires_at为空或严格大于查询时刻。CLOSED、DELETED、软删、已过期均不展示；ACTIVE但ai_paused为真的会话仍计入，与现有计数一致，不把活跃咨询冒充待接管工单。

明细在同一只读REPEATABLE_READ事务中先取数据库UTC_TIMESTAMP(3)，以同一参数判断total和当前页的过期条件，避免两个SQL之间过期导致计数/页不一致。按last_message_at DESC、id DESC稳定排序。generatedAt为响应生成时间，不是内部过期判定asOf。不同HTTP请求可见业务变化；一次查询开始时有效、随后过期的会话可在该次快照出现，后续请求排除。

## 参数与返回

- 只接受单个view/metric/page/size；view=tasks，metric为精确大写SUPPORT_ACTIVE。page默认1、范围1–200；size默认10、范围1–50。未知、重复、非法数字/前导零、userId/ownerId/guestKey/warehouseId/status/intent等均400。
- 外层为generatedAt、metric、total、page、size、items。每项仅字符串id/resourceId（同一会话行ID）、固定taskType=SUPPORT_CONVERSATION、status=ACTIVE、updatedAt（最近消息时间last_message_at）、固定route=/cs/inbox；errorCode省略。
- SQL不选择session_no、title、user_id、guest_key_hash、消息原文、trace或反馈；不联查消息、用户、长期偏好或工具日志。ID为任务资源标识，不代表个人身份或取得消息读取授权。
- 页外200/空items且保留真实total。连接、查询、数据库快照时间不可用或无效投影503/ERR-009，不伪装为零。角色权限检查先于业务查询事务。

固定route对应已有客服入口，没有编造前端未实现的会话ID深链；页面与业务API仍独立鉴权。没有改迁移、共享安全链、导购/知识/审计、原CS-01服务或前端；没有工单创建、接管、质量报表或模型调用。

## 验证边界

当前根工作区另一聊天未完成的导购历史投影编译阻塞未变化。本切片在保留的03:40平台待办兼容性依赖基线上叠加B01源码，使用独立Maven输出及隔离MySQL/Redis；不能外推当前共享工作区编译、全量单测或系统Gate。

真实HTTP覆盖不同工作角色、显式兼任、伪高JWT、跨两位用户及游客的客服元数据、删除/关闭/过期过滤、分页、计数一致性、字段白名单、权限变化及暖/冷数据库故障恢复。权限夹具临时重命名隔离权限码并显式失效合成用户缓存，不等同生产权限定义变更或全局即时撤权。关闭会话使用SQL夹具，不是关闭业务API验收。

另有一次直接仓储验证：真实JDBC/REPEATABLE_READ，在实际count完成后注入SELECT SLEEP(2)，使合成会话过期；同一asOf下count/页仍含4条，下一次实际HTTP排除过期项为3条。这是内部过期边界验证，不计为HTTP样本，不是容量或多进程并发验收。

实际数量和源码绑定见`evidence/dashboard-support-tasks-{http,regressions,summary,build-inputs,manifest,freshness}-20261025.json`。履约后续见dashboard-fulfillment-tasks-contract.md；根重集成、前端、启用依赖健康补证、正式provider/索引数据及完整B01/G4/P0保持待办。
