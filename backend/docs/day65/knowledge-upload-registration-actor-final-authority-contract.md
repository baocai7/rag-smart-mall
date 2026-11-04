# 知识上传登记 actor 角色撤销

知识上传登记 HTTP IT 抽 KnowledgeUploadRegistrationHost 后转为删除 PRODUCT_OPERATOR 测试操作员自己的 sys_user_role；清理场景共用 host。原 IT 保留全局 sys_role_permission 剥离。连接池调至 4。知识管理大用例仍跳过。

## 结果

1 个 HTTP IT 首轮全过（登记闸 41 次+清理伴生 76，23:21:16）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:52/23:38:23。30 输入/3 证据 HASHES_MATCH，manifest `002e7e8155118bafe36a555780dfe633e6eea1d855f441a12c5e90ac91804242`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
