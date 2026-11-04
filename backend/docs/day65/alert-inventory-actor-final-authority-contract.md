# 告警生命周期与库存权限 actor 角色撤销

把告警生命周期与库存权限两个仍以全局剥离角色权限（DELETE sys_role_permission）撤权的 HTTP IT，转为删除合成自定义告警角色用户 / 库存操作员自己的 sys_user_role；恢复时补回原角色。原 AlertAuthorityHttpIT / InventoryAuthorityHttpIT 保留全局剥离。生产无改动。

## 结果

2 个 HTTP IT 首轮全过（告警 47 次+库存 39 次，14:12:21）；撤权用例均 403、恢复后成功。全量单测 2942/296 类 00:28/15:06:49。27 输入/3 证据 HASHES_MATCH，manifest `e77661c7520a790174a33d05eb7b5857f1578c9c7807fc9568a0f9eb85bf10d2`。Gate NOT_EVALUATED；不触 Embedding、售后、模型生成。
