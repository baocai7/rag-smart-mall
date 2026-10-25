# 后端切片：B24 DEAD Outbox 失败详情映射

日期：2026-10-20

## 完成内容

- 核对 `ops_outbox_event` schema：终态为 `DEAD`，失败字段为 `last_error`，重试次数为 `retry_count`，完成时间为 `processed_at`；该表没有 `finished_at`。
- 将 DEAD Outbox 记录加入管理员健康快照失败任务查询，返回字符串 ID、`OUTBOX_<event_type>` 类型、`<aggregate_type>:<aggregate_id>` 目标、重试次数和 `processed_at`。
- `last_error` 继续经过错误码白名单映射；未识别内容统一返回受控文案，不向 API 暴露原始值。
- 新增隔离测试验证 DEAD Outbox 任务字段映射及受控错误文案，并断言失败任务 SQL 覆盖 Outbox DEAD 状态与 `processed_at`。

## 验证

- 定向测试：`ActuatorAdminHealthSnapshotAdapterTests` 4/4 通过。
- `smart-mall-app` 全量单元测试：471/471 通过，0 失败、0 错误、0 跳过。
- Maven 成功编译主代码和测试代码；编译存在既有弃用 API、缺失 FindBugs 注解类和未检查泛型等警告。
- `git diff --check` 在本报告和计划更新后待最终执行。

## 边界与未验证项

- 未修改 Flyway、前端或其他既有改动。
- 测试通过 Mockito/RowMapper 验证映射，不代表 MySQL `UNION ALL`、`ORDER BY` 与 `LIMIT` 在目标 MySQL 版本的集成验证。Docker/Testcontainers 当前不可用，该 SQL 集成验证仍待环境恢复。
- 保留工作区已有未提交内容；未读取或提交秘密，未删除文件或 Docker 数据，未提交或推送代码。

## 下一项

继续核对 B24 健康与任务展示剩余 API/UI 契约，并在 Docker/Testcontainers 可用时验证失败任务 UNION SQL、真实 Flyway 和管理端 HTTP 权限。
