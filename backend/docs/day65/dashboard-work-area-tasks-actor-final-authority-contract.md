# 看板工作区待办 actor 角色撤销

把履约/客服/平台/商品四类看板工作区待办 HTTP IT 中仍以全局重命名 sys_permission 撤权的路径，转为删除对应用户自己的 sys_user_role；恢复时补回原角色。原 Dashboard*TasksHttpIT 保留权限码重命名粒度（含商品 index-job 单权限、平台双权限）。生产侧 DashboardService 计数改为：JWT 工作角色只提名候选指标，仅保留当前 DB 仍授予的指标（修暖 JWT 仍含 PLATFORM_ADMIN 时 membership 已删导致 countView 403）。

## 结果

4 个 HTTP IT 首轮全过（履约 64+客服 42+平台 38+商品 46，15:18–15:21）；撤权用例均 403、恢复后成功。全量单测 2943/296 类 00:27/15:21:48（新 1 unit）。31 输入/5 证据 HASHES_MATCH，manifest `dd0faf031853ef56ddae6c7827fc523059e7542b5e6b736c99e6552a6bf01268`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
