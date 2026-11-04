# 知识管理大用例 actor 角色撤销

知识管理大用例 HTTP IT 转为删除 PRODUCT_OPERATOR 测试操作员自己的 sys_user_role；连接池调至 4，sql-unavailable 占满 4 连接；重试写后撤权改为 scheduleRetry 后 DriverManager revokeDirect（与 KnowledgeIndexJobRetryFinalAuthority 同窗）。原 IT 保留全局 sys_role_permission 剥离（pool=2 下 RR 探针仍失败）。

## 结果

1 个 HTTP IT 首轮全过（97 次请求，11:57:00）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:28/11:58:36。26 输入/2 证据 HASHES_MATCH，manifest `f11e65d228c5b6a97a3e0c2a051d1d1bc4684828362ff97baaf01f4276652ec3`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
