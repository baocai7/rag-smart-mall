# 类目软删除写后的当前授权（actor 角色撤销）

既有 DELETE `/admin/categories/{categoryId}?version=` 已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚行仍存活，成功 204，事务无法开启 503，非法版本 400。既有全局权限剥离 HTTP IT 保持。生产代码无改动，不触 Embedding、售后、模型生成。

## 结果

新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998901，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-delete-actor-final-authority 契约/证据。下一项类目列表/属性 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。主 manifest SHA256 `4d3496e49796fcd7c59f465a3e73b86cc6d81fc83008081c4f5e1fc80c5355a8`。Gate NOT_EVALUATED；末次检查到响应窗口保持。
