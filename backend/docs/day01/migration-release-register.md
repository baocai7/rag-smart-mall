# Flyway 迁移发布台账

> 校验日期：2026-10-24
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
| V12 inline knowledge content | `smart-mall-app/src/main/resources/db/migration/V12__inline_knowledge_content.sql` | `0e72c93b0a0fcf45ff74c6605cf9d3e38cf6352b67c7c8213e9105b024692cfa` | TESTED_PENDING_RELEASE_REVIEW | 分阶段扩展 `ai_knowledge_version`，支持 FAQ 内联正文；保留文件来源，放宽 `file_id` 可空并增加来源互斥 CHECK；MySQL 8.0.36 空库回放已通过，正式发布前评估默认 DDL 算法的锁表影响 |
| V13 audit export job type | `smart-mall-app/src/main/resources/db/migration/V13__audit_export_job_type.sql` | `2f55117820b22a6be33dbb66621d9931ea13f8d87ff3426e60494d3d9918a3a5` | VERIFIED_TESTCONTAINERS | 扩展 `ops_maintenance_job` 类型约束，允许审计导出申请进入持久化任务队列；V2→V15 回放验证约束包含 AUDIT_EXPORT |
| V14 audit export approval lifecycle | `smart-mall-app/src/main/resources/db/migration/V14__audit_export_approval_lifecycle.sql` | `4cc9d9c14b628db4907c8bf8b762f43249c63163d03d1939950489d1ae59f562` | VERIFIED_TESTCONTAINERS | 增加审批人、过期、一次性下载和 worker token 字段，扩展状态约束并授予 `audit:export`；V2→V15 回放核验六个扩展字段和导出权限 |
| V15 file object snapshot lookup | `smart-mall-app/src/main/resources/db/migration/V15__file_object_snapshot_lookup.sql` | `ec52f29e60384d4f87dc8a81f231fcb5fdc1d6f4b4f37227387e4c0ae5a391e3` | VERIFIED_TESTCONTAINERS | 新增非唯一 `(object_key,deleted_at,id)` 索引，消除订单图片快照逐行扫描文件主键；V14 旧文件升级、重复运行和跨 bucket 最小可用 ID 选择均通过 |
| V16 guide turn commit | `smart-mall-app/src/main/resources/db/migration/V16__guide_turn_commit.sql` | `b4ac442ba318310422156bc90599b37db3d1d888b9213c9516cf3461eab5f170` | VERIFIED_TESTCONTAINERS | 新建导购轮次提交表/owner域请求唯一键/待投影索引/消息外键；V15旧会话消息升级及重复运行通过，不回填旧消息，回退保留表和历史 |
| P1 exchange draft | `smart-mall-app/src/main/resources/db/pending/BLOCKED_P1__allow_after_sale_exchange.sql` | `4e087693ace3b07da7e44a487603764ef2e954a1ece80e9635d647f82ab5c59a` | BLOCKED_P1 | 不在 Flyway 默认扫描路径；P1 获批后以新版本号发布 |

## 环境状态

| 环境 | 状态 | 说明 |
|---|---|---|
| local/dev | 既有数据库 history 本轮未重新核验或应用新增版本 | 共享环境应用新增版本前先备份并核对 Flyway history，不能将隔离测试结果当作本机已升级 |
| test | V2→V14→V15→V16升级、重复运行与旧数据保留通过 | 最新MySQL 8.0.36隔离回放保留旧文件及旧聊天消息，验证76张业务表、V16请求唯一键；V15索引及既有约束检查仍通过。导购提交6项与受影响14项集成另有本轮证据，不等于全系统集成回归 |
| staging | 未发布 | 必须先备份、预检并使用独立凭据 |
| prod | 未发布 | 毕设本地阶段不执行生产迁移 |

## 回退原则

- DDL/DML 已提交后优先新增前向修复迁移，不依赖破坏性自动回滚。
- 执行共享环境迁移前先备份，并保留 `flyway_schema_history`、`SHOW CREATE TABLE` 和验收 SQL 输出。
- 禁止执行 `clean` 清库；禁止为解决迁移失败删除 Docker 数据卷。
- V10 采用扩展兼容方式：可空字段使用 `ALGORITHM=INSTANT`，索引使用 `ALGORITHM=INPLACE, LOCK=NONE`；仍可能等待 metadata lock，正式大数据发布前需检查长事务、空间与锁等待。本轮仅小规模隔离 MySQL 8.0.36 实测。
- V10 应用后需要回退业务时停用商品 dispatcher 并保留新字段/索引；删除字段必须另加前向迁移，不能覆盖 V10 或丢弃事件。若第二条 DDL 中断，先核对现有字段和索引，完成审核后的修复再恢复 Flyway，不盲目重跑。
- V11 使用 `ALGORITHM=INPLACE, LOCK=NONE` 在线增加索引；正式大数据环境仍需先检查长事务、metadata lock 和磁盘空间。业务回退时停用 RAG recovery scheduler 并保留兼容索引，若确需删除索引则发布新的前向迁移。
- V12 按“增列、放宽来源列、添加约束”分阶段执行；增列使用 `ALGORITHM=INSTANT`，MySQL 8.0.36 实测放宽 `file_id` 可空性不支持 `ALGORITHM=INPLACE`，现改为数据库默认算法（可能重建/锁表），需在正式发布前评估表规模、维护窗口和 metadata lock；应用回退时保留新增列和约束，修复通过新增前向迁移完成。该版本尚未发布，允许在测试前修正迁移文件。
- V13 只替换 `ops_maintenance_job` 的 CHECK 列表，保留既有列、数据及任务状态；任何应用回退都应保留已排队的导出任务，并通过新的前向迁移修正约束，不覆盖 V13。
- V14 仅新增可空审批、过期、下载和 worker token 字段，扩展任务状态 CHECK 并新增权限；应用回退时停用审批/worker，不删除已生成对象或字段，修复通过新的前向迁移完成。
- V15 使用 `ALGORITHM=INPLACE, LOCK=NONE` 添加普通二级索引，不更改文件行、唯一性或状态语义；仍可能等待 metadata lock，正式发布前检查长事务和磁盘空间。应用回退可保留兼容索引；确需移除时另加前向迁移，不覆盖 V15。
- V16为增量建表，不回填或重建旧消息；只在本轮隔离MySQL执行，local/dev和共享环境未应用。正式发布前检查DDL metadata lock及外键依赖，先迁移后部署；回退时停用/排空新导购工作并保留ledger和消息。外键限制先单独物理删除被引用消息，未来保留期任务需另行设计删除顺序，不执行drop表回滚。升级/重复运行及旧消息保留见Day65 `guide-turn-commit-summary-20261024.json`。
