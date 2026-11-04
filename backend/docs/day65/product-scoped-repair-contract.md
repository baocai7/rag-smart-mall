# B05 运营单商品修复与明确发布（2026-10-28）

基础路径/api/v1/admin/catalog/products/{productId}/index-repairs。当前DB ACTIVE用户、ACTIVE PRODUCT_OPERATOR或PLATFORM_ADMIN，来自ACTIVE角色的catalog:manage/index-job:manage双权限；当前角色/权限不能用JWT缓存替代。JSON/no-store。商品、jobId/cursor为规范正signed-long十进制字符串；不允许客户端namespace、actor、租约/模型或目标索引。

| 方法/相对路径 | 结果 | 内容 |
|---|---:|---|
| GET /preview | 200 | 无query；同契约已发布来源、当前活动代/指纹、目录复制行数、目标可索引资格及最坏模型预留 |
| POST 基础路径 | 202 | 唯一六字段requestId、expectedActiveGeneration、expectedContractFingerprint、maxProducts、maxEmbeddingCalls、confirmation=REPAIR；目标仅路径 |
| GET 基础路径 | 200 | cursor/limit唯一各一次，默认10/上限20；商品范围keyset，不跨商品/不列全量任务 |
| GET /{jobId} | 200 | 无query，RebuildView，必须是此商品的PRODUCT_REPAIR |
| POST /{jobId}/cancel | 200 | 唯一confirmed=true，PENDING/BUILDING/READY可取消，已取消自然重放；PUBLISHING不可撤销 |
| POST /{jobId}/publish | 202 | sourceGeneration、targetGeneration、contractFingerprint、confirmation=PUBLISH_REPAIR四字段；明确发布此修复 |

UUID规范小写带横线，指纹64位小写hex，maxProducts1..10000、maxEmbeddingCalls1..4；数字不接受字符串/小数。maxProducts仍限制整代扫描复制，付费预算只覆盖目标。重复/尾随/未知/缺失/错误类型、额外query与body里的productId均400。独立闭合OpenAPI模型不覆盖旧接口。返回operation=PRODUCT_REPAIR、repairProductId及代际、状态、计数、固定错误码/时间，不泄漏namespace/requestHash/owner/token。

同actor/UUID仍与全量/管理员单品共用幂等空间；同内容返回原任务，改变路径目标/额度/操作409，不新增调用/审计。执行开关默认关闭；原受理终态重放、详情/历史/取消可在关闭时使用，读取/操作仍复核当前权限。新预览/新受理/新发布需开启及当前provider契约；已发布自然重放不依赖provider。

SQL先按服务器namespace和路径商品核对持久repairProductId，完整全量或其他路径商品任务404，取消/发布还在namespace/任务锁后重新核对范围。V21复合索引(namespace,repair_product_id,id)支撑带上限的游标页；必须先迁移再使用该FORCE INDEX查询。相同商品的其他合法修复历史也属于商品运营目录权限，不引入创建人私有范围。

worker按实际持久operation复核权限：FULL只接受当前maintenance管理员；REPAIR可接受maintenance管理员或当前角色双权限。领取、模型预留、READY及新alias切换均检查；不把mayManage泛化为运营权限，也不给cleanup运营权限。原管理员API仍维护权限门禁。修复是独立能力，单撤maintenance但保留有效双权限时仍可修复；撤回对应角色或catalog/index权限才能阻止新的修复许可。

审计按当前实际活动管理员/运营角色写actor_role_code，优先管理员；历史动作完成时若无活动匹配角色可以为空，actor_user_id仍保持。新入口取消审计PRODUCT_REPAIR_CANCELLED/固定CANCELLED_BY_OPERATOR，发布受理/重新授权为PRODUCT_REPAIR_PUBLISH_REQUESTED/PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED；受理仍PRODUCT_REPAIR_REQUESTED，worker完成沿用PRODUCT_REBUILD_PUBLISHED。审计和意图/状态同事务。

修复仍需同契约PUBLISHED来源，目标唯一生成向量、其他商品校验当前业务/外部版本及嵌入文本后复用向量，元数据从新SQL重组；非目标无效则失败，不自动付费补齐，已花费/预留目标额度不退。通过完整新代O(N)复制/发布覆盖检查实现，不直接同版本覆盖当前索引，不改商品业务版本。READY尚未切换，必须明确PUBLISH_REPAIR；范围受限的修复仍会物理切换整代读alias，不能拿它修改任意客户端内容/全量付费重建。

切换前撤权不发新切换，保持PUBLISHING/固定错误/源alias。另一当前运营或管理员可对相同商品/代/契约明确重新授权，授权人栅栏与审计更新。actual alias已TARGET时仍按原安全收尾规则完成历史确认，旧授权撤销不阻塞该对账；不因此给予新动作权限。预检与ES调用非跨系统原子，已许可的在途请求不能被原子撤回，任意手工alias/同名ABA及无限迟到旧调用不支持。

V21纯DDL新增非唯一索引，V1–V20不变、无数据/授权迁移。MySQL INPLACE/LOCK=NONE仍有metadata锁和资源开销；先迁移、升级全部worker，再启用运营任务。旧worker按旧管理员规则终止运营任务，不支持混合旧二进制。应用回退停用执行并保留附加索引/所有代与任务，不以drop或删历史回滚。既有业务库未迁移，不宣称生产容量零影响。

最终同一命令1006应用单测/179类及69IT/16类全部通过；新增27unit（service9/预留2/切换1/闭合controller15）、1个V20升级IT，扩展既有HTTP38请求。74定向及4专项IT不累加。1321声明Java/SQL/build输入执行前后无漂移，20本轮源码与16份证据经独立校验器HASHES_MATCH绑定；V1–V20不变，仅追加V21。YAML/seed仅归档时hash。

实际新增38HTTP无新登录（沿用前阶段真实JWT，1次OpenAPI）；4任务2成功发布/1取消/1预留前撤权，新增本机Embedding2/删除端口0/手工worker0。目标原同版本损坏修复后业务/外部版本不变，非目标原来源内容保留；第二次墓碑发布0模型。角色撤销屏障与审计拒写触发器为明确夹具，非OS崩溃；最终active12。旧管理员53HTTP/8Embedding、预览19、删除32、核对20先后分列，旧active6/保留事实按阶段解释。

实际V20升级IT保留4历史行范围/状态/来源/请求人/预算、80业务表，EXPLAIN使用新索引，重复迁移0；V15/V17升级当前21也通过。首轮Mockito夹具错误73/74和新IT编译0执行均保留日志hash，最终成功不覆盖失败史。证据product-scoped-repair-*20261028包含16份脱敏JSON和源码清单；不归档XML环境、原始日志正文、凭证/JWT/密码/签名URL。

UI、旧失败重试当前授权/审计核对、正式保留/资料/provider质量/容量/多实例及B05/G3/G4/P0仍待。
