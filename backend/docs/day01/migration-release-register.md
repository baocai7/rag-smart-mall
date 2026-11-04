# Flyway 迁移发布台账

> 校验日期：2026-10-29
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
| V17 product index rebuild generations | `smart-mall-app/src/main/resources/db/migration/V17__product_index_rebuild_generations.sql` | `90c1edb2662a86490d1b5452399ddd4ff5f2f20340ca89dbc458ca4628ed8b3e` | VERIFIED_TESTCONTAINERS | 纯DDL新增重建任务/持久代际/分项三表；V15→V17/旧数据/79表/重复运行通过，真实双写及失败回退另有5IT；完整重建受理/执行/发布未完成，本机/共享库未应用 |
| V18 product rebuild execution contract | `smart-mall-app/src/main/resources/db/migration/V18__product_rebuild_execution_contract.sql` | `f8c3ac26be8b659eb4410bd9118f2c142c37d2140422ebf4d11309cf2757d549` | VERIFIED_TESTCONTAINERS | 纯DDL可空契约hash/next_attempt及发布者/时间/计数；V15→V18/79表/重复运行与真实V17 queued任务升级NULL契约固定失败通过，13内部发布/10执行IT另验；本机/共享库未应用 |
| V19 product single repair scope | smart-mall-app/src/main/resources/db/migration/V19__product_single_repair_scope.sql | d96d48a0123872968a942360bf351166ca66701c7b3a362cdc14fee5bcf2f478 | TESTED_PENDING_RELEASE_REVIEW | 可空范围/来源列、自引用FK、成对非自引用CHECK、namespace/id历史索引；V15/V17到V19与重复回放通过，旧行NULL保持全量；FK/CHECK锁扫描需共享库评估，不改V1-V18，不自动删历史/旧代 |
| V20 product index cleanup tasks | smart-mall-app/src/main/resources/db/migration/V20__product_index_cleanup_tasks.sql | 45937eae9e93e908f4ae8509b4c45a3bdb31c9d11b2f7f96d95c49ad2e7b5ada | TESTED_PENDING_RELEASE_REVIEW | 新增单对象删除意图/幂等/UUID唯一键、队列/历史、源任务/授权人FK及状态/结果/时间CHECK；空库及V15/V17升级到20/重复校验通过，80业务表。无数据或索引删除SQL，既有库未迁移；回滚停用worker并保留历史，物理索引删除不可回滚恢复 |
| V21 product repair product history | smart-mall-app/src/main/resources/db/migration/V21__product_repair_product_history.sql | 6d1013ba705f9f6d5fae5bfc3cc0f7af0a6d13892f084ddec3d646b88c2085db | TESTED_PENDING_RELEASE_REVIEW | 仅新增(namespace,repair_product_id,id)非唯一索引，INPLACE/LOCK=NONE；V20→21保留4历史及80表、EXPLAIN/重复0与V15/V17升级通过。无DML/授权/删除，既有库未迁移；保留索引/历史回退，先迁移并升级全部worker，metadata锁/容量仍需正式评审 |
| V22 owned knowledge upload cleanup | smart-mall-app/src/main/resources/db/migration/V22__knowledge_upload_cleanup_intents.sql | a805a571889b9934e8bee51fa110e94ae71fa40b3f9915a11de19a79276e8b4c | TESTED_PENDING_RELEASE_REVIEW | 纯DDL新增本人知识上传清理意图/文件唯一键/owner-file FK/状态租约结果与最多3次CHECK，在线文件owner状态索引；真实V21升级保留3文件/1引用、重复0、81业务表及约束通过。无数据/对象删除SQL，V1–V21不变，既有库未迁移；生产DDL元数据锁/容量待评估，回退关闭入口并保留历史，物理删除不可恢复 |
| P1 exchange draft | `smart-mall-app/src/main/resources/db/pending/BLOCKED_P1__allow_after_sale_exchange.sql` | `4e087693ace3b07da7e44a487603764ef2e954a1ece80e9635d647f82ab5c59a` | BLOCKED_P1 | 不在 Flyway 默认扫描路径；P1 获批后以新版本号发布 |

## 环境状态

| 环境 | 状态 | 说明 |
|---|---|---|
| local/dev | 既有数据库 history 本轮未重新核验或应用新增版本 | 共享环境应用新增版本前先备份并核对 Flyway history，不能将隔离测试结果当作本机已升级 |
| test | V2→V14→V15→V18升级、重复运行与旧数据保留通过 | 2026-10-27 MySQL8.0.36隔离回放核对79业务表、旧媒体/消息、既有索引与V16唯一键；V17三表、V18增列/外键。当前880应用单测/44IT同命令另有证据，不等于全系统验收 |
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

- V17为增量新表，无旧表改写/数据回填；正式发布前检查metadata lock、外键、磁盘和体量。回滚保留三表/任务历史，无自动DROP方案，后续更正用新迁移。重建功能尚未启用/实现完整链；未来新代alias发布后只能退回仍识别持久路由的版本，不支持直接回退旧静态代writer。见Day65 product-rebuild-routing契约及执行计划。

- V18增列用ALGORITHM=INSTANT、发布者外键另条DDL（可能等待metadata lock/约束检查），仅小规模隔离MySQL8.0.36实测；正式大表需评估长事务/锁/空间。旧NULL contract_hash任务失败而非套用当前模型，回退停用重建并保留列/历史，不自动DROP；部分DDL失败先核对schema再以前向迁移处理。发布字段已用于本机合成内部发布/alias恢复（13发布IT），不代表共享库已应用、管理员HTTP或部署验收。

- 2026-10-27 HTTP闭环复核仍为V18/79业务表，无新迁移或旧checksum改写；新API与NULL品牌映射/上架编辑原子Outbox为代码变更。真实V17旧任务升级及V18重复回放在当前44IT通过，既有数据库未升级。见Day65 product-rebuild-http证据及当日报告。

V19（2026-10-27）：实际MySQL8.0.36两迁移IT通过；既有业务库未迁移。列INSTANT，历史索引INPLACE/LOCK=NONE；FK/CHECK默认DDL仍可能持有元数据锁/扫描。回滚应用保留扩展/来源历史与当前代，不直接回滚旧静态writer。单品HTTP已断言NULL配对和自引用拒绝，无删除或数据迁移SQL。

2026-10-28 B05原UUID人工核对：无新DDL/DML迁移，V1–V20全部保持原hash，当前80业务表；证明存于既有审计after_json，无业务库迁移。943unit/67IT同命令包含Flyway空库、V15/V17升级及重复验证。参见product-index-reconciliation契约/证据；不宣称生产DDL/保留策略验收。

2026-10-28 B05实时商品版本对账：无新迁移，V1–V20不变，使用既有产品/任务历史索引；979unit/14相关IT包含Flyway与商品写入兼容验证，未迁移既有业务库。非全67IT重跑或生产容量/DDL验收。

2026-10-28 V21复验：最终同一命令1006应用单测/179类及69IT/16类全部通过；新增27unit（service9/预留2/切换1/闭合controller15）、1个V20升级IT，扩展既有HTTP38请求。74定向及4专项IT不累加。1321声明Java/SQL/build输入执行前后无漂移，20本轮源码与16份证据经独立校验器HASHES_MATCH绑定；V1–V20不变，仅追加V21。YAML/seed仅归档时hash。

2026-10-28 B05旧任务授权/重试审计：无新迁移，V1–V21及80业务表保持；1012unit/18相关IT含Flyway当前21兼容验证。仅当前权限/审计与测试生命周期补齐，既有库未迁移，见product-index-job-retry证据。

### 2026-10-28 BE-B07 知识任务当前授权、生命周期重试与审计

- 知识任务列表/详情/retry保留knowledge:manage入口，服务逐次查询当前DB ACTIVE用户、ACTIVE客服/运营/管理员角色及活动角色授予的knowledge:manage。默认FAQ客服不自动增权；单独获知识权限的客服无需商品双权限，错误角色带grant仍403。暖JWT撤权、停用用户/角色均拒绝。
- retry使用5s READ_COMMITTED事务：授权→原失败状态/剩余预算→joined CAS校验启用未删除来源、UPLOADED/PARSING/INDEXING/FAILED版本、非DONE任务及当前次数→排队/清旧故障租约→再授权→KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED审计同提交。真实拒写503及入队后另一连接已提交撤权403均完全回滚；并发202+409/一次审计。
- 不重置原累计预算或30/60/120秒退避，不改变来源/版本状态、不自动发布；排队后重复409。缺失/非知识/删除来源404；停用来源、ACTIVE版本、DONE及耗尽409。0/负数/unsigned溢出在version筛选/详情/retry均400，Long.MAX_VALUE仍可用。成功no-store，错误摘要仅返回固定允许清单文案，未知码转通用失败且不暴露存储原文。
- 新50实际HTTP含5登录、2审计查询，最终5排队/5审计、实际角色与trace/UTC毫秒nextAt一致，客服不增加audit:read。已耗尽仍3，版本9 FAILED/1 ACTIVE保持；新夹具关闭调度、领取端口0，模型预算/分块/Outbox/重建/清理新增0，仅证明受理排队。
- 最终同一命令1026应用单测/180类及37相关IT/9类全部通过；新增14unit/1类及3IT用例（新HTTP1、既有repository新增2）。20定向与两轮12专项不累加；真实发布27、调度34、耗尽33、商品重试30为当前独立回归，不宣称旧18/69IT全数重跑。
- 首轮12专项11过/1测试末尾误判常驻WorkerService应不存在；改为调度器不存在且claimBatch从未调用后12全过，再完成37全回归。声明1324 Java/SQL/build输入执行前后无漂移，9本轮源码、6份证据由独立校验器HASHES_MATCH绑定；V1–V21不变，配置/seed仅归档时hash。
- B07改为部分满足：任务授权/重试后端已验，上传/来源/版本其他入口当前授权仍待，UI/真实资料/provider/独立质量容量与G3/G4/P0未关闭。已确认下一项版本发布/回滚/停用沿用缓存身份且最终事务无当前权限复核，继续补齐。无既有业务库迁移、真实凭证/provider、外部提交或部署。

本切片无新迁移，V1–V21校验值不变，隔离空库升级/重复回放通过；未执行既有业务库迁移。

### 2026-10-28 BE-B08 知识发布当前权限与事务审计角色

- 依据功能分配B08 R4/R6，publish/rollback/disable现在要求当前DB ACTIVE未删除用户、ACTIVE商品运营/管理员角色及活动角色授予的knowledge:manage。FAQ-only、明确获knowledge权限的客服、错误角色带grant均403；B07客服任务权限不扩成B08发布权限，默认授权不改。
- 服务在真实ES验证前检查当前权限；验证仍在SQL事务外。最终activate/disable短READ_COMMITTED/5s事务在来源加锁前及版本/来源写入后、审计前再次检查；保留完整已验证快照比对、每来源单ACTIVE、旧版停用和来源版本CAS。
- 仓储接口移除调用方actorRole参数，审计使用当前SQL实际角色（管理员优先于运营），不再按缓存角色排序。真实审计拒写503回滚状态/时间/来源版本；真实ES验证后撤权403阻止提交，写入后另一线程已提交撤权403回滚整个事务。成功no-store，SQL依赖固定503，sourceVersion最大可更新值2147483646。
- 扩展真实FAQ发布IT新增31HTTP（3登录/2审计查询），并发停用200+409/一次审计；管理员兼有CUSTOMER角色仍记PLATFORM_ADMIN。新增4成功动作/4审计、4真实ES验证读取，Embedding/Chat新增0。先前27HTTP源版本3/审计3是前阶段快照，新阶段最终源版本7/审计7、ACTIVE/1物理文档/1分块/2历史引用。
- 最终同一命令1034应用单测/180类及26相关IT/6类全部通过，01:50、19:48结束；新增8unit、2直接仓储IT，既有真实HTTP扩展31观察。15定向/16专项不累加，之前37/69IT未全数重跑。1325 Java/SQL/build输入执行前后无漂移，8本轮源码/5份证据由独立校验器HASHES_MATCH绑定；配置/seed仅归档时hash。
- 无新迁移，V1–V21不变，隔离空库回放/重复迁移仍通过；既有业务库未迁移。当前权限是受理点复核，不保证撤权与提交永久原子，也不把ES验证和SQL提交变成分布式事务。
- B08改为部分满足：当前授权/审计/已有发布链已验，明确确认/原因与UI、正式资料/provider/独立质量容量/多实例/G3/G4/P0仍待。下一项B06来源CRUD/版本查询仍仅依赖缓存权限且写入缺少当前actor和同事务审计，继续补齐；上传的网络存储/补偿边界单独处理。本轮无真实秘密/provider、外部提交或部署。

### 2026-10-28 BE-B06 来源管理当前授权、事务审计与私有预览

- B06/B07来源CRUD/列表/详情、版本列表和分块预览新增当前DB授权：ACTIVE未删除用户、ACTIVE客服/运营/管理员角色及活动角色授予的knowledge:manage。默认FAQ-only和错误工作角色带grant403，额外获权客服无需商品双权限；B08发布范围不扩大。
- 来源写入短READ_COMMITTED/5s事务先授权，保留规范化/乐观版本/接收版本后禁止改资料或商品归属，实际写入后再次复核同actor，再同提交KNOWLEDGE_SOURCE_*审计。create移除调用方actor形参，实际角色取当前SQL；审计保留身份/类型/商品/状态/版本及标题/描述SHA-256，不写原文，中文UTF-8摘要实际核验。
- 真实触发器拒写使创建/元数据/商品归属/停用四类503全回滚；停用失败连同任务/版本/错误/租约一起回滚。来源写后另一线程已提交撤权403回滚；并发停用200+409/一次审计。最终8来源审计、正常来源版本5/夹具来源2，管理员兼CUSTOMER仍记PLATFORM_ADMIN。
- 停用沿用同事务终止未完成任务/版本，并补清heartbeat_at；启用来源不会恢复预算或自动重启，明确旧任务retry才排队，次数1→2、版本仍FAILED。新夹具最终2来源/8来源审计/1重试审计，Embedding/Chat预算0、分块/Outbox/重建/清理新增0，worker关闭仅证明受理与状态事务。
- 私有预览Propagation.NEVER，解析前及返回前当前授权；实际内联解析委托器断言无SQL事务，读后已提交撤权403且无预览内容。来源/版本筛选与预览ID为1..Long.MAX_VALUE，非法0/负数/unsigned溢出400，写版本必须0..2147483646；成功no-store，SQL故障固定503。
- 首轮18专项中旧17通过/新HTTP1因实际安全白名单漏PATCH /knowledge/sources/*/status而失败403；仅补这一精确authenticated路由，新增匿名401/错误角色403后18专项全过。旧MockMvc补持久运营身份/明确关闭worker及provider/AFTER_CLASS清理，未引入生产审计删除接口。
- 最终同一命令1070应用单测/182类、47相关IT/10类全部通过，02:31、20:34结束；新增36unit/2类及1HTTP IT/69观察（5登录/2审计查询）。44定向与两轮18专项不累加，旧26/37/69IT并非本轮全量复跑。1331 Java/SQL/build输入前后无漂移，19本轮源码/6份证据一次HASHES_MATCH；配置/seed仅归档时hash，V1–V21不变，无既有库迁移。
- B06/B07保持部分完成：上传仍缺当前权限/审计且SQL事务包住对象存储，提交失败补偿边界需继续实现；版本其他错误DTO脱敏、B08确认/原因、UI/正式资料/provider/独立质量容量/多实例/G3/G4/P0仍待。下一项复核上传staging/最终登记/提交未知与补偿，沿用文件模块已有模式；无真实秘密/provider、外部提交或部署。

### 2026-10-29 BE-B07 知识上传暂存、原子登记与提交结果核实

- 上传继续原multipart路由/响应字段，移除调用方actor参数，当前DB R3/R4/R6+knowledge:manage贯穿预检/暂存/存储前/最终登记前后；FAQ-only和错误角色拒绝，额外获权客服可上传。成功no-store，路径ID正Long；实际空流和控制字符文件名拒绝，原10MiB/MIME/签名/内容hash规则保留。
- 修复旧FileObjectLifecycle.activate独立REQUIRES_NEW提前提交的问题：先短事务锁启用来源/查重/持久UPLOADING，存储put在实际SQL事务外，最终短READ_COMMITTED事务复核来源版本/权限，文件模块MANDATORY激活与版本、PENDING任务、KNOWLEDGE_VERSION_RECEIVED审计同提交。来源锁串行分配versionNo，不自动发布/不改来源版本。
- 失败先核实登记结果；只能锁定完全匹配的自有UPLOADING/FAILED元数据、排除所有已知引用并提交FAILED后，才在事务外删除自有对象。真实审计拒写、put后及文件/版本/job写后撤权、put期间来源状态/元数据变化均回滚/拒绝并补偿；不会删除ACTIVE或有引用的登记文件。
- 真实数据库完成commit后注入两次确认丢失：完整回执可查则恢复原202和已分配版本号；检查不可用则503但保留ACTIVE文件/版本/任务/审计/对象，随后同内容409不重复建任务。并发相同内容两次已暂存/put，202+409只登记一份，失败方仅清自身随机key；已登记原字节持续核验保留。
- 新40应用HTTP含5登录/2来源创建/实际私有MinIO预览；存储端口put12、delete尝试8/委托完成7，不等于SDK底层HTTP次数。最终12文件元数据=4ACTIVE+8FAILED，4版本/4任务/4上传审计、版本号1..4，5物理对象=4登记+1失败清理保留；模型预算/分块0、worker关闭仅证明受理，失败对象明确恢复继续待办。
- 最终不可变快照1134应用单测/188类及48相关IT/11类通过，02:46、2026-10-29 12:51结束；上传自身新增20unit/2类、1HTTP IT，其他库存/告警共享改动不归本轮。25定向、两次失败2IT、专项2通过和共享目录1134/48均不累加：两次失败为事务代理设桩和未先预热运营JWT缓存的夹具问题。
- 共享目录首轮虽全过，但期间其他模块测试输入变化，改在独立target不可变复制复验。1360复制输入前后无漂移；独立校验器覆盖快照1348 Java/SQL/build及当前工作区36声明输入（12自有Java+21迁移+3POM），其余12配置/测试资源/seed另作复制前后hash。两边HASHES_MATCH、8份证据，当前自有12与快照一致；不声称整个共享工作区停止变化。V1–V21不变，无新迁移/既有库迁移。
- B07继续部分完成：暂存/原子受理与谨慎补偿已验，下一项明确失败/中断知识上传的当前授权查看和恢复，保留静默期、引用/归属/审计及未知删除结果边界。其他版本DTO脱敏、B08确认/原因、UI/正式资料/provider/质量容量/多实例/G3/G4/P0仍待；无真实秘密/provider、外部提交或部署。
