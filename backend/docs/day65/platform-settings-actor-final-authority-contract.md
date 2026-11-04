# 平台设置窗口 actor 角色撤销

把 Chat 超时、助手入口、模型预算、助手请求速率、回答引用、订单支付保留、知识检索七个仍以全局重命名 `config:manage` 撤权的 HTTP IT，转为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role；恢复时补回角色。原 *SettingsHttpIT 保留权限码重命名。跳过 EmbeddingTimeout（待批 Embedding 客户端/安全匹配）与 OwnedFailedMediaDiscovery（catalog 权限 ID 重命名/MinIO，另窗）。

## 结果

7 个 HTTP IT 首轮全过（合计 435 次请求）；撤权读/写均 403、恢复后成功。全量单测 2943/296 类 00:27/15:53:06，生产无改动。32 输入/8 证据 HASHES_MATCH，manifest `de403e2811b309f4888b0b43f4c557f6a52f7e54bf98b6fa92aaec50ee8cd067`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
