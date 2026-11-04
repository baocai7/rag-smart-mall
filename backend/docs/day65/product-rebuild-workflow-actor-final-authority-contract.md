# 全量重建 workflow actor 角色撤销

全量重建 workflow HTTP IT 的当前 maintenance:manage 撤权改为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role，恢复时补回角色；保留给 PRODUCT_OPERATOR 临时授予 maintenance:manage 的夹具。原 workflow IT 保留。修复 workflow / 知识管理大用例 / 上传登记因场景类硬耦合或原 IT 已失败而跳过。

## 结果

1 个 HTTP IT 首轮全过（81 次请求，22:26:04）；撤权用例 403、恢复后成功。全量单测 2930/295 类 00:28/22:26:52。26 输入/2 证据 HASHES_MATCH，manifest `1bde04bc4b1d0e76e711fd0067a0eed5bb1e1b30bf18fb4cc7a977fce4485199`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
