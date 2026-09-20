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
| Testcontainers 启动 | ENV_BLOCKED | 测试已进入 failsafe，但当前 Codex 运行沙箱不能访问 Docker socket；不得改为跳过 |

## 3. Testcontainers 验收内容

`FlywayMigrationIT` 必须验证：

1. MySQL 8.0.36 空库执行 V1-V2；
2. 同一数据库从 V2 升级到 V3；
3. 再次执行迁移时 `migrationsExecuted=0`；
4. Flyway validate 通过；
5. 75 张业务表存在；
6. 生成列、CHECK、默认地址唯一索引存在；
7. V3 `result_snapshot_json` 存在；
8. 67 个字典类型和 279 个字典项存在。

该测试是 G1 门禁。Docker 不可用时 `verify` 必须失败，不能用 `disabledWithoutDocker`、Mock 数据库或跳过集成测试伪装通过。

## 4. 尚未关闭

- [ ] 在可访问 Docker socket 的本地 Maven 环境中完成 Testcontainers 实跑；
- [ ] 补 DB-08 可重复 dev/test 演示数据，prod 默认禁用；
- [ ] 随认证切片冻结 auth DTO、Cookie、CSRF 和 JWT 契约；
- [ ] 创建外部模型测试 Key，执行 Day 03 真实探针并关闭 OQ-01/OQ-02；
- [ ] 模型维度确认后再创建正式 Elasticsearch 向量 mapping。

## 5. 下一批

Docker 集成测试通过后，开始认证垂直切片：注册、登录与锁定、RS256 access JWT、refresh family 轮换、退出、RBAC、owner policy、资料和地址。
