# 品牌更新写后的当前授权（actor 角色撤销）

2026-11-03，延续品牌更新既有写后围栏。PATCH `/api/v1/admin/brands/{brandId}` 原先已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；既有 HTTP 仍全局剥离角色权限。本项补写后独立提交 actor 角色撤销围栏：撤权 403 且同事务回滚名称与版本，事务无法开启 503，非法请求体 400，成功 200。生产代码无改动，不触 Embedding、售后、模型生成。

## 结果

新1unit、工作区全量2917unit/295类；相关IT第二轮通过00:18/16:13:54（首轮因 Docker 停止/容器断连未发出请求），全量00:36/16:17:39。新行程11次=2登录+9应用；写后独立撤权403且名称仍原值、版本仍1，恢复后200 version 2。终态 userId 998841、brandId 998841001、name Updated brand fence、writeAfterRevocation true，模型0。3 自有 Java（生产无语义改动、2 测试）、28 声明输入/4 证据 HASHES_MATCH，主 manifest SHA256 `fb183044112f9894e6586b5758f61c1c7f7976a0fd56edbf6e896713f4e8f159`。Gate NOT_EVALUATED；末次检查到响应窗口保持。下一项品牌启停 later-style。
