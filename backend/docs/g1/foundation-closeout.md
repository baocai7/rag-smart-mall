# G1 工程底座收口记录

> 更新日期：2026-09-20
> 当前结论：`IN_PROGRESS`

## 1. 本批交付

- [x] API 基础路径统一为 `/api/v1`；
- [x] consumer/admin/internal 三组 OpenAPI 配置；
- [x] 成功响应补齐稳定 `code/message/data/traceId/timestamp`；
- [x] 冻结基础错误、分页、幂等请求头和 SSE 外层结构；
- [x] 精确 CORS、安全响应头和 staging/prod HTTPS origin 校验；
- [x] staging/prod 密钥完整性和 DB/MinIO/ES 资源隔离门禁；
- [x] ArchUnit 增加“跨域只能依赖 application 层”约束；
- [x] MySQL 8.0.36 Testcontainers + Flyway V1-V3 集成测试进入 Maven `verify`；
- [x] 明确已发布 V1-V3 不拆分、不改写，后续迁移只能前向追加。

## 2. 已验证

| 检查 | 结果 | 说明 |
|---|---|---|
| Java 编译 | PASS | 新增 main/test 源码编译通过 |
| 单元与 Spring 上下文测试 | PASS | 18 项，0 failure，0 error |
| ArchUnit | PASS | 5 项规则通过 |
| OpenAPI 分组 | PASS | default/consumer/admin/internal 均返回 200 |
| CORS 与安全头 | PASS | 精确开发 origin 和三个安全响应头已验证 |
| Testcontainers 启动 | PASS | Testcontainers 1.21.4 已连接 Docker Desktop 29.3.1，并启动 MySQL 8.0.36 临时容器 |
| Flyway 迁移门禁 | PASS | V1-V2 执行 2 次，V3 升级执行 1 次，重复迁移 0 次，validate 通过 |
| 完整 Maven 门禁 | PASS | Reactor 3/3 SUCCESS；共 23 项测试，0 failure，0 error，0 skipped |

## 3. Testcontainers 验收内容

`FlywayMigrationIT` 已验证：

1. MySQL 8.0.36 空库执行 V1-V2；
2. 同一数据库从 V2 升级到 V3；
3. 再次执行迁移时 `migrationsExecuted=0`；
4. Flyway validate 通过；
5. 75 张业务表存在；
6. 生成列、CHECK、默认地址唯一索引存在；
7. V3 `result_snapshot_json` 存在；
8. 67 个字典类型和 279 个字典项存在。

该测试是 G1 门禁。2026-09-20 已在 Docker Desktop 29.3.1 上通过完整 `clean verify`：75 张业务表、67 个字典类型、279 个字典项均符合预期。Docker 不可用时 `verify` 必须失败，不能用 `disabledWithoutDocker`、Mock 数据库或跳过集成测试伪装通过。

为兼容 Docker Desktop 29.3.1，Testcontainers BOM 从 1.20.6 升级到 1.21.4。实跑同时发现并修正了集成测试的表名断言：V3 字段位于 `mall_search_log.result_snapshot_json`，与迁移脚本及设计文档一致。

## 4. 尚未关闭

- [x] 在可访问 Docker socket 的本地 Maven 环境中完成 Testcontainers 实跑；
- [ ] 补 DB-08 可重复 dev/test 演示数据，prod 默认禁用；
- [ ] 随认证切片冻结 auth DTO、Cookie、CSRF 和 JWT 契约；
- [ ] 创建外部模型测试 Key，执行 Day 03 真实探针并关闭 OQ-01/OQ-02；
- [ ] 模型维度确认后再创建正式 Elasticsearch 向量 mapping。

## 5. 下一批

Docker 集成测试已经通过。下一批开始认证垂直切片：注册、登录与锁定、RS256 access JWT、refresh family 轮换、退出、RBAC、owner policy、资料和地址。
