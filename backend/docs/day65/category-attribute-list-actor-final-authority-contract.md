# 类目属性列表读后的当前授权（actor 角色撤销）

既有 GET `/admin/categories/{categoryId}/attributes` 已在 `findManagedByCategory` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，非法 ID 400，成功 200，事务无法开启 503，非法 ID 400。原 HTTP IT 保持。生产代码无改动，不触 Embedding、售后、模型生成。

## 结果

新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998931，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-attribute-list-actor-final-authority 契约/证据。下一项类目属性创建写后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。主 manifest SHA256 `573574e155f3f612fd4d424c618a1224f9a975264ac27832d14ccc3cc8bf5205`。Gate NOT_EVALUATED；末次检查到响应窗口保持。
