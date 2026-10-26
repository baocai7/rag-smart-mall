# 审计导出运行年龄与文件回收

`smart-mall.admin.audit-export.max-running-age-seconds` 默认 900，必须为正数。恢复扫描把开始时间（旧数据为空时用创建时间）超过阈值的 AUDIT_EXPORT/RUNNING 任务标为 FAILED，错误码 EXPORT_WORKER_TIMEOUT，不自动重新申请、审批或生成。该阈值在扫描时生效，是执行年龄策略，不是心跳存活检测或实时中断；慢于阈值的合法导出也可能被终止，应按部署的导出上限配置。旧 worker 在任务失败后不能将其提交为 SUCCEEDED，重新导出需要新的申请和独立审批。

失败文件扫描每批最多 50 条，只匹配 FAILED 的 AUDIT_EXPORT 任务、当前配置的 bucket、固定任务对象 key、EXPORT 业务类型及与 requested_by 相同的文件创建人。先成功删除对象，再将文件元数据改为 DELETED；对象存储或数据库清理失败时保留候选，后续扫描重试。不会把失败文件激活或改成可下载，正常 RUNNING/SUCCEEDED 不在此清理范围。

默认初次清理等待 60 秒、间隔 60 秒，沿用 `smart-mall.admin.audit-export.cleanup-initial-delay-ms`、`cleanup-interval-ms`。该扫描和过期成功导出清理是两个任务；两者均受 `smart-mall.admin.audit-export.enabled` 控制。关闭 worker 时不执行这些周期任务。没有新增迁移，使用既有 V1/V14 字段与 V15 对象 key 索引。

集成验证通过显式调用生产 poll/cleanup 方法、控制临时库 started_at 来模拟领取后停滞，不是真实进程崩溃或调度计时测试。仍需独立评估长期停顿后旧进程晚到写入、存储列表级孤立对象对账和多进程调度行为；本机制保证已失败任务不发布，不承诺任意崩溃窗口的物理对象都能瞬时回收。
