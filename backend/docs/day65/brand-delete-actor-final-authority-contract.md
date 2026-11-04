# 品牌软删除写后的当前授权（actor 角色撤销）

既有 DELETE `/admin/brands/{brandId}?version=` 已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor 角色撤销 HTTP 围栏：撤权 403 且同事务回滚行仍存活，事务无法开启 503，非法版本 400，成功 204。既有全局权限剥离 HTTP IT 保持。生产代码无改动，不触 Embedding、售后、模型生成。

## 结果

新1unit、工作区全量2919unit/295类00:29/16:39:58；相关IT首轮通过00:17/16:39:19。新行程11次=2登录+9应用；写后独立撤权403且行仍存活、版本仍1，恢复后204。终态 userId 998861、brandId 998861001、deleted true，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-delete-actor-final-authority 契约/证据。下一项类目创建 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。主 manifest SHA256 `29de3b3ec152ff276cb1506c6cacdf41236a7701c2c37d58bae07455fade307b`。Gate NOT_EVALUATED；末次检查到响应窗口保持。
