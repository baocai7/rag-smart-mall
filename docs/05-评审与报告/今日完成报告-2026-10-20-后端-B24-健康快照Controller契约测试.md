# 后端切片：B24 健康快照 Controller 契约测试

日期：2026-10-20

## 完成内容

- 扩展 `AdminHealthControllerTests`，验证健康聚合响应中的队列名称、pending/failed 数量和失败任务字段按端口快照原值映射。
- 验证失败时间保留，`checkedAt` 使用 UTC 偏移；当 `taskSnapshot()` 返回 `null` 时，Controller 返回空队列和空失败任务集合。
- 通过反射验证健康端点继续要求 `@PreAuthorize("hasAuthority('health:read')")`。

## 验证

- 定向测试：`AdminHealthControllerTests` 5/5 通过。
- 模块全量单元测试：`smart-mall-app` 467/467 通过，0 失败，0 错误，0 跳过。
- `git diff --check` 通过。

## 边界与未验证项

- 本切片只补 Controller 契约测试，没有改变健康接口实现、数据库迁移或前端代码。
- Docker/Testcontainers 当前不可用，因此真实 MySQL/Flyway 回放、MinIO、外部 provider、Actuator 真实依赖状态和 HTTP 鉴权联调未验证。
- 既有未提交改动均保留；未读取或提交秘密，未删除文件或 Docker 数据，未提交或推送代码。

## 下一项

下一项为 `ActuatorAdminHealthSnapshotAdapter` 隔离单元契约：验证 Actuator 状态与模型配置摘要映射、队列快照和失败错误脱敏；真实 SQL/Flyway 集成验证待 Docker 可用后执行。
