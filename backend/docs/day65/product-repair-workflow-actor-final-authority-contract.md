# 修复 workflow actor 角色撤销

修复 workflow HTTP IT 抽 ProductRepairWorkflowHost 后转为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role；清理/删除/对账/作用域场景共用 host。原 workflow IT 保留全局 sys_role_permission 剥离。连接池调至 4 且 cleanup unavailable 占满 4 连接。知识管理大用例 / 上传登记仍跳过。

## 结果

1 个 HTTP IT 首轮全过（主闸 53 次请求+伴生 109，22:46:18）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:33/22:47:45。31 输入/6 证据 HASHES_MATCH，manifest `465f62620d23f9b38e87f0a5177c4c597a81b23d5a8db607516500ed90808005`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
