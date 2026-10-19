# Flyway 迁移发布台账

> 校验日期：2026-10-19
> 规则：进入共享环境的迁移只允许新增前向版本，不原地改写。

| 迁移 | 当前路径 | SHA-256 | 状态 | 发布边界 |
|---|---|---|---|---|
| V1 baseline schema | `smart-mall-app/src/main/resources/db/migration/V1__baseline_schema.sql` | `6e7c61ab8f0475c15227f0564413dd2f9c957a40f01b36e64de94d0954aff1e8` | VERIFIED_LOCAL | MySQL 8.0.36 空库创建 75 张表 |
| V2 reference seed | `smart-mall-app/src/main/resources/db/migration/V2__reference_seed.sql` | `c482975af47afbb422014d036b21cf0585f7f2d93d760658449b91113cb080a3` | VERIFIED_LOCAL | 67 个字典类型、279 个字典项；不包含真实密钥 |
| V3 search result snapshot | `smart-mall-app/src/main/resources/db/migration/V3__search_result_snapshot.sql` | `965d4b7b5233aae28bc1e42a40d2b1f69f89093f9926e45b1483969451951f04` | VERIFIED_LOCAL | `result_snapshot_json` 已验证存在 |
| V4 login failure window | `smart-mall-app/src/main/resources/db/migration/V4__login_failure_window.sql` | `80e45fc935ca8f5e90b13d033684ebb0589535e5a6a6f12b3ded8bf911b077f4` | VERIFIED_LOCAL | 可空 `DATETIME(3)` 扩展；支持 15 分钟失败窗口，旧代码兼容 |
| V5 auth session family rotation | `smart-mall-app/src/main/resources/db/migration/V5__auth_session_family_rotation.sql` | `d4857dfbac9b85131348961bb51f6b6793dc1491d834cacc9e5f416460a698e5` | VERIFIED_LOCAL | 删除错误的 family 唯一索引，新增 `(token_family_id,status,created_at)` 普通索引，允许保留轮换历史 |
| V6 order outbox contract | `smart-mall-app/src/main/resources/db/migration/V6__order_outbox_contract.sql` | `bd22f867bece85cad151aca130c4cd865505cfd82d2e5452b37a3a653bf4c3f8` | VERIFIED_TESTCONTAINERS | 订单 Outbox 字典约束；与 V1-V5 一起回放验证 |
| V7 order payment permission | `smart-mall-app/src/main/resources/db/migration/V7__order_payment_permission.sql` | `1902569b0fd07e9c305ccc1c5b0b37b572fae3f4608f9333d2d37af7fb0b05ad` | VERIFIED_TESTCONTAINERS | 支付权限与订单状态约束；与 V1-V6 一起回放验证 |
| V8 inventory adjustment replay | `smart-mall-app/src/main/resources/db/migration/V8__inventory_adjustment_replay.sql` | `9e6007a81865038d52b15a45c927050471b82e1d6934cd9c8d6985588338afff` | VERIFIED_TESTCONTAINERS | 盘点幂等 hash/version 字段与约束 |
| V9 knowledge index job lease | `smart-mall-app/src/main/resources/db/migration/V9__knowledge_index_job_lease.sql` | `552493be33c180adacaa1490d9fef6ff85418aadba55c2b0caa70b9d57004e35` | VERIFIED_TESTCONTAINERS | worker 租约、心跳、过期回收和领取索引；不修改 V1-V8 |
| V10 product outbox lease | `smart-mall-app/src/main/resources/db/migration/V10__product_outbox_lease.sql` | `068508a68eb19723be7189a802ec44c820e1c3393bf9ca685afe6ec038e5d495` | VERIFIED_TESTCONTAINERS | 新增可空租约字段/token 和在线领取索引；V9 已有事件升级、V2→V10 与重复运行通过；V1-V9 校验值未变 |
| V11 RAG stream recovery | `smart-mall-app/src/main/resources/db/migration/V11__rag_stream_recovery.sql` | `0ca5f8648b92e52efc1a26576e7eedeebf8faa1d344912fcb29d5fa6a7919050` | VERIFIED_TESTCONTAINERS | 为超时 `PENDING/STREAMING` 助手消息增加有界恢复扫描索引；仅扩展索引，不改写消息事实；V1→V11 空库回放通过 |
| V12 inline knowledge content | `smart-mall-app/src/main/resources/db/migration/V12__inline_knowledge_content.sql` | `39485d7d27e52e12191819e4289b3d7375397dce20fe38807c4ef92c50b2fc6b` | PENDING_TESTCONTAINERS | 分阶段扩展 `ai_knowledge_version`，支持 FAQ 内联正文；保留文件来源，放宽 `file_id` 可空并增加来源互斥 CHECK；待 MySQL 8.0.36 空库回放验证 |
| P1 exchange draft | `smart-mall-app/src/main/resources/db/pending/BLOCKED_P1__allow_after_sale_exchange.sql` | `4e087693ace3b07da7e44a487603764ef2e954a1ece80e9635d647f82ab5c59a` | BLOCKED_P1 | 不在 Flyway 默认扫描路径；P1 获批后以新版本号发布 |

## 环境状态

| 环境 | 状态 | 说明 |
|---|---|---|
| local/dev | 本轮未应用 V12，既有数据库 history 未重新核验 | 共享环境应用新增版本前先备份并核对 Flyway history，不能将隔离测试结果当作本机已升级 |
| test | 待重跑 | Testcontainers 将覆盖 V1→V12 空库回放、V12 内联正文列与来源互斥约束；V11 索引和超时恢复语义继续保留 |
| staging | 未发布 | 必须先备份、预检并使用独立凭据 |
| prod | 未发布 | 毕设本地阶段不执行生产迁移 |

## 回退原则

- DDL/DML 已提交后优先新增前向修复迁移，不依赖破坏性自动回滚。
- 执行共享环境迁移前先备份，并保留 `flyway_schema_history`、`SHOW CREATE TABLE` 和验收 SQL 输出。
- 禁止执行 `clean` 清库；禁止为解决迁移失败删除 Docker 数据卷。
- V10 采用扩展兼容方式：可空字段使用 `ALGORITHM=INSTANT`，索引使用 `ALGORITHM=INPLACE, LOCK=NONE`；仍可能等待 metadata lock，正式大数据发布前需检查长事务、空间与锁等待。本轮仅小规模隔离 MySQL 8.0.36 实测。
- V10 应用后需要回退业务时停用商品 dispatcher 并保留新字段/索引；删除字段必须另加前向迁移，不能覆盖 V10 或丢弃事件。若第二条 DDL 中断，先核对现有字段和索引，完成审核后的修复再恢复 Flyway，不盲目重跑。
- V11 使用 `ALGORITHM=INPLACE, LOCK=NONE` 在线增加索引；正式大数据环境仍需先检查长事务、metadata lock 和磁盘空间。业务回退时停用 RAG recovery scheduler 并保留兼容索引，若确需删除索引则发布新的前向迁移。
- V12 按“增列、放宽来源列、添加约束”分阶段执行；增列使用 `ALGORITHM=INSTANT`，后续 DDL 显式声明 `ALGORITHM=INPLACE, LOCK=NONE`。应用回退时保留新增列和约束，修复通过新增前向迁移完成；正式发布前需验证长事务、metadata lock、CHECK 约束和历史文件行兼容性。
