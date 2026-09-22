# Flyway 迁移发布台账

> 校验日期：2026-09-22
> 规则：进入共享环境的迁移只允许新增前向版本，不原地改写。

| 迁移 | 当前路径 | SHA-256 | 状态 | 发布边界 |
|---|---|---|---|---|
| V1 baseline schema | `smart-mall-app/src/main/resources/db/migration/V1__baseline_schema.sql` | `6e7c61ab8f0475c15227f0564413dd2f9c957a40f01b36e64de94d0954aff1e8` | VERIFIED_LOCAL | MySQL 8.0.36 空库创建 75 张表 |
| V2 reference seed | `smart-mall-app/src/main/resources/db/migration/V2__reference_seed.sql` | `c482975af47afbb422014d036b21cf0585f7f2d93d760658449b91113cb080a3` | VERIFIED_LOCAL | 67 个字典类型、279 个字典项；不包含真实密钥 |
| V3 search result snapshot | `smart-mall-app/src/main/resources/db/migration/V3__search_result_snapshot.sql` | `965d4b7b5233aae28bc1e42a40d2b1f69f89093f9926e45b1483969451951f04` | VERIFIED_LOCAL | `result_snapshot_json` 已验证存在 |
| V4 login failure window | `smart-mall-app/src/main/resources/db/migration/V4__login_failure_window.sql` | `80e45fc935ca8f5e90b13d033684ebb0589535e5a6a6f12b3ded8bf911b077f4` | VERIFIED_LOCAL | 可空 `DATETIME(3)` 扩展；支持 15 分钟失败窗口，旧代码兼容 |
| V5 auth session family rotation | `smart-mall-app/src/main/resources/db/migration/V5__auth_session_family_rotation.sql` | `d4857dfbac9b85131348961bb51f6b6793dc1491d834cacc9e5f416460a698e5` | VERIFIED_LOCAL | 删除错误的 family 唯一索引，新增 `(token_family_id,status,created_at)` 普通索引，允许保留轮换历史 |
| P1 exchange draft | `smart-mall-app/src/main/resources/db/pending/BLOCKED_P1__allow_after_sale_exchange.sql` | `4e087693ace3b07da7e44a487603764ef2e954a1ece80e9635d647f82ab5c59a` | BLOCKED_P1 | 不在 Flyway 默认扫描路径；P1 获批后以新版本号发布 |

## 环境状态

| 环境 | 状态 | 说明 |
|---|---|---|
| local/dev | V1-V5 已验证 | 项目专用 MySQL 8.0.36；V5 前已备份，Flyway history 为 success |
| test | 已自动化 | Testcontainers 覆盖空库、V2→V5 升级、重复运行、列属性和索引断言 |
| staging | 未发布 | 必须先备份、预检并使用独立凭据 |
| prod | 未发布 | 毕设本地阶段不执行生产迁移 |

## 回退原则

- DDL/DML 已提交后优先新增前向修复迁移，不依赖破坏性自动回滚。
- 执行共享环境迁移前先备份，并保留 `flyway_schema_history`、`SHOW CREATE TABLE` 和验收 SQL 输出。
- 禁止执行 `clean` 清库；禁止为解决迁移失败删除 Docker 数据卷。
