# 品牌启停写后的当前授权（actor 角色撤销）

既有 PATCH `/admin/brands/{brandId}/status` 已在 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor 角色撤销 HTTP 围栏：撤权 403 且同事务回滚，事务无法开启 503，非法请求体 400，成功 200。既有全局权限剥离 HTTP IT 保持。生产代码无改动，不触 Embedding、售后、模型生成。

## 结果

新1unit、工作区全量2918unit/295类00:30/16:38:28；相关IT首轮通过00:20/16:21:38。新行程11次=2登录+9应用；写后独立撤权403且状态仍ENABLED、版本仍1，恢复后200 enabled false version 2。终态 userId 998851、brandId 998851001，模型0。3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-status-actor-final-authority 契约/证据。下一项品牌删除 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。主 manifest SHA256 `22a9420fcc6fee00e78928f361b87cca766e56817bd61a227f41ac5621c4c22b`。Gate NOT_EVALUATED；末次检查到响应窗口保持。
