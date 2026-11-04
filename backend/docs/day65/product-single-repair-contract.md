# B05 单品修复契约（2026-10-27，HTTP、迁移及相关回归已验证）

后续旧代清理预览已验证，见product-index-cleanup-contract.md；本文件893/45为原单品阶段记录，保留其历史证据边界。

单品修复创建完整的新物理代：只为指定商品生成向量，其余当前可索引商品复用来源代向量，非可索引行生成当前版本墓碑。不会修改商品业务版本或用同版本宽松覆盖生产索引；外部版本继续严格 businessVersion+1。READY 后须另行确认 PUBLISH，沿用已验证的发布租约、实际 alias 恢复、分项确认与保留旧索引机制。maxProducts 约束全目录复制扫描，模型调用上限仅约束目标商品；复制仍为 O(N)，不是常数时间操作。

权限沿用当前 DB ACTIVE 平台管理员与 maintenance:manage；本实现不为商品运营角色新增全目录发布权限。GET /api/v1/admin/catalog/index-repairs/preview?productId={规范正ID} 返回目标可索引性、当前代/契约、目录数量和目标最坏模型预留。POST /api/v1/admin/catalog/index-repairs 接受唯一七字段：requestId、productId（字符串）、expectedActiveGeneration、expectedContractFingerprint、maxProducts（1..10000）、maxEmbeddingCalls（1..4）、confirmation=REPAIR；202/no-store。重复/额外字段、类型转换、额外 query 和非规范标识拒绝。同 actor/UUID 与全量任务共用幂等空间，改变目标/范围/额度返回409。任务详情/历史增加 operation=PRODUCT_REPAIR|FULL_REBUILD 与 repairProductId，其余控制继续使用 index-rebuilds 资源。

来源须有同 namespace/当前代、PUBLISHED、相同模型指纹及维度的任务，旧来源无法证明契约时409，须先完成明确全量重建。执行再次复核来源记录及已有 mapping，不会创建丢失的来源索引。复用文档需匹配商品ID/编号/状态/业务版本、ES外部版本，以及标题/副标题/卖点/描述等实际嵌入输入；向量维度正确、有限、float32可表示且非零。价格/SKU/库存/分类等公开元数据从当前一致 SQL 快照重新组装。模型指纹是配置契约，不证明 provider 同名模型权重不变，也不证明来源向量语义质量；不支持旧 writer 或同一代混写不同模型后再恢复旧配置。模型迁移需明确新代全量重建及全部 writer 一致。

来源缺失/不同版本/文本不符/无效向量或依赖故障使用固定 REPAIR_SOURCE_NOT_CURRENT/REPAIR_SOURCE_UNAVAILABLE；来源任务契约不符为 REPAIR_SOURCE_CONTRACT_UNVERIFIED，目标未出现在检查点则 REPAIR_TARGET_DISAPPEARED。不对非目标自动补充付费调用。已发生的目标预留即使随后复制失败/取消也不退还；任务扫描顺序决定此前是否已经调用目标。复制失败不切读 alias，未知发布结果仍按 PUBLISHING 恢复。正常增量调用仍按自身事件和每日预算运行，不归修复任务额度。

V19 纯前向 DDL 增加 repair_product_id / repair_source_job_id、来源任务自引用 FK、成对存在及非自引用 CHECK 和 namespace/id 历史索引。旧行均为 NULL、仍表示全量；保留来源审计/任务，禁止自动删除历史链。两列 INSTANT，索引 INPLACE/LOCK=NONE；FK/CHECK 可能扫描并持有元数据锁，测试不构成共享库零停机承诺。回滚应用保留扩展和已发布代，不能直接回滚旧静态 writer。既有/共享库未迁移。

当前定向39单测通过，其中新增13：控制器3、服务3、执行3、复用读取4。真实HTTP与两迁移IT同命令3/3通过，53应用HTTP（3登录/1OpenAPI）、8本机Embedding、Chat0；4个HTTP创建商品含3在售/1草稿。全量调用3，目标单品修复1，非目标文本损坏失败场景0，取消READY修复1，草稿墓碑修复0，最终代6/业务版本4未改。同版本坏向量注入仅隔离ES夹具，生产仍严格外部版本；当前DB撤权/恢复、OpenAPI闭合schema、幂等scope冲突、V19范围约束均断言。

两次新增单测在Mockito未完成桩设置中构造会读取mock的快照失败，提前正确ID/版本夹具后通过。HTTP首次因新增@Repository final导致CGLIB启动失败，移除final后复验通过，不能归为纯测试错误。新增读取单测首次GetResponse泛型推断编译失败，显式JsonNode后39通过。当前同一命令893应用单测/165类及45IT（12类）全通过，新增13unit/1HTTPIT；定向39单测与此前3IT被覆盖，不重复累加。完整输入1264项在执行前后无漂移，29本轮源、8证据由独立校验器HASHES_MATCH绑定。既有并行模型设置用例包含在总数中，不全归本轮新写。B05/UI/清理/正式provider质量/容量/多实例与系统Gate保持未完成。

证据product-single-repair-*20261027保留完整回归、修复53应用HTTP/8模型HTTP和其他回归的各自范围；原始XML环境、JWT、密码、签名URL或日志正文不归档。声明范围为Java/迁移/build，YAML与seed仅归档时另记hash，不宣称运行前已覆盖。所有Gate继续NOT_EVALUATED。

2026-10-28后续：运营商品范围入口及执行授权见 [product-scoped-repair-contract.md](product-scoped-repair-contract.md)。本文件原管理员阶段计数/授权入口保留，worker当前按实际operation复核独立修复权限；全量/清理维护权限不扩大。
