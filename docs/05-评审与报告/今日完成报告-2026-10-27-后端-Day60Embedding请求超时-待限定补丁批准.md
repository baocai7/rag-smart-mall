# Day60 Embedding请求超时候选（2026-10-27，待限定补丁批准）

已补固定非敏感model.embedding-request-timeout管理GET/POST、版本/审计、当前数据库管理员/config权限及独立读取端口；共享Embedding客户端和精确安全路由尚未应用，不能称动态超时已生效或实际HTTP验收通过。

候选新请求按当前超时构造，坏配置/DB失败在预算和传输前拒绝；原连接建立超时、provider/模型/维度/批次、向量协议、重试和每日预算均保留，已构建请求不追溯改变。管理严格confirmed=true/expectedVersion/3..60整数秒、无query/未知/重复/尾随和错误类型，条件退役/插入/审计原子；仅无ACTIVE用精确部署默认，历史最多20。

## 已完成验证

首73中70通过、3新测试因Mockito嵌套response设桩错误；仅修夹具并补跑这3通过（2.138秒，13:50:30），原结果保留，原70未重复。最终73不同用例：新服务11/Controller4/拟议消费者4共19，原Embedding协议/配额/重试等49和模块边界5共54，非首轮全绿/不计76。所有传输mock，无网络/正式模型。

新HTTP IT预备源码与候选消费者独立编译通过（1.421秒，13:51:15），执行集成/应用HTTP/本机Embedding HTTP均0。拟测新MySQL/Redis、当前DB授权、严格输入、并发200/409/审计回滚/坏配置/满池和本机延迟响应；不能挪用旧Chat超时IT作为本功能验收。

保护补丁 `backend/docs/day65/embedding-timeout-consumer-route-proposal.patch` 只改Embedding客户端注入/构造请求超时读取，及管理GET/POST authenticated四行。已向用户提出一次具体批准问题，依据是本任务不擅改并行embedding/安全文件的边界；旧Chat和AI入口许可未扩展到此。7新main、2管理单测和1预备HTTP IT在根，消费者测试暂仅候选快照，避免未批准接线时破坏根编译。未跳过已有测试或应用保护文件。

## 证据和限制

`embedding-timeout-proposal-validation-20261027.json` SHA-256 `952dbfc870b1cac5f07f47c811bfb74b834516d9485c142866cf3bec1f6d291e` 保存分阶段966/968普通输入、逐例/失败类型、补丁及2保护文件root==before。临时日志hash只表归档时存在；无共享target/env/认证/前端拷贝，无已发布迁移/并行源码修改，不是根构建/全量或P0系统验收。

另核对B21订单支付时长：现用创建时间统一扫描，直接动态改值会作用既有订单，因此未修改该语义或照搬前端Mock。下一步待本具体补丁许可，再做限定接线和新隔离环境审批/真实HTTP；正式provider/资料、独立质量、UI/费用/容量/多实例及全角色系统仍待。未自动提交或推送。

## 13:53新增配置Bean后的启动回归

候选快照主应用启动/安全18/18通过（6.325秒，Maven8.672秒，13:53:57结束），未重复之前已通过的73项。累计91不同定向用例跨阶段；HTTP仍仅预备/编译，实际集成和模型请求0。追加证据embedding-timeout-candidate-startup-20261027.json（969普通输入）绑定原候选证据和新启动JUnit，原73项hash不覆盖。具体保护补丁许可仍待答复，不因新增回归而重复询问或应用保护文件。
