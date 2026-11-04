# 非标后台窗口 actor 角色撤销

把清理 worker 目标缺失、平台设置、看板快捷入口、知识失败脱敏四个非标 HTTP IT 转为删除测试管理员自己的 sys_user_role；看板快捷入口的部分权限撤与全撤均改为删角色。原 IT 保留。跳过知识管理大用例（原 IT 在 pool=2 下并发/进程内 RR 探针已失败）、上传登记（清理场景硬耦合原类）、重建/修复 workflow。

## 结果

4 个 HTTP IT 首轮全过；全量单测 2930/295 类 00:28/21:51:29。29 输入/5 证据 HASHES_MATCH，manifest `6714d902b808877eb548c582190c3a6f2df61ac52a7db4b8b99f0a66f0c6e622`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
