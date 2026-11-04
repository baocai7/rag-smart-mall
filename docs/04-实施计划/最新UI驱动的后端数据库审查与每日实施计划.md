# 智能购物商城最新 UI 驱动的后端、数据库与每日实施计划

### 2026-11-04 BE 知识管理大用例 actor 角色撤销

- 知识管理大用例 HTTP IT 转为删除 PRODUCT_OPERATOR 测试操作员自己的 sys_user_role；连接池调至 4，sql-unavailable 占满 4 连接；重试写后撤权改为 scheduleRetry 后 DriverManager revokeDirect（与 KnowledgeIndexJobRetryFinalAuthority 同窗）。原 IT 保留全局 sys_role_permission 剥离（pool=2 下 RR 探针仍失败）。
- 1 个 HTTP IT 首轮全过（97 次请求，11:57:00）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:28/11:58:36。26 输入/2 证据 HASHES_MATCH，manifest `f11e65d228c5b6a97a3e0c2a051d1d1bc4684828362ff97baaf01f4276652ec3`。
- 下一项：核对其它已放行独立窗口或模型聊天生成；P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 知识上传登记 actor 角色撤销

- 知识上传登记 HTTP IT 抽 KnowledgeUploadRegistrationHost 后转为删除 PRODUCT_OPERATOR 测试操作员自己的 sys_user_role；清理场景共用 host。原 IT 保留全局 sys_role_permission 剥离。连接池调至 4。知识管理大用例仍跳过。
- 1 个 HTTP IT 首轮全过（登记闸 41 次+清理伴生 76，23:21:16）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:52/23:38:23。30 输入/3 证据 HASHES_MATCH，manifest `002e7e8155118bafe36a555780dfe633e6eea1d855f441a12c5e90ac91804242`。
- 下一项：评估知识管理大用例（原 IT 在 pool=2 下并发/RR 已失败）或其它已放行独立窗口；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 修复 workflow actor 角色撤销

- 修复 workflow HTTP IT 抽 ProductRepairWorkflowHost 后转为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role；清理/删除/对账/作用域场景共用 host。原 workflow IT 保留全局 sys_role_permission 剥离。连接池调至 4 且 cleanup unavailable 占满 4 连接。知识管理大用例 / 上传登记仍跳过。
- 1 个 HTTP IT 首轮全过（主闸 53 次请求+伴生 109，22:46:18）；撤权用例均 403、恢复后成功。全量单测 2930/295 类 00:33/22:47:45。31 输入/6 证据 HASHES_MATCH，manifest `465f62620d23f9b38e87f0a5177c4c597a81b23d5a8db607516500ed90808005`。
- 下一项：评估知识上传登记接口抽取，或其它已放行独立窗口；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 全量重建 workflow actor 角色撤销

- 全量重建 workflow HTTP IT 的当前 maintenance:manage 撤权改为删除 PLATFORM_ADMIN 测试管理员自己的 sys_user_role，恢复时补回角色；保留给 PRODUCT_OPERATOR 临时授予 maintenance:manage 的夹具。原 workflow IT 保留。修复 workflow / 知识管理大用例 / 上传登记因场景类硬耦合或原 IT 已失败而跳过。
- 1 个 HTTP IT 首轮全过（81 次请求，22:26:04）；撤权用例 403、恢复后成功。全量单测 2930/295 类 00:28/22:26:52。26 输入/2 证据 HASHES_MATCH，manifest `1bde04bc4b1d0e76e711fd0067a0eed5bb1e1b30bf18fb4cc7a977fce4485199`。
- 下一项：抽取修复 workflow 场景接口后转换；或评估知识上传登记接口抽取；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 非标后台窗口 actor 角色撤销

- 把清理 worker 目标缺失、平台设置、看板快捷入口、知识失败脱敏四个非标 HTTP IT 转为删除测试管理员自己的 sys_user_role；看板快捷入口的部分权限撤与全撤均改为删角色。原 IT 保留。跳过知识管理大用例（原 IT 在 pool=2 下并发/进程内 RR 探针已失败）、上传登记（清理场景硬耦合原类）、重建/修复 workflow。
- 4 个 HTTP IT 首轮全过；全量单测 2930/295 类 00:28/21:51:29。29 输入/5 证据 HASHES_MATCH，manifest `6714d902b808877eb548c582190c3a6f2df61ac52a7db4b8b99f0a66f0c6e622`。
- 下一项：评估知识管理大用例与上传登记是否值得单独改造；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 共享角色后台窗口 actor 角色撤销

- 审计日志、FAQ 列表、提示词模型三个 HTTP IT 各有主管理员与复核人两名同角色合成用户；转换为删除这两名用户自己的 sys_user_role（恢复时补回原角色），不再全局剥离角色权限。审计导出的单权限撤销（只拿掉 audit:export）保持原角色权限粒度。原 IT 保留，生产无改动。
- 3 个 HTTP IT 首轮全过（21:11:35 结束），撤权用例均 403、恢复后成功；全量单测 2930/295 类 00:31/21:12:32。28 输入/4 证据 HASHES_MATCH，manifest `81f796f759a728aec02d004aa96493e21c6dedd9516452832611e617530a66ba`。
- 下一项：剩余非标用例（知识管理大用例、上传注册、失败脱敏、平台设置）逐个评估；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 后台 actor 角色撤销批量围栏

- 把后台 37 个仍以全局剥离角色权限（DELETE sys_role_permission）撤权的 HTTP IT，转换为后期风格的 actor 角色撤销（只删该测试管理员自己的 sys_user_role、恢复时按原种子角色补回）。涉及：AdminHealth、AlertListFilter、AttributeCreate、AttributeList、DashboardCounts、DashboardHealth、DashboardTasks、FulfillmentClaimMissing、FulfillmentShipmentMissing、InventoryAdjustmentMissing、InventoryLedgerMissing、KnowledgeActionReceiptMissing、KnowledgeActivateInnerFind、KnowledgeChunkPreviewFilter、KnowledgeDisableInnerFind、KnowledgeIndexJobListFilter、KnowledgeLockSourceMissing、KnowledgePublicationDisableMissing、KnowledgePublicationMissing、KnowledgeSourceCreate、KnowledgeSourceListFilter、KnowledgeSourceMetadata、KnowledgeSourceProduct、KnowledgeSourceStatus、KnowledgeUploadMissingSource、KnowledgeUploadParse、KnowledgeVersionListFilter、McpTools、MockShipmentEventMissing、ModelBudgetSnapshot、OwnedFailedMediaRecoveryMissing、ProductCreateDuplicate、ProductIndexJobListFilter、ProductListFilter、ProductWriteMissingDetail、SearchAnalytics、ShipmentEventMissing。原 IT 全部保留；跳过审计日志/FAQ 列表/提示词模型（两名用户共享被撤角色）、清理 worker、知识管理大用例、上传注册、失败脱敏、平台设置、看板快捷入口与两条重建/修复 workflow。
- 37 个 HTTP IT 同批首轮全过（18:50:56 结束），每个 11 次左右=2 登录+应用请求；撤权用例均 403，恢复后成功。全量单测 2930/295 类 00:28/18:51:57，生产无改动，新增 0 unit。62 声明输入/38 证据 HASHES_MATCH，manifest `3b6d247187a37ebcef5915156fae15810f7ea388fec565e337e9eb03be522ed8`。
- 下一项：审计日志/FAQ 列表/提示词模型三项需手工指定 actor 后转换；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。

### 2026-11-03 BE 类目启用上级缺失的当前授权（actor 角色撤销）

- 既有 PATCH `/admin/categories/{categoryId}/status` 已在 `上级 findForUpdate 空结果` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN+PRODUCT_OPERATOR 的 sys_user_role）围栏：上级缺失后撤权 403 非 404，成功 200，事务无法开启 503，非法 ID 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998971，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-enable-missing-ancestor-actor-final-authority 契约/证据。下一项核对其它已放行独立窗口；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `610aa7f9935a`）

### 2026-11-03 BE 类目写后详情缺失的当前授权（actor 角色撤销）

- 既有 POST `/admin/categories` 已在 `findManagedById 空结果` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN+PRODUCT_OPERATOR 的 sys_user_role）围栏：详情缺失后撤权 403 非 404 且同事务回滚，成功 201，事务无法开启 503，非法请求体 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998961，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-write-missing-detail-actor-final-authority 契约/证据。下一项类目启用上级缺失 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `c7038a260248`）

### 2026-11-03 BE 品牌写后详情缺失的当前授权（actor 角色撤销）

- 既有 POST `/admin/brands` 已在 `findManagedById 空结果` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN+PRODUCT_OPERATOR 的 sys_user_role）围栏：详情缺失后撤权 403 非 404 且同事务回滚，成功 201，事务无法开启 503，非法请求体 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998951，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-write-missing-detail-actor-final-authority 契约/证据。下一项类目写后详情缺失 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `e8a7bc45c64e`）

### 2026-11-03 BE 类目属性创建写后的当前授权（actor 角色撤销）

- 既有 POST `/admin/categories/{categoryId}/attributes` 已在 `insertBinding` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：写后撤权 403 且同事务回滚，成功 201，事务无法开启 503，非法请求体 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998941，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-attribute-create-actor-final-authority 契约/证据。下一项品牌写后详情缺失 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `ce62776ad30f`）

### 2026-11-03 BE 类目属性列表读后的当前授权（actor 角色撤销）

- 既有 GET `/admin/categories/{categoryId}/attributes` 已在 `findManagedByCategory` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，非法 ID 400，成功 200，事务无法开启 503，非法 ID 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998931，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-attribute-list-actor-final-authority 契约/证据。下一项类目属性创建写后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `573574e155f3`）

### 2026-11-03 BE 类目列表读后的当前授权（actor 角色撤销）

- 既有 GET `/admin/categories` 已在 `findAllManaged` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，成功 200，事务无法开启 503，非法请求 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过11秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998921，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-list-actor-final-authority 契约/证据。下一项类目属性列表读后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `a1ef510604a6`）

### 2026-11-03 BE 品牌列表读后的当前授权（actor 角色撤销）

- 既有 GET `/admin/brands` 已在 `findAllManaged` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED；本项把原全局权限剥离 HTTP IT 转为写/读后独立提交 actor 角色撤销（删除该用户 PLATFORM_ADMIN 的 sys_user_role）围栏：读后撤权 403 且不返回列表，成功 200，事务无法开启 503，非法请求 400。原 HTTP IT 保持。
- 新1unit、工作区全量2930unit/295类00:28/18:10:45（七项同批）；相关IT首轮通过16秒。新行程11次=2登录+9应用；读后独立撤权403，恢复后成功。终态 userId 998911，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-list-actor-final-authority 契约/证据。下一项类目列表读后 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `5158593ca6ea`）

### 2026-11-03 BE 类目软删除写后的当前授权（actor 角色撤销）

- 既有 DELETE `/admin/categories/{categoryId}?version=` 已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚行仍存活，成功 204，事务无法开启 503，非法版本 400。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998901，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-delete-actor-final-authority 契约/证据。下一项类目列表/属性 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `4d3496e49796`）

### 2026-11-03 BE 类目启停写后的当前授权（actor 角色撤销）

- 既有 PATCH `/admin/categories/{categoryId}/status` 已在 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚状态，成功 200 enabled false，事务无法开启 503，非法请求体 400。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998891，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-status-actor-final-authority 契约/证据。下一项类目软删除 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `ae01759b22ab`）

### 2026-11-03 BE 类目更新写后的当前授权（actor 角色撤销）

- 既有 PATCH `/admin/categories/{categoryId}` 已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚名称与版本，成功 200 version 2，事务无法开启 503，非法请求体 400。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过17秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998881，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-update-actor-final-authority 契约/证据。下一项类目启停 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `7d365ce8e951`）

### 2026-11-03 BE 类目创建写后的当前授权（actor 角色撤销）

- 既有 POST `/admin/categories` 已在 `insert` 后再核同一 actor 当前 DB `catalog:manage`，类目写服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor PLATFORM_ADMIN 角色撤销 HTTP 围栏：撤权 403 且同事务回滚计数仍 0，成功 201 DISABLED，事务无法开启 503，非法请求体 400。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2923unit/295类00:29/16:49:46（类目四项同批）；相关IT首轮通过12秒。新行程11次=2登录+9应用；写后独立撤权403，恢复后成功。终态 userId 998871，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 category-create-actor-final-authority 契约/证据。下一项类目更新 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `a61caabdaecd`）

### 2026-11-03 BE 品牌软删除写后的当前授权（actor 角色撤销）

- 既有 DELETE `/admin/brands/{brandId}?version=` 已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor 角色撤销 HTTP 围栏：撤权 403 且同事务回滚行仍存活，事务无法开启 503，非法版本 400，成功 204。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2919unit/295类00:29/16:39:58；相关IT首轮通过00:17/16:39:19。新行程11次=2登录+9应用；写后独立撤权403且行仍存活、版本仍1，恢复后204。终态 userId 998861、brandId 998861001、deleted true，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-delete-actor-final-authority 契约/证据。下一项类目创建 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `29de3b3ec152`）

### 2026-11-03 BE 品牌启停写后的当前授权（actor 角色撤销）

- 既有 PATCH `/admin/brands/{brandId}/status` 已在 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW/READ_COMMITTED/十秒；本项补写后独立提交 actor 角色撤销 HTTP 围栏：撤权 403 且同事务回滚，事务无法开启 503，非法请求体 400，成功 200。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2918unit/295类00:30/16:38:28；相关IT首轮通过00:20/16:21:38。新行程11次=2登录+9应用；写后独立撤权403且状态仍ENABLED、版本仍1，恢复后200 enabled false version 2。终态 userId 998851、brandId 998851001，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-status-actor-final-authority 契约/证据。下一项品牌删除 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `22a9420fcc6f`）

### 2026-11-03 BE 品牌更新写后的当前授权（actor 角色撤销）

- PATCH `/admin/brands/{brandId}` 原先已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，服务已独立 REQUIRES_NEW；本项补写后独立提交 actor 角色撤销围栏，撤权403且回滚，事务无法开启503，非法请求体400。
- 新1unit、工作区全量2917unit/295类；相关IT第二轮通过00:18/16:13:54（首轮因 Docker 停止/容器断连未发出请求），全量00:36/16:17:39。新行程11次=2登录+9应用；写后独立撤权403且名称仍原值、版本仍1，恢复后200 version 2。终态 userId 998841、brandId 998841001、name Updated brand fence、writeAfterRevocation true，模型0。
- 3 自有 Java 生产无语义改动 2 测/当前 28/4 证据 HASHES_MATCH。见 brand-update-actor-final-authority 契约/证据。下一项品牌启停 later-style；模型聊天生成、P1 售后、B21 UI 仍后续，不触待批 Embedding。（manifest `fb183044112f`）

### 2026-11-02 BE 品牌创建写后的当前授权（actor 角色撤销）

- POST `/admin/brands` 原先已在 `insert` 后再核同一 actor 当前 DB `catalog:manage`，品牌写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚计数仍 0，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改更新/启停/删除。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2916unit/295类与1相关IT首轮全过00:28/22:05:15、00:17/22:04:46；新行程11次=2登录+9应用。写后独立撤权403且计数仍0，恢复后201 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998831、brandId 2117256605993336834、code BRAND_CREATE_FENCE、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH（manifest `558bd3397677`）；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-create-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项品牌更新 later-style；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体内容读后的当前授权（actor 角色撤销）

- GET `/admin/files/{fileId}/content` 原先已在 `findManagedProductMedia` 后再核同一 actor 当前 DB `catalog:manage`，访问服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回 Location，事务无法开启 503。非法 ID 400。售后仍属 P1。本项不改上传或媒体关联写。既有全局权限剥离 HTTP IT 保持。签名器桩化。
- 新1unit、工作区全量2915unit/295类与1相关IT首轮全过00:28/22:00:16、00:16/21:59:47；新行程11次=2登录+9应用。读后独立撤权403且不返回 Location，恢复后307；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 userId 998821、fileId 998821004、redirected true、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-content-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体上传写后的当前授权（actor 角色撤销）

- POST `/admin/files/product-media` 原先已在 `insertUploading` 后再核同一 actor 当前 DB `catalog:manage`，上传服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且不留下 ACTIVE 行，事务无法开启 503。非法文件名 422。售后仍属 P1。本项不改内容读取或媒体关联写。既有全局权限剥离 HTTP IT 保持。对象存储 put/delete 桩化。
- 新1unit、工作区全量2914unit/295类与1相关IT首轮全过00:29/21:55:36、00:17/21:55:07；新行程11次=2登录+9应用。写后独立撤权403且 ACTIVE 仍0，恢复后201；匿名401、错误角色403、暖JWT 403、池满503、非法文件名422保持；终态 userId 998811、fileId 2117254179936636930、originalName cover.png、status ACTIVE、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-upload-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体删除写后的当前授权（actor 角色撤销）

- DELETE `/admin/products/{productId}/media/{fileId}` 原先已在 `delete` 后再核同一 actor 当前 DB `catalog:manage`，媒体写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚关联仍存活、文件对象仍在，事务无法开启 503。非法版本 400。售后仍属 P1。本项不改创建/替换。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2913unit/295类与1相关IT首轮全过00:27/21:50:05、00:17/21:49:37；新行程11次=2登录+9应用。写后独立撤权403且关联仍存活、文件对象仍在，恢复后204；匿名401、错误角色403、暖JWT 403、池满503、非法版本400保持；终态 userId 998801、productId 998801001、fileId 998801004、deleted true、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-delete-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体替换写后的当前授权（actor 角色撤销）

- PUT `/admin/products/{productId}/media/{fileId}` 原先已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，媒体写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚说明仍为原值，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改创建/删除。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2912unit/295类与1相关IT首轮全过00:28/21:45:49、00:16/21:45:18；新行程11次=2登录+9应用。写后独立撤权403且说明仍为原值，恢复后200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998791、productId 998791001、fileId 998791004、altText Replaced alt、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-replace-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体创建写后的当前授权（actor 角色撤销）

- POST `/admin/products/{productId}/media` 原先已在 `insert` 后再核同一 actor 当前 DB `catalog:manage`，媒体写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚计数仍 0，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改替换/删除。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2911unit/295类与1相关IT首轮全过00:26/21:43:16、00:17/21:42:47；新行程11次=2登录+9应用。写后独立撤权403且计数仍0，恢复后201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998781、productId 998781001、fileId 998781004、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-create-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE SKU 删除写后的当前授权（actor 角色撤销）

- DELETE `/admin/products/{productId}/skus/{skuId}` 原先已在 `softDelete` 后再核同一 actor 当前 DB `catalog:manage`，SKU 写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚行仍存活，事务无法开启 503。非法版本 400。售后仍属 P1。本项不改创建/替换。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2910unit/295类与1相关IT首轮全过00:27/21:40:16、00:16/21:39:47；新行程11次=2登录+9应用。写后独立撤权403且行仍存活，恢复后204；匿名401、错误角色403、暖JWT 403、池满503、非法版本400保持；终态 userId 998771、productId 998771001、skuId 998771002、deleted true、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-sku-delete-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE SKU 替换写后的当前授权（actor 角色撤销）

- PUT `/admin/products/{productId}/skus/{skuId}` 原先已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，SKU 写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚编码仍为原值，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改创建/删除。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2909unit/295类与1相关IT首轮全过00:26/21:35:15、00:16/21:34:37；新行程11次=2登录+9应用。写后独立撤权403且编码仍为原值，恢复后200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998761、productId 998761001、skuId 998761002、skuCode SKU_REPLACE_FENCE、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-sku-replace-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE SKU 创建写后的当前授权（actor 角色撤销）

- POST `/admin/products/{productId}/skus` 原先已在 `insert` 后再核同一 actor 当前 DB `catalog:manage`，SKU 写服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚不插入，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改替换/删除。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2908unit/295类与1相关IT首轮全过00:29/21:30:13、00:16/21:29:35；新行程11次=2登录+9应用。写后独立撤权403且计数仍0，恢复后201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998751、productId 998751001、skuCode SKU_CREATE_FENCE、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-sku-create-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品状态写后的当前授权（actor 角色撤销）

- PATCH `/admin/products/{productId}/status` 原先已在 `updateStatus` 后再核同一 actor 当前 DB `catalog:manage`，状态服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 DRAFT，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改创建/更新。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2907unit/295类与1相关IT首轮全过00:26/21:25:20、00:16/21:24:44；新行程11次=2登录+9应用。写后独立撤权403且状态仍 DRAFT，恢复后200 PENDING_REVIEW；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998741、productId 998741001、status PENDING_REVIEW、mysqlVersion 3、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-status-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品更新写后的当前授权（actor 角色撤销）

- PATCH `/admin/products/{productId}` 原先已在 `update` 后再核同一 actor 当前 DB `catalog:manage`，更新服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚标题仍为原值，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改创建/状态。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2906unit/295类与1相关IT首轮全过00:26/21:21:18、00:17/21:20:42；新行程11次=2登录+9应用。写后独立撤权403且标题仍为原值，恢复后200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998731、productId 998731001、title Updated product、mysqlVersion 3、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-update-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品创建写后的当前授权（actor 角色撤销）

- POST `/admin/products` 原先已在 `insert` 后再核同一 actor 当前 DB `catalog:manage`，创建服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚不插入，事务无法开启 503。非法请求体 400。售后仍属 P1。本项不改更新/状态。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2905unit/295类与1相关IT首轮全过00:26/21:18:38、00:16/21:18:01；新行程11次=2登录+9应用。写后独立撤权403且计数仍0，恢复后201 DRAFT；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 998721、productId 2117244840890929153、status DRAFT、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-create-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引诊断读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/products/{productId}/index-diagnostic` 原先已在 `lastIncremental` 后再核同一 actor 当前 DB `catalog:manage` 与 `index-job:manage`，快照服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，并把快照读隔离改为 READ_COMMITTED，读后撤权 403 且不返回诊断，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改清理/修复/重建。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2904unit/295类与1相关IT首轮全过00:26/21:14:54、00:17/21:14:15；新行程11次=2登录+9应用。读后独立撤权403且不返回诊断，恢复后200；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998711、productId 998711001、readAfterRevocation true，模型0。
- 3自有Java1生产隔离改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-index-diagnostic-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 全量重建发布写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-rebuilds/{jobId}/publish` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，发布服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 READY，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/预览/受理/取消。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2903unit/295类与1相关IT首轮全过00:27/21:10:24、00:16/21:09:49；新行程11次=2登录+9应用。写后独立撤权403且任务仍 READY，恢复后202 PUBLISHING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998701、jobId 998701001、status PUBLISHING、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-publish-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 全量重建取消写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-rebuilds/{jobId}/cancel` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，取消服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 PENDING，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/预览/受理/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2902unit/295类与1相关IT首轮全过00:27/21:05:12、00:17/21:04:35；新行程11次=2登录+9应用。写后独立撤权403且任务仍 PENDING，恢复后200 CANCELLED；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998691、jobId 998691001、status CANCELLED、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-cancel-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 全量重建受理写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-rebuilds` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，受理服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚任务计数仍 0，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/预览/取消/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2901unit/295类与1相关IT首轮全过00:27/21:00:18、00:17/20:59:43；新行程11次=2登录+9应用。写后独立撤权403且任务计数仍 0，恢复后202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998681、jobId 2117240234781798402、status PENDING、jobCount 1、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-request-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 全量重建预览读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/index-rebuilds/preview` 原先已在 `projectionCounts` 后再核同一 actor 当前 DB `maintenance:manage`，预览服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回预览，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/受理/取消/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2900unit/295类与1相关IT首轮全过00:26/20:55:16、00:17/20:54:41；新行程11次=2登录+9应用。读后独立撤权403且不返回预览，恢复后200 activeGeneration 1；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998671、activeGeneration 1、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-preview-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 全量重建详情读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/index-rebuilds/{jobId}` 原先已在 `find` 后再核同一 actor 当前 DB `maintenance:manage`，详情服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回任务，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/预览/受理/取消/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2899unit/295类与1相关IT首轮全过00:27/20:50:13、00:16/20:49:38；新行程11次=2登录+9应用。读后独立撤权403且不返回任务，恢复后200 FAILED；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998661、jobId 998661001、status FAILED、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-detail-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 全量重建列表读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/index-rebuilds` 原先已在 `list` 后再核同一 actor 当前 DB `maintenance:manage`，列表服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回页，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改详情/预览/受理/取消/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2898unit/295类与1相关IT首轮全过00:26/20:45:25、00:17/20:44:51；新行程11次=2登录+9应用。读后独立撤权403且不返回页，恢复后200 itemCount 1；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998651、jobId 998651001、itemCount 1、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-list-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 单品修复发布写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/publish` 原先已在 `audit` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，发布服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 READY，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/预览/受理/取消。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2897unit/295类与1相关IT首轮全过00:27/20:40:17、00:16/20:39:39；新行程11次=2登录+9应用。写后独立撤权403且任务仍 READY，恢复后202 PUBLISHING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998641、productId 998641200、jobId 998641001、status PUBLISHING、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-publish-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 单品修复取消写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/cancel` 原先已在 `audit` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，取消服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 PENDING，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/预览/受理/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2896unit/295类与1相关IT首轮全过00:27/20:35:14、00:16/20:34:36；新行程11次=2登录+9应用。写后独立撤权403且任务仍 PENDING，恢复后200 CANCELLED；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998631、productId 998631200、jobId 998631001、status CANCELLED、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-cancel-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 单品修复受理写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/products/{productId}/index-repairs` 原先已在 `audit` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，受理服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。审计 `INSERT … SELECT sys_user_role` 会挡住 actor 角色撤销。本项拆开角色查找与审计写入并补该围栏，写后撤权 403 且同事务回滚任务计数仍 0，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/预览/取消/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2895unit/295类与1相关IT第二轮全过00:26/20:32:43、00:16/20:32:07；新行程11次=2登录+9应用。写后独立撤权403且任务计数仍 0，恢复后202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998621、productId 998621200、sourceJobId 998621000、status PENDING、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-request-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 单品修复预览读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/products/{productId}/index-repairs/preview` 原先已在目录 `snapshot` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，预览服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回预览，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/详情/受理/取消/发布。缺失商品 403 非 404 保持。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2894unit/295类与1相关IT首轮全过00:28/20:25:42、00:17/20:25:04；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 activeGeneration 2；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998611、productId 998611200、sourceJobId 998611000、activeGeneration 2、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-preview-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 单品修复详情读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/products/{productId}/index-repairs/{jobId}` 原先已在 `find` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，详情服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回详情，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/预览/受理/取消/发布。缺失查找 403 非 404 保持。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2893unit/295类与1相关IT首轮全过00:27/20:22:24、00:17/20:21:48；新行程11次=2登录+9应用。读后独立撤权403，恢复后200 FAILED；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998601、productId 998601200、jobId 998601001、status FAILED、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-detail-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 单品修复列表读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/products/{productId}/index-repairs` 原先已在 `listRepairs` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，列表服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回页，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改预览/详情/受理/取消/发布。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2892unit/295类与1相关IT首轮全过00:28/20:18:29、00:17/20:17:53；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 itemCount 1；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998591、productId 998591200、jobId 998591001、itemCount 1、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-list-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理候选预览读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/index-cleanup-candidates` 原先已在快照 `load` 后再核同一 actor 当前 DB `maintenance:manage`，也已有确认阶段 later-style 围栏，但 `load` 事务为 REPEATABLE_READ，读后独立提交 actor 角色撤销会被同一事务快照挡住。本项把 `load` 改为独立 REQUIRES_NEW/READ_COMMITTED/五秒短读事务并补该围栏，读后撤权 403 且不返回页，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改确认/领取/取消/恢复/对账。既有全局权限剥离 HTTP IT 与确认 later-style HTTP IT 保持。`loadTarget`/`currentActor` 仍 REPEATABLE_READ。
- 新1unit、工作区全量2891unit/295类与1相关IT首轮全过00:33/20:11:26、00:19/20:10:42；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 itemCount 1；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998581、sourceJobId 998581000、itemCount 1、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-preview-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理对账预览读后的当前授权（actor 角色撤销）

- GET `/admin/catalog/index-cleanups/{taskId}/reconciliation-preview` 原先已在 ES `inspect` 后再核同一 actor 当前 DB `maintenance:manage`，预览服务保持 NEVER，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回观察，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改对账写/详情/列表。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2890unit/295类与1相关IT首轮全过00:35/20:07:44、00:17/20:07:05；新行程11次=2登录+9应用。读后独立撤权403，恢复后200 INDEX_ABSENT；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998571、taskId 998571001、observation INDEX_ABSENT、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-reconciliation-preview-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理任务对账写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-cleanups/{taskId}/reconcile` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，对账服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 REVIEW_REQUIRED，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改详情/列表/领取/取消/恢复/受理。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2889unit/295类与1相关IT首轮全过00:32/20:04:36、00:19/20:04:01；新行程11次=2登录+9应用。写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后200 COMPLETED/ABSENT_CONFIRMED；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998561、taskId 998561001、sourceJobId 998561000、status COMPLETED、outcome ABSENT_CONFIRMED、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-reconcile-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理任务受理写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-cleanups` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，受理服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚任务计数仍 0，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改详情/列表/领取/取消/恢复。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2888unit/295类与1相关IT首轮全过00:29/20:00:09、00:16/19:59:36；新行程11次=2登录+9应用。写后独立撤权403且任务计数仍 0，恢复后202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998551、sourceJobId 998551000、status PENDING、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-request-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理任务恢复写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-cleanups/{taskId}/resume` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，恢复服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 REVIEW_REQUIRED，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改详情/列表/领取/取消。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2887unit/295类与1相关IT首轮全过00:26/19:55:19、00:16/19:54:50；新行程11次=2登录+9应用。写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998541、taskId 998541001、sourceJobId 998541000、status PENDING、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-resume-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理任务取消写后的当前授权（actor 角色撤销）

- POST `/admin/catalog/index-cleanups/{taskId}/cancel` 原先已在 `audit` 后再核同一 actor 当前 DB `maintenance:manage`，取消服务已独立 REQUIRES_NEW，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚仍 PENDING，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改详情/列表/领取/恢复。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2886unit/295类与1相关IT首轮全过00:25/19:51:07、00:16/19:50:31；新行程11次=2登录+9应用。写后独立撤权403且任务仍 PENDING，恢复后200 CANCELLED；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998531、taskId 998531001、status CANCELLED、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-cancel-actor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理任务列表读后的当前授权

- GET `/admin/catalog/index-cleanups` 原先已在 `list` 后再核同一 actor 当前 DB `maintenance:manage`，列表服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回页，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改详情/领取/取消/恢复。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2885unit/295类与1相关IT首轮全过00:26/19:45:05、00:17/19:44:34；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 itemCount 1；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998521、taskId 998521001、itemCount 1、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理任务详情读后的当前授权

- GET `/admin/catalog/index-cleanups/{taskId}` 原先已在 `find` 后再核同一 actor 当前 DB `maintenance:manage`，详情服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回详情，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改列表/领取/取消/恢复。缺失查找 403 非 404 保持。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2884unit/295类与1相关IT首轮全过00:26/19:41:24、00:16/19:40:36；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998511、taskId 998511001、status PENDING、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引清理确认读后的当前授权

- GET `/admin/catalog/index-cleanup-candidates` 原先已在快照 `load` 后再核同一 actor 当前 DB `maintenance:manage`，但 ES 观察之后的 `confirm` 未独立 REQUIRES_NEW，也未在路由核对后再核当前授权。现确认独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，路由核对后再核，撤权 403 且不返回页，事务无法开启 503。非法查询 400。售后仍属 P1。本项不改领取/取消/恢复。既有预览列表读后 HTTP IT 保持。
- 新2unit、工作区全量2883unit/295类与1相关IT通过00:26/19:38:07、00:16/19:37:35；新行程11次=2登录+9应用。确认后独立撤权403，恢复后200；匿名401、错误角色403、暖JWT 403、池满503、非法查询400保持；终态 userId 998501、itemCount 0、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-confirm-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识来源详情读后的当前授权

- GET `/admin/knowledge/sources/{sourceId}` 原先已在 `findById` 后再核同一 actor 当前 DB `knowledge:manage`，详情服务已独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。本项补该围栏，读后撤权 403 且不返回详情，事务无法开启 503。非法 sourceId 400。售后仍属 P1。本项不改列表/CRUD。缺失查找 403 非 404 保持。
- 新2unit、工作区全量2881unit/295类与1相关IT首轮全过00:26/19:30:51、00:16/19:30:19；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 ENABLED；匿名401、错误角色403、暖JWT 403、池满503、非法sourceId 400保持；终态 userId 998491、sourceId 998491100、status ENABLED、readAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识来源列表读后的当前授权

- GET `/admin/knowledge/sources` 原先已在 `findPage` 后再核同一 actor 当前 DB `knowledge:manage`，列表服务已独立 REQUIRES_NEW，但授权 SQL `currentManagerRole` 未独立 REQUIRES_NEW，也缺少读后独立提交 actor 角色撤销后期风格 HTTP 围栏。现授权查找独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，读后撤权 403 且不返回页，事务无法开启 503。非法 status 400。售后仍属 P1。本项不改来源详情/CRUD。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2879unit/295类与1相关IT首轮全过00:26/19:25:50、00:16/19:25:15；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 total 1；匿名401、错误角色403、暖JWT 403、池满503、非法status 400保持；终态 userId 998481、sourceId 998481100、total 1、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品索引任务重试写后的当前授权

- POST `/admin/catalog/index-jobs/{jobId}/retry` 原先已在 `scheduleRetry` 后再核同一 actor 当前 DB `catalog:manage`+`index-job:manage`，但写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚 RETRY_WAIT，事务无法开启 503。非法 jobId 400。售后仍属 P1。本项不改列表/详情读。缺失查找 403 非 404 保持。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2878unit/295类与1相关IT首轮全过00:25/19:20:56、00:16/19:20:06；新行程11次=2登录+9应用。写后独立撤权403且任务仍FAILED，恢复后202且 RETRY_WAIT；匿名401、错误角色403、暖JWT 403、池满503、非法jobId 400保持；终态 userId 998471、jobId 998471400、status RETRY_WAIT、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-index-job-retry-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识索引任务重试写后的当前授权

- POST `/admin/knowledge/jobs/{jobId}/retry` 原先已在 `scheduleRetry` 后再核同一 actor 当前 DB `knowledge:manage`，但写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交 actor 角色撤销后期风格 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚 RETRY_WAIT，事务无法开启 503。非法 jobId 400。售后仍属 P1。本项不改列表/详情读。缺失查找 403 非 404 保持。既有全局权限剥离 HTTP IT 保持。
- 新1unit、工作区全量2877unit/295类与1相关IT首轮全过00:26/19:16:40、00:16/19:16:05；新行程11次=2登录+9应用。写后独立撤权403且任务仍FAILED，恢复后202且 RETRY_WAIT；匿名401、错误角色403、暖JWT 403、池满503、非法jobId 400保持；终态 userId 998461、jobId 998461400、status RETRY_WAIT、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-index-job-retry-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识动作回执读后的当前授权

- POST `/admin/knowledge/versions/{versionId}/{operation}/result` 原先已在 `observe` 后再核同一 actor 当前 DB `knowledge:manage`，但仓储读事务为 NEVER，也缺少读后独立提交撤权后期风格 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，读后撤权 403 且不返回观察，事务无法开启 503。非法确认体 400。售后仍属 P1。本项不改发布/停用/来源 CRUD。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2876unit/295类与1相关IT首轮全过00:25/19:13:34、00:16/19:13:01；新行程11次=2登录+9应用。读后独立撤权403，恢复后200且 UNCONFIRMED；匿名401、错误角色403、暖JWT 403、池满503、非法确认体400保持；终态 userId 998451、sourceId 998451100、versionId 998451200、observation UNCONFIRMED、observedVersionStatus ACTIVE、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-action-receipt-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识版本发布写后的当前授权

- POST `/admin/knowledge/versions/{versionId}/publish` 原先已在仓储写入 ACTIVE 后再核同一 actor 当前 DB `knowledge:manage`，但写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交撤权后期风格 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚 ACTIVE，事务无法开启 503。非法确认体 400。索引核验打桩。售后仍属 P1。回滚与发布共用 `activate`。本项不改停用/来源 CRUD。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2875unit/295类与1相关IT首轮全过00:25/19:10:21、00:17/19:09:49；新行程11次=2登录+9应用。写后独立撤权403且版本仍INDEXING，恢复后200且 ACTIVE；匿名401、错误角色403、暖JWT 403、池满503、非法确认体400保持；终态 userId 998441、sourceId 998441100、versionId 998441200、status ACTIVE、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-publication-activate-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识版本停用写后的当前授权

- POST `/admin/knowledge/versions/{versionId}/disable` 原先已在仓储写入 DISABLED 后再核同一 actor 当前 DB `knowledge:manage`，但写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交撤权后期风格 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚 DISABLED，事务无法开启 503。非法确认体 400。售后仍属 P1。本项不改发布/回滚/来源 CRUD。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2874unit/295类与1相关IT首轮全过00:26/19:05:56、00:17/19:05:23；新行程11次=2登录+9应用。写后独立撤权403且版本仍ACTIVE，恢复后200且 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法确认体400保持；终态 userId 998431、sourceId 998431100、versionId 998431200、status DISABLED、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-publication-disable-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 失败媒资恢复写后的当前授权

- POST `/admin/files/{fileId}/recovery` 原先已独立 `REQUIRES_NEW` 并在 `markDeleted` 后再核同一 actor 当前 DB `catalog:manage`，但缺少写后独立提交撤权后期风格 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚 DELETED，事务无法开启 503。非法 fileId 400。对象存储 delete 打桩。售后仍属 P1。本项不改上传/发现。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2873unit/295类与1相关IT首轮全过00:26/19:01:47、00:16/19:01:15；新行程11次=2登录+9应用。写后独立撤权403且文件仍FAILED，恢复后200且 DELETED；匿名401、错误角色403、暖JWT 403、池满503、非法fileId 400保持；终态 userId 998421、fileId 998421500、recoveryState DELETED、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见owned-failed-media-recovery-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 用户角色替换写后的当前授权

- PUT `/admin/users/{userId}/roles` 原先已独立 `REQUIRES_NEW` 并在写入后再核同一 actor 当前 DB `rbac:manage`，但缺少写后独立提交撤权 HTTP 围栏。本项补该围栏，写后撤权 403 且同事务回滚角色替换，事务无法开启 503。非法 userId 400。售后仍属 P1。本项不改登录/鉴权读。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2872unit/295类与1相关IT首轮全过00:25/18:55:36、00:16/18:55:03；新行程11次=2登录+9应用。写后独立撤权403且目标仍CUSTOMER，恢复后替换200且 CUSTOMER_SERVICE；匿名401、错误角色403、暖JWT 403、池满503、非法userId 400保持；终态 userId 998411、targetUserId 998413、roleCode CUSTOMER_SERVICE、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-role-replace-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 库存调整写后的当前授权

- POST `/admin/inventory/{inventoryId}/adjustments` 原先已在调整写入后再核同一 actor 当前 DB `inventory:manage`，但 TransactionTemplate 传播为默认 REQUIRED，也缺少写后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚在手与 ADJUST 台账，事务无法开启 503。非法 inventoryId 400。售后仍属 P1。本项不改仓/库存/台账读。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2871unit/295类与1相关IT首轮全过00:26/18:50:48、00:16/18:50:14；新行程11次=2登录+9应用。写后独立撤权403且在手仍10，恢复后调整200且 afterOnHand 11；匿名401、错误角色403、暖JWT 403、池满503、非法inventoryId 400保持；终态 userId 998401、warehouseId 998401050、inventoryId 998401070、ledgerId 2117207650878156801、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见inventory-adjustment-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE Mock 物流事件写后的当前授权

- POST `/admin/fulfillment/shipments/{shipmentId}/mock-events` 原先已独立 `REQUIRES_NEW` 并在写入后再核同一 actor 当前 DB Mock 物流范围，但缺少写后独立提交撤权 HTTP 围栏。本项补该围栏，不改生产语义。写后撤权 403 且同事务回滚 MOCK_LOGISTICS 事件，事务无法开启 503。非法 shipmentId 400。售后仍属 P1。本项不改商城物流事件/认领/发货。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2870unit/295类与1相关IT首轮全过00:26/18:45:27、00:17/18:44:53；新行程11次=2登录+9应用。写后独立撤权403且事件行数0，恢复后新建201且 MOCK_LOGISTICS；匿名401、错误角色403、暖JWT 403、池满503、非法shipmentId 400保持；终态 userId 998391、orderId 998391100、warehouseId 998391050、shipmentId 998391400、eventId 2117206304011661313、eventType TRANSIT、source MOCK_LOGISTICS、writeAfterRevocation true，模型0。
- 3自有Java生产无语义改动2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见mock-shipment-event-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 履约物流事件写后的当前授权

- POST `/admin/fulfillment/shipments/{shipmentId}/events` 原先已在事件写入后再核同一 actor 当前 DB `fulfillment:manage`，但商城写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚事件，事务无法开启 503。非法 shipmentId 400。Mock 物流已独立 REQUIRES_NEW，本项不改。售后仍属 P1。本项不改认领/发货。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2869unit/295类与1相关IT首轮全过00:25/18:40:33、00:16/18:40:01；新行程11次=2登录+9应用。写后独立撤权403且事件行数0，恢复后新建201；匿名401、错误角色403、暖JWT 403、池满503、非法shipmentId 400保持；终态 userId 998381、orderId 998381100、warehouseId 998381050、shipmentId 998381400、eventId 2117205079446872066、eventType TRANSIT、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见shipment-event-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 履约发货写后的当前授权

- POST `/admin/fulfillment/shipments/{shipmentId}/ship` 原先已在发货写入后再核同一 actor 当前 DB `fulfillment:manage`，但写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚发货与库存扣减，事务无法开启 503。非法 shipmentId 400。售后仍属 P1。本项不改认领/发货事件。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2868unit/295类与1相关IT首轮全过00:26/18:35:48、00:17/18:35:14；新行程11次=2登录+9应用。写后独立撤权403且发货单仍PICKING，恢复后发货200且SHIPPED；匿名401、错误角色403、暖JWT 403、池满503、非法shipmentId 400保持；终态 userId 998371、orderId 998371100、warehouseId 998371050、shipmentId 998371400、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见fulfillment-shipment-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 履约认领写后的当前授权

- POST `/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim` 原先已在 `insertClaim` 后再核同一 actor 当前 DB `fulfillment:manage`，但写事务未独立 `REQUIRES_NEW`，也缺少写后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒短事务，写后撤权 403 且同事务回滚认领与拣货，事务无法开启 503。非法 orderId 400。售后仍属 P1。本项不改发货/发货事件。缺失查找 403 非 404 保持。
- 既有事务注解加强、工作区全量2867unit/295类与1相关IT首轮全过00:26/18:32:21、00:16/18:31:44；新行程11次=2登录+9应用。写后独立撤权403且发货单回滚，恢复后认领201且 claimed 1；匿名401、错误角色403、暖JWT 403、池满503、非法orderId 400保持；终态 userId 998361、orderId 998361100、warehouseId 998361050、shipmentId 2117202996123529217、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见fulfillment-claim-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 库存台账读后的当前授权

- GET `/admin/inventory/{inventoryId}/logs` 原先已在 `findInventoryLedger` 前后核同一 actor 当前 DB `inventory:manage`，但只读事务未独立 `REQUIRES_NEW`，也缺少读后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，读后撤权 403 且不返回台账页，事务无法开启 503。非法 inventoryId 400。售后仍属 P1。本项不改仓库列表/库存分页。缺失查找 403 非 404 保持。
- 新1unit、工作区全量2867unit/295类与1相关IT首轮全过00:26/18:26:29、00:17/18:25:55；新行程11次=2登录+9应用。读后独立撤权403，恢复后列表200且 listed 1；匿名401、错误角色403、暖JWT 403、池满503、非法inventoryId 400保持；终态 userId 998351、inventoryId 998351070、warehouseId 998351050、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见inventory-ledger-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 库存分页读后的当前授权

- GET `/admin/inventory` 原先已在 `findInventory` 前后核同一 actor 当前 DB `inventory:manage`，但只读事务未独立 `REQUIRES_NEW`，也缺少读后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，读后撤权 403 且不返回库存页，事务无法开启 503。非法 warehouseId 400。售后仍属 P1。本项不改仓库列表/台账。
- 新1unit、工作区全量2866unit/295类与1相关IT首轮全过00:27/18:20:59、00:17/18:20:25；新行程11次=2登录+9应用。读后独立撤权403，恢复后列表200且 listed 1；匿名401、错误角色403、暖JWT 403、池满503、非法warehouseId 400保持；终态 userId 998341、inventoryId 998341070、warehouseId 998341050、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见inventory-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 仓库列表读后的当前授权

- GET `/admin/warehouses` 原先已在 `findWarehouses` 前后核同一 actor 当前 DB `inventory:manage`，但只读事务未独立 `REQUIRES_NEW`，也缺少读后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，读后撤权 403 且不返回仓库页，事务无法开启 503。售后仍属 P1。本项不改库存分页/台账。
- 新1unit、工作区全量2865unit/295类与1相关IT首轮全过00:25/18:17:54、00:17/18:17:21；新行程10次=2登录+8应用。读后独立撤权403，恢复后列表200且 listed 1；匿名401、错误角色403、暖JWT 403、池满503保持；终态 userId 998331、warehouseId 998331001、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见warehouse-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 客服队列读后的当前授权

- GET `/admin/cs/conversations` 原先已在 `findPage` 前后核同一 actor 当前 DB `cs-conversation:read`，但只读事务未独立 `REQUIRES_NEW`，也缺少读后独立提交撤权 HTTP 围栏。现独立 REQUIRES_NEW/READ_COMMITTED/五秒只读短事务，读后撤权 403 且不返回队列页，事务无法开启 503。非法 intent 400。售后仍属 P1。
- 既有事务注解加强、工作区全量2864unit/295类与1相关IT首轮全过00:27/18:12:11、00:16/18:11:32；新行程11次=2登录+9应用。读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、池满503、非法intent 400保持；终态 userId 998321、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见support-queue-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购回合受理投影围栏

- 内部 `GuideTurnTransactionService.prepare` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，二次受理撤权仍可能把已有 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。二次受理撤权 403 且首笔投影仍 PENDING、Redis 不 apply。游客受理保持 cookie 归属。恢复后先内部 project 再受理，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/18:06:22、00:17/18:05:49；新行程20次=2登录+18应用。二次受理独立撤权403且首笔投影仍PENDING，恢复后投影APPLIED且消息4；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/消息400保持；终态 sessionId 01M6DVHSJ9RDGQGYTRRCNTDSGB、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-turn-prepare-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态推进投影围栏

- 内部 `GuideStateService.advance` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。推进撤权 403 且投影仍 PENDING、Redis 不 apply。游客推进保持 cookie 归属。无公开 HTTP 写。恢复后先内部 project 再推进，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/18:01:10、00:16/18:00:32；新行程21次=2登录+19应用。写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且GET回合2；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/槽位400保持；终态 sessionId 01M6DV84DWZ3W6A02F04X8FFSP、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-advance-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态重置投影围栏

- POST `/assistant/sessions/{sessionId}/guide-state/reset` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。重置撤权 403 且投影仍 PENDING、Redis 不 apply。游客重置保持 cookie 归属。恢复后先内部 project 再重置，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:27/17:58:05、00:17/17:57:29；新行程20次=2登录+18应用。写后独立撤权403且投影仍PENDING，恢复后投影APPLIED、修订变化且回合0；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/修订400保持；终态 sessionId 01M6DV2HVMVGC7QYW7AM4KZBHA、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-reset-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态替换投影围栏

- PUT `/assistant/sessions/{sessionId}/guide-state` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。替换撤权 403 且投影仍 PENDING、Redis 不 apply。游客替换保持 cookie 归属。恢复后先内部 project 再替换，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/17:55:08、00:17/17:54:36；新行程20次=2登录+18应用。写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且修订变化；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/槽位400保持；终态 sessionId 01M6DTX8G5988C8QXBK6SET0E3、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-replace-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购提案确认投影围栏

- POST `/assistant/sessions/{sessionId}/guide-proposals/confirm` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。确认撤权 403 且投影仍 PENDING、Redis 不 apply。游客确认保持 cookie 归属。恢复后先内部 project 再确认，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:30/17:51:49、00:18/17:51:12；新行程22次=2登录+20应用。写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且修订变化；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/确认400保持；终态 sessionId 01M6DTQ1003W8XV72H48065C1C、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-proposal-confirm-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购提案签发投影围栏

- 内部 `GuideProposalTransactionService.issue` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。签发撤权 403 且投影仍 PENDING、Redis 不落、不签发提案。游客签发保持 cookie 归属。管理员非归属保持 404。恢复后先内部 project 再显式仅看有货签发，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:25/17:48:44、00:17/17:48:11；新行程20次=2登录+18应用。写后独立撤权403且投影仍PENDING、无提案键，恢复后投影APPLIED且提案键非空；匿名401、错误角色404、暖JWT 403、池满503、缺失404、非法会话号/修订400保持；终态 sessionId 01M6DTHG40C6NBQMQCDTNGFH55、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-proposal-issue-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购提案预检投影围栏

- POST `/assistant/sessions/{sessionId}/guide-proposals` 的 snapshot/check 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。预检撤权 403 且投影仍 PENDING、Redis 不落、不签发提案。游客预检保持 cookie 归属。管理员非归属保持 404。恢复后先内部 project 再 MERGE「仅看有货」，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:25/17:45:07、00:17/17:44:34；新行程20次=2登录+18应用。写后独立撤权403且投影仍PENDING、无提案键，恢复后投影APPLIED且MERGE REVIEW_REQUIRED；匿名401、错误角色404、暖JWT 403、池满503、缺失404、非法会话号/修订400保持；终态 sessionId 01M6DTAWAVPJ7HWV6TJS5GDD08、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-proposal-snapshot-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态读投影围栏

- GET `/assistant/sessions/{sessionId}/guide-state` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。读后撤权 403 且投影仍 PENDING、Redis 不落。游客读保持 cookie 归属。恢复后走 GET，不启动模型。售后仍属 P1。撤权后未写入确认用 SQL PENDING 与消息读。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:26/17:41:26、00:17/17:40:52；新行程17次=2登录+15应用。写后独立撤权403且投影仍PENDING，恢复后GET回合1、投影APPLIED；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号400保持；终态 sessionId 01M6DT442PV6TA99WNWZSJVB6W、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-read-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购生成认领投影围栏

- 内部 `GuideTurnTransactionService.claimGeneration` 对登录顾客原先在锁定之后先 `reconcile` 再核当前 DB 会话管理权限，撤权仍可能把 PENDING 写入 Redis；现把同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own` 复核挪到 `reconcile` 之前。写后撤权 403 且投影仍 PENDING、助手仍 PENDING、Redis 不落。游客认领保持 cookie 归属。恢复后先内部 project 再 claimGeneration，不启动模型。售后仍属 P1。GET 导购状态会 reconcile，未写入确认用 SQL PENDING。
- 既有11unit加强、工作区全量2864unit/295类与1相关IT首轮全过00:28/17:35:35、00:17/17:34:54；新行程18次=2登录+16应用。写后独立撤权403且投影仍PENDING、助手仍PENDING，恢复后投影APPLIED、助手STREAMING；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/请求号400保持；终态 sessionId 01M6DSS6R16273N6KPEHBFPBJ4、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-claim-generation-reconcile-fence契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购投影写后当前授权

- 内部 `GuideTurnTransactionService.project` 对登录顾客原先仅凭 JWT 归属把 PENDING 投影到 Redis，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定之后、`reconcile` 前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且投影仍 PENDING、Redis 不落。游客投影保持 cookie 归属。恢复后走内部 project，不启动模型。售后仍属 P1。GET 导购状态会 reconcile，未写入确认用 SQL PENDING。
- 新11unit、工作区全量2864unit/295类与1相关IT首轮全过00:27/17:30:45、00:18/17:30:13；新行程19次=2登录+17应用。写后独立撤权403且投影仍PENDING，恢复后投影APPLIED且GET回合1；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/请求号400保持；终态 sessionId 01M6DSGHATCA46BG5D7YTTB8QD、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-turn-project-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购生成认领写后当前授权

- 内部 `GuideTurnTransactionService.claimGeneration` 对登录顾客原先仅凭 JWT 归属把 PENDING 转为 STREAMING，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与状态转换前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且助手仍 PENDING。游客认领保持 cookie 归属。恢复后走内部 claimGeneration，不启动模型。售后仍属 P1。
- 新11unit、工作区全量2853unit/294类与1相关IT首轮全过00:26/17:24:49、00:17/17:24:18；新行程18次=2登录+16应用。写后独立撤权403且助手仍PENDING，恢复后认领且STREAMING；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/请求号400保持；终态 sessionId 01M6DS58VXWFWTWCEYXQHK9R70、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-claim-generation-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；导购投影/模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手消息追加写后当前授权

- 内部 `RagConversationService.appendMessage` / `appendPendingAssistant` 对登录顾客原先仅凭 JWT 归属写消息，写入后不再核当前 DB 会话管理权限；现独立 READ_COMMITTED/10 秒 REQUIRED 在锁定与消息插入前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且消息不落。游客追加保持 cookie 归属。恢复后走内部 append，不启动模型。售后仍属 P1。
- 新11unit、工作区全量2842unit/293类与1相关IT首轮全过00:28/17:19:32、00:14/17:18:57；新行程15次=2登录+13应用。写后独立撤权403且消息仍0，恢复后追加且消息1；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/消息400保持；终态 sessionId 01M6DRVWST0V3V5V16T2HDDJWR、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-message-append-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购回合受理写后当前授权

- POST `/assistant/chat/stream` 带 `guideTurn` 的 SQL 受理对登录顾客原先仅凭 JWT 归属写消息与受理行，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与消息/受理写入前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且消息不落。游客受理保持 cookie 归属。恢复后走内部 prepare，不启动模型。售后仍属 P1。
- 新11unit、工作区全量2831unit/292类与1相关IT首轮全过00:27/17:12:55、00:13/17:11:18；新行程17次=2登录+15应用。写后独立撤权403且消息仍0，恢复后受理且消息2；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/消息400保持；终态 sessionId 01M6DRDWHKD0W5M66Y8FP11D25、writeAfterRevocation true，模型0。
- 5自有Java1生产4测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-turn-prepare-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；导购消息追加/模型聊天生成或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态内部推进写后当前授权

- 内部 `GuideStateService.advance` 对登录顾客原先仅凭 JWT 归属写 Redis 回合，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与 `compareAndSet` 前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且 Redis 不落。无公开 HTTP 写。游客推进保持 cookie 归属。售后仍属 P1。
- 新11unit、工作区全量2820unit/291类与1相关IT首轮全过00:29/17:02:11、00:18/17:01:31；新行程18次=2登录+16应用。写后独立撤权403且回合仍0，恢复后推进且GET回合1；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/槽位400保持；终态 sessionId 01M6DQW2NAHBP0CYYE9DRS3YDW、writeAfterRevocation true，模型0。
- 5自有Java1生产4测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-advance-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；导购回合聊天或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购提案预检读后当前授权

- POST `/assistant/sessions/{sessionId}/guide-proposals` 的 snapshot/check 对登录顾客原先仅凭 JWT 归属锁定状态，读后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒在锁定后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。撤权 403 且不进入签发。空会话 404，管理员非归属保持 404。游客预检保持 cookie 归属。显式 MERGE「仅看有货」不调模型。售后仍属 P1。
- 新11unit、工作区全量2809unit/290类与1相关IT首轮全过00:28/16:52:48、00:17/16:52:13；新行程17HTTP=2登录+15应用。写后独立撤权403且Redis无提案键，恢复后签发200；匿名401、错误角色404、暖JWT 403、池满503、缺失404、非法会话号/修订400保持；终态 sessionId 01M6DQB17ETRFJ5SDB9NEWJH9N、writeAfterRevocation true，模型0。
- 4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-proposal-snapshot-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；模型 REPLACE 或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购提案签发写后当前授权

- POST `/assistant/sessions/{sessionId}/guide-proposals` 对登录顾客原先仅凭 JWT 归属签发 Redis 提案，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与 `issue`/`issueExplicit` 前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且 Redis 不落。游客签发保持 cookie 归属。显式 MERGE「仅看有货」不调模型。售后仍属 P1。
- 新11unit、工作区全量2798unit/289类与1相关IT首轮全过00:29/16:48:03、00:18/16:47:22；新行程17HTTP=2登录+15应用。写后独立撤权403且Redis无提案键，恢复后签发200；匿名401、错误角色404、暖JWT 403、池满503、缺失404、非法会话号/消息400保持；终态 sessionId 01M6DQ257Y3YXMCR8GYB1N1PPY、writeAfterRevocation true，模型0。
- 4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-proposal-issue-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；check/snapshot 或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购提案确认写后当前授权

- POST `/assistant/sessions/{sessionId}/guide-proposals/confirm` 对登录顾客原先仅凭 JWT 归属 apply Redis 提案，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与 `apply` 前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且 Redis 不落。游客确认保持 cookie 归属。售后仍属 P1。
- 新11unit、工作区全量2787unit/288类与1相关IT首轮全过00:30/16:42:45、00:18/16:42:07；新行程17HTTP=2登录+15应用。写后独立撤权403且修订不变，恢复后确认200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/确认400保持；终态 sessionId 01M6DPRHZN5GQZJKHHZKYH9GB1、writeAfterRevocation true，模型0。
- 4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-proposal-confirm-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；预览/issue 或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态重置写后当前授权

- POST `/assistant/sessions/{sessionId}/guide-state/reset` 对登录顾客原先仅凭 JWT 归属写 Redis 空槽围栏，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与 `compareAndSet` 前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且 Redis 不落。游客重置保持 cookie 归属。售后仍属 P1。
- 新11unit、工作区全量2776unit/287类与1相关IT首轮全过00:28/16:37:06、00:18/16:36:27；新行程15HTTP=2登录+13应用。写后独立撤权403且 initialized 仍 false，恢复后重置200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/修订400保持；终态 sessionId 01M6DPE5Y98QZT46MTKNBZY0GN、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-reset-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；提案或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态写后当前授权

- PUT `/assistant/sessions/{sessionId}/guide-state` 对登录顾客原先仅凭 JWT 归属写 Redis 槽位，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒在锁定与 `compareAndSet` 前后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且 Redis 不落。游客替换保持 cookie 归属。售后仍属 P1。
- 新11unit、工作区全量2765unit/286类与1相关IT首轮全过00:27/16:33:03、00:17/16:32:29；新行程15HTTP=2登录+13应用。写后独立撤权403且 initialized 仍 false，恢复后替换200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号/槽位400保持；终态 sessionId 01M6DP6XD2JH1FK047XS9Y4KT3、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-replace-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；reset/提案或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 导购状态读当前授权

- GET `/assistant/sessions/{sessionId}/guide-state` 对登录顾客原先仅凭 JWT 归属读 Redis 导购状态，查找后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。读后撤权 403。游客导购状态保持 cookie 归属。缺失 Redis 状态仍 200。售后仍属 P1。
- 新11unit、工作区全量2754unit/285类与1相关IT首轮全过00:26/16:27:15、00:17/16:26:37；新行程13HTTP=2登录+11应用。读后独立撤权403，恢复后读取200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法会话号400保持；终态 sessionId 01M6DNW540JWVXGWYAC73K9TRS、readAfterRevocation true，模型0。
- 4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-guide-state-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；导购状态写/提案或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手流回放读当前授权

- GET `/assistant/chat/stream/{traceId}/replay` 对登录顾客原先仅凭 JWT 归属回放，查找后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。读后撤权 403。游客回放保持 cookie 归属。空 Redis 回放仍 200 SSE。售后仍属 P1。
- 新11unit、工作区全量2743unit/284类与1相关IT首轮全过00:33/16:20:44、00:19/16:20:02；新行程13HTTP=2登录+11应用。读后独立撤权403，恢复后回放200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法traceId 400保持；终态 sessionId 01M6DNG04R23BDDDS4B24NH037、traceId 01M6STRM000000000000000001、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-stream-replay-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；导购状态/提案或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手会话创建写后当前授权

- POST `/assistant/sessions` 对登录顾客原先仅凭 JWT 归属创建，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且创建回滚。游客创建保持 cookie 签发。售后仍属 P1。
- 新9unit、工作区全量2732unit/283类与1相关IT首轮全过00:31/16:11:40、00:18/16:11:03；新行程11HTTP=2登录+9应用。写后独立撤权403且 ownedCount 0，恢复后创建201；匿名201、错误角色403、暖JWT 403、池满503、非法productId 400保持；终态 sessionId 01M6DMZJQM1H8J74XWWS127EM9、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-session-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；流读或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手反馈写后当前授权

- POST `/assistant/feedback` 对登录顾客原先仅凭 JWT 归属写反馈，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且反馈回滚。游客反馈保持原归属校验。售后仍属 P1。
- 新11unit、工作区全量2723unit/282类与1相关IT首轮全过00:30/16:06:59、00:17/16:06:22；新行程13HTTP=2登录+11应用。写后独立撤权403且反馈行0，恢复后写入200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法messageId 400保持；终态 sessionId 01M6DMPZZNK3WTFEXX6K5TSTPJ、messageId 01M6FEED000000000000000001、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-feedback-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；其它RAG创建/流读或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手会话消息读当前授权

- GET `/assistant/sessions/{sessionId}/messages` 对登录顾客原先仅凭 JWT 归属读消息，查找后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。读后撤权 403。游客消息读保持原归属校验。空历史仍 200。售后仍属 P1。
- 新10unit、工作区全量2712unit/281类与1相关IT首轮全过00:27/16:00:54、00:18/16:00:20；新行程13HTTP=2登录+11应用。读后独立撤权403，恢复后读取200且 listed 0；匿名401、错误角色403、暖JWT 403、池满503、非法会话号400、非法limit 400保持；终态 sessionId 01M6DMBYJ9S1MXCZQ1E3P11RFZ、readAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-session-messages-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；反馈写或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手会话列表读当前授权

- GET `/assistant/sessions` 对登录顾客原先仅凭 JWT 归属列表，查找后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。读后撤权 403。游客列表保持原归属校验。售后仍属 P1。
- 新9unit、工作区全量2702unit/280类与1相关IT首轮全过00:33/15:56:30、00:19/15:55:53；新行程12HTTP=2登录+10应用。读后独立撤权403，恢复后列表200且 listed 1；匿名401、错误角色403、暖JWT 403、池满503、非法limit 400保持；终态 sessionId 01M6DM3T1NGJQQRBHDDP0VT61E、readAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-session-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；其它RAG消息读/反馈写或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手会话删除写后当前授权

- DELETE `/assistant/sessions/{sessionId}` 对登录顾客原先仅凭 JWT 归属软删，写入后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且删除回滚。游客删除保持原归属校验。售后仍属 P1。
- 新11unit、工作区全量2693unit/279类与1相关IT首轮全过00:29/15:52:38、00:19/15:52:04；新行程13HTTP=2登录+11应用。写后独立撤权403且会话仍为ACTIVE，恢复后删除200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 sessionId 01M6DKWTENDPEPJ7GT9F95GEN5、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-session-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；其它RAG归属写/读或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 助手会话认领写后当前授权

- POST `/assistant/sessions/{sessionId}/claim` 原先仅 JWT `isAuthenticated()`，认领后不再核当前 DB 会话管理权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `ai-session:manage-own`。写后撤权 403 且认领回滚。PreAuthorize 仍 `isAuthenticated()`。售后仍属 P1。
- 新10unit、工作区全量2682unit/278类与1相关IT首轮全过00:27/15:47:08、00:17/15:46:30；新行程13HTTP=2登录+11应用。写后独立撤权403且会话仍为游客，恢复后认领200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 sessionId 01M6DKJK8ME2T0Z1F369V3B6X8、writeAfterRevocation true，模型0。
- 7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见assistant-session-claim-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；其它RAG归属写或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 未使用私有助手清理

- 购物车、资料、地址、品牌写、商品媒体写、SKU 写删除当前授权内联后不再调用的私有助手。无新 HTTP 窗口。分类写 `requireForUpdate(id, actor)` 仍保留。售后仍属 P1。
- 新8unit、工作区全量2672unit/277类首轮全过00:25/15:39:46；HTTP不适用。终态 removedHelpers 8，模型0。
- 7自有Java6生产1测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见dead-helper-removal契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 当前用户读当前授权

- GET `/auth/me` 原先仅 JWT `catalog:read`，查找后不再核当前 DB 读权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `catalog:read`。读后撤权 403。售后仍属 P1。
- 新8unit、工作区全量2664unit/276类与1相关IT首轮全过00:26/15:31:09、00:17/15:30:31；新行程10HTTP=2登录+8应用。读后独立撤权403，恢复后读取200；匿名401、无角色403、暖JWT 403、池满503保持；终态 userId 998041、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见auth-me-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；死代码助手清理或 P1 售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单支付最新读当前授权

- GET `/orders/{orderId}/payment` 原先仅 JWT `CUSTOMER` 且 `order:read-own`，查找后不再核当前 DB 读权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `order:read-own`。读后撤权 403。本项不改售后。
- 新10unit、工作区全量2656unit/275类与1相关IT首轮全过00:26/15:25:28、00:16/15:24:54；新行程12HTTP=2登录+10应用。读后独立撤权403，恢复后读取200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 orderId 998031100、authorizedMissing NOT_FOUND、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-payment-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；死代码助手清理或售后与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单支付写后当前授权

- POST `/payments/mock-pay` 原先仅 JWT `CUSTOMER` 且 `order:pay-own`，写入后不再核当前 DB 支付权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `order:pay-own`。写后撤权 403 且支付回滚。本项不改支付最新读。
- 新10unit、工作区全量2646unit/274类与1相关IT首轮全过00:59/15:21:21、00:17/15:20:06；新行程12HTTP=2登录+10应用。写后独立撤权403且状态仍为PENDING_PAYMENT、支付行0，恢复后支付201；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 orderId 998021100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-pay-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；支付最新读或死代码助手清理与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单确认写后当前授权

- POST `/orders/{orderId}/confirm` 原先仅 JWT `CUSTOMER` 且 `order:confirm-own`，写入后不再核当前 DB 确认权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `order:confirm-own`。写后撤权 403 且确认回滚。本项不改支付。
- 新10unit、工作区全量2636unit/273类与1相关IT首轮全过00:26/15:15:39、00:16/15:14:56；新行程12HTTP=2登录+10应用。写后独立撤权403且状态仍为SHIPPED，恢复后确认200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 orderId 998011100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-confirm-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；支付或死代码助手清理与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单取消写后当前授权

- POST `/orders/{orderId}/cancel` 原先仅 JWT `CUSTOMER` 且 `order:cancel-own`，写入后不再核当前 DB 取消权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `order:cancel-own`。写后撤权 403 且取消回滚。本项不改订单确认。
- 新10unit、工作区全量2626unit/272类与1相关IT首轮全过00:27/15:11:43、00:17/15:11:03；新行程12HTTP=2登录+10应用。写后独立撤权403且状态仍为PENDING_PAYMENT，恢复后取消200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 orderId 998001100、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-cancel-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；订单确认或支付与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单详情读当前授权

- GET `/orders/{orderId}` 原先仅 JWT `CUSTOMER` 且 `order:read-own`，查找后不再核当前 DB 订单读取权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `order:read-own`。读后撤权 403。本项不改订单取消/确认。
- 新9unit、工作区全量2616unit/271类与1相关IT首轮全过00:27/15:01:25、00:17/15:00:45；新行程12HTTP=2登录+10应用。读后独立撤权403，恢复后详情200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 orderId 997991100、authorizedMissing NOT_FOUND、readAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；订单取消或确认与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单列表读当前授权

- GET `/orders` 原先仅 JWT `CUSTOMER` 且 `order:read-own`，查找后不再核当前 DB 订单读取权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `order:read-own`。读后撤权 403。本项不改订单详情/取消。
- 新8unit、工作区全量2607unit/270类与1相关IT首轮全过00:26/14:57:12、00:17/14:56:35；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后列表200且listed 1；匿名401、错误角色403、暖JWT 403、池满503、非法状态400保持；终态 userId 997981、listed 1、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；订单详情或取消与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客订单创建写后当前授权

- POST `/orders` 原先仅 JWT `CUSTOMER` 且 `order:create`，写入后不再核当前 DB 下单权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `order:create`。写后撤权 403 且订单回滚。本项不改订单列表/详情/取消。
- 新10unit、工作区全量2599unit/269类与1相关IT首轮全过00:27/14:51:11、00:16/14:50:22；新行程13HTTP=2登录+11应用。写后独立撤权403且订单回滚，恢复后创建201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 orderId 2117147278037065730、orderCount 1、writeAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见order-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；订单列表/详情或取消与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客结账预览当前授权

- POST `/checkout-previews` 原先仅 JWT `CUSTOMER` 且 `order:create`，查找后不再核当前 DB 下单权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `order:create`。读后撤权 403 且不写入预览。本项不改订单创建。
- 新10unit、工作区全量2589unit/268类与1相关IT首轮全过00:27/14:42:14、00:17/14:41:43；新行程13HTTP=2登录+11应用。读后独立撤权403，恢复后预览200且ready；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法请求体400保持；终态 addressId 2117145094318800898、ready true、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见checkout-preview-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；订单创建与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客购物车删行写后当前授权

- DELETE `/cart/items/{skuId}` 原先仅 JWT `CUSTOMER` 且 `cart:manage-own`，删除后不再核当前 DB 顾客购物车权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `cart:manage-own`。写后撤权 403 且删行回滚。本项不改购物车读或加购/改数量。
- 新10unit、工作区全量2579unit/267类与1相关IT首轮全过00:26/14:36:22、00:17/14:35:52；新行程13HTTP=2登录+11应用。写后独立撤权403且行仍存活，恢复后删除200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 skuId 997951030、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见cart-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；死代码助手清理与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客购物车改数量写后当前授权

- PATCH `/cart/items/{skuId}` 原先仅 JWT `CUSTOMER` 且 `cart:manage-own`，更新后不再核当前 DB 顾客购物车权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `cart:manage-own`。写后撤权 403 且数量回滚。本项不改购物车读或加购/删行。
- 新10unit、工作区全量2569unit/266类与1相关IT首轮全过00:26/14:33:09、00:17/14:32:39；新行程14HTTP=2登录+12应用。写后独立撤权403且数量回滚，恢复后更新200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400、非法请求体400保持；终态 skuId 997941030、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见cart-update-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；购物车删行与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客购物车加购写后当前授权

- POST `/cart/items` 原先仅 JWT `CUSTOMER` 且 `cart:manage-own`，写入后不再核当前 DB 顾客购物车权限；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER` + `cart:manage-own`。写后撤权 403 且加购回滚。本项不改购物车读或其它写。
- 新10unit、工作区全量2559unit/265类与1相关IT首轮全过00:30/14:28:45、00:15/14:28:12；新行程11HTTP=2登录+9应用。写后独立撤权403且行回滚，恢复后加购201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 skuId 997931030、listedAfterCreate 1、writeAfterRevocation true，模型0。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见cart-add-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；购物车改数量/删行与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客购物车读当前授权

- GET `/cart` 原先仅 JWT `CUSTOMER` 且 `cart:manage-own`，查找后不再核当前 DB 顾客购物车权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER` + `cart:manage-own`。读后撤权 403。本项不改购物车写。
- 新7unit、工作区全量2549unit/264类与1相关IT首轮全过00:37/14:21:23、00:23/14:20:38；新行程10HTTP=2登录+8应用。读后独立撤权403，恢复后读取200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 userId 997921、listed 0、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见cart-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；购物车写与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客资料更新写后当前授权

- PATCH `/users/me` 原先仅 JWT `CUSTOMER`，更新后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER`。写后撤权 403 且昵称回滚。本项不改购物车。
- 新10unit、工作区全量2542unit/263类与1相关IT首轮全过00:32/14:16:34、00:30/14:15:52；新行程11HTTP=2登录+9应用。写后独立撤权403且昵称回滚，恢复后更新200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 userId 997911、nickname Updated profile、writeAfterRevocation true，模型0。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-profile-update-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；购物车与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客资料读当前授权

- GET `/users/me` 原先仅 JWT `CUSTOMER`，查找后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER`。读后撤权 403。本项不改资料写或购物车。
- 新8unit、工作区全量2532unit/262类与1相关IT首轮全过00:41/14:12:31、00:21/14:11:39；新行程10HTTP=2登录+8应用。读后独立撤权403，恢复后读取200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 userId 997901、nickname Synthetic profile、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-profile-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；资料更新/购物车与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客地址删除写后当前授权

- DELETE `/users/me/addresses/{addressId}` 原先仅 JWT `CUSTOMER`，软删除后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER`。写后撤权 403 且软删除回滚。本项不改资料/购物车。
- 新10unit、工作区全量2524unit/261类与1相关IT首轮全过00:33/14:07:45、00:22/14:07:02；新行程12HTTP=2登录+10应用。写后独立撤权403且行仍存活，恢复后删除204；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 addressId 2117136377363927042、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-address-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；用户资料/购物车与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客地址默认写后当前授权

- PATCH `/users/me/addresses/{addressId}/default` 原先仅 JWT `CUSTOMER`，设默认后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER`。写后撤权 403 且默认回滚。本项不改删除或资料/购物车。
- 新10unit、工作区全量2514unit/260类与1相关IT首轮全过00:23/14:03:16、00:16/14:02:37；新行程13HTTP=2登录+11应用。写后独立撤权403且默认回滚，恢复后设默认200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400保持；终态 addressId 2117135266741600257、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-address-default-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；地址删除与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客地址更新写后当前授权

- PATCH `/users/me/addresses/{addressId}` 原先仅 JWT `CUSTOMER`，更新后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER`。写后撤权 403 且更新回滚。本项不改默认/删除或资料/购物车。
- 新10unit、工作区全量2504unit/259类与1相关IT首轮全过00:34/13:42:27、00:21/13:41:26；新行程14HTTP=2登录+12应用。写后独立撤权403且标签回滚，恢复后更新200；匿名401、错误角色403、暖JWT 403、池满503、缺失404、非法ID 400、非法请求体400保持；终态 addressId 2117129935835734018、authorizedMissing NOT_FOUND、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-address-update-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；地址默认/删除与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客地址创建写后当前授权

- POST `/users/me/addresses` 原先仅 JWT `CUSTOMER`，插入后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB `CUSTOMER`。写后撤权 403 且插入回滚。本项不改更新/默认/删除或资料/购物车。
- 新8unit、工作区全量2494unit/258类与1相关IT首轮全过00:24/13:20:12、00:13/13:19:28；新行程11HTTP=2登录+9应用。写后独立撤权403且行回滚，恢复后创建201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体400保持；终态 addressId 2117124411400437762、listedAfterCreate 1、writeAfterRevocation true，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-address-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；地址更新/默认/删除与 B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 顾客地址列表读当前授权

- GET `/users/me/addresses` 原先仅 JWT `CUSTOMER`，列表 SQL 后不再核当前 DB 顾客身份；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `CUSTOMER`。列表后撤权 403。本项不改地址写或资料/购物车。
- 新7unit、工作区全量2486unit/257类与1相关IT首轮全过00:24/13:16:10、00:13/13:15:37；新行程11HTTP=2登录+9应用。列表后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 addressId 2117123439114657794、listed 1、readAfterRevocation true，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-address-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；地址写/B21 管理 UI 仍为后续切片，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 模型预算快照读当前授权

- GET `/admin/platform/model-budget` 原先仅 JWT `config:manage`，Redis 快照后不再核当前 DB 权限；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `config:manage`。快照后撤权 403。本项不改预算限额发布或其它平台配置写。
- 新7unit、工作区全量2479unit/256类与1相关IT修齐后全过00:31/13:08:56、00:16/11:20:15；新行程10HTTP=2登录+8应用。快照后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 chatLimit 2、embeddingLimit 3、readAfterRevocation true，模型0。
- 7自有Java2生产5测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见model-budget-snapshot-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 用户角色替换缺失当前授权

- PUT `/admin/users/{userId}/roles` 原先仅 JWT `rbac:manage`，空 `lockUser` 直接 404；现独立 REQUIRES_NEW/READ_COMMITTED/10 秒后再核同 actor 当前 DB 权限。空用户撤权时 403 非 404。字段仍先规范化。本项不改角色矩阵种子或其它管理写。
- 新8unit、工作区全量2472unit/255类与1相关IT修齐后全过00:26/11:15:16、00:12/11:14:41；新行程12HTTP=2登录+10应用。缺失用户后独立撤权403，恢复后缺失404、目标替换200；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 missingUserId 997831004、targetUserId 997833、authorizedMissing NOT_FOUND，模型0。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见user-role-replace-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE Mock 物流事件缺失当前授权

- POST `/admin/fulfillment/shipments/{shipmentId}/mock-events` 原先缺少独立 HTTP 证据，且 mock 写入未独立 REQUIRES_NEW；现独立 REQUIRES_NEW/READ_COMMITTED/5 秒后再核同 actor 当前 DB `fulfillment:manage`。空运单撤权时 403 非 404。字段仍先规范化。本项不改商城运单事件或发货/认领。
- 新7unit、工作区全量2464unit/254类与1相关IT首轮全过00:33/10:18:45、00:20/10:18:08；新行程11HTTP=2登录+9应用。缺失运单后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 shipmentId 997821004、source MOCK_LOGISTICS、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见mock-shipment-event-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目启用缺失祖先当前授权

- PATCH `/admin/categories/{categoryId}/status` 启用原先空祖先 `findForUpdate` 直接 404；现查找后再核同 actor 当前 DB 权限。空祖先撤权时 403 非 404。字段仍先规范化。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/更新/软删除或品牌写。
- 新7unit、工作区全量2457unit/253类与1相关IT首轮全过00:34/10:13:59、00:18/10:13:19；新行程11HTTP=2登录+9应用。缺失祖先后独立撤权403且子类目仍DISABLED，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 categoryId 997811002、parentId 997811001、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-enable-missing-ancestor-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目写后缺失详情当前授权

- POST `/admin/categories` 原先空 `findManagedById` 直接 404；现写后再核同 actor 当前 DB 权限。空详情撤权时 403 非 404 并回滚插入。字段仍先规范化。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改更新/启停/软删除或品牌写。
- 新7unit、工作区全量2450unit/252类与1相关IT首轮全过00:34/10:09:08、00:20/10:08:29；新行程11HTTP=2登录+9应用。缺失详情后独立撤权403且行回滚，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法code 400保持；终态 code CAT_DETAIL_AUTH、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-write-missing-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 品牌写后缺失详情当前授权

- POST `/admin/brands` 原先空 `findManagedById` 直接 404；现写后再核同 actor 当前 DB 权限。空详情撤权时 403 非 404 并回滚插入。字段仍先规范化。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改更新/启停/软删除或类目写。
- 新7unit、工作区全量2443unit/251类与1相关IT首轮全过00:35/10:02:41、00:19/10:02:01；新行程11HTTP=2登录+9应用。缺失详情后独立撤权403且行回滚，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法code 400保持；终态 code BRAND_DETAIL_AUTH、writeAfterRevocation true，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-write-missing-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 履约认领缺失订单当前授权

- POST `/admin/fulfillment/orders/{orderId}/warehouses/{warehouseId}/claim` 原先空 `lockOrder` 直接 404；现缺失订单后再核同 actor 当前 DB 权限。空结果撤权时 403 非 404。字段仍先规范化。独立 READ_COMMITTED/5 秒短事务。本项不改发货、发货事件或 mock 物流写路径语义。
- 新7unit、工作区全量2436unit/250类与1相关IT首轮全过00:35/09:56:54、00:19/09:56:09；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 orderId 997781004、warehouseId 997781003、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见fulfillment-claim-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 履约发货缺失查找当前授权

- POST `/admin/fulfillment/shipments/{shipmentId}/ship` 原先空 `findShipment` 直接 404；现查找后再核同 actor 当前 DB 权限。空结果撤权时 403 非 404。字段仍先规范化。独立 READ_COMMITTED/5 秒短事务。本项不改认领、发货事件或 mock 物流写路径语义。
- 新7unit、工作区全量2429unit/249类与1相关IT首轮全过00:35/09:51:31、00:20/09:50:51；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 shipmentId 997771004、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见fulfillment-shipment-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 发货事件缺失查找当前授权

- POST `/admin/fulfillment/shipments/{shipmentId}/events` 原先空 `findShipment` 直接 404；现查找后再核同 actor 当前 DB 权限。空结果撤权时 403 非 404。字段仍先规范化。独立 READ_COMMITTED/5 秒短事务。本项不改认领、发货或 mock 物流写路径语义。
- 新7unit、工作区全量2422unit/248类与1相关IT首轮全过00:34/09:45:54、00:19/09:45:16；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 shipmentId 997761004、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见shipment-event-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 库存调整缺失查找当前授权

- POST `/admin/inventory/{inventoryId}/adjustments` 原先空 `lockAccessibleInventory` 直接 404；现查找后再核同 actor 当前 DB 权限。空结果撤权时 403 非 404。字段与幂等键仍先规范化。独立 READ_COMMITTED/5 秒短事务。本项不改仓库列表、库存列表或台账读。
- 新7unit、工作区全量2415unit/247类与1相关IT首轮全过00:35/09:41:50、00:21/09:41:08；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 inventoryId 997751004、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见inventory-adjustment-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 库存台账缺失查找当前授权

- GET `/admin/inventory/{inventoryId}/logs` 原先空 `canReadInventory` 直接 404；现查找后再核同 actor 当前 DB 权限。空结果撤权时 403 非 404。ID 与分页仍先规范化。独立 READ_COMMITTED/5 秒只读短事务。本项不改仓库列表、库存列表或调整写。
- 新7unit、工作区全量2408unit/246类与1相关IT首轮全过00:38/09:37:35、00:20/09:36:49；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 inventoryId 997741004、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见inventory-ledger-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识文件受理解析先于授权

- POST `/admin/knowledge/sources/{sourceId}/versions` 原先可能在校验前查当前 `knowledge:manage`；现非法 sourceId/文件先规范化。非法 ID 400、非法文件 422，且不调用 `currentManagerRole`。写成功路径 stage 后再核保持。本项不改缺失来源或存储 PUT。
- 新7unit、工作区全量2408unit/246类与1相关IT首轮全过00:35/09:31:04、15:24/07:03:28；新行程11HTTP=2登录+9应用。非法文件在授权前422，恢复后仍422；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 sourceId 997731100、authorizedInvalidFile BUSINESS_RULE_VIOLATION，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-parse-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 本人失败媒体恢复缺失查找当前授权

- POST `/admin/files/{fileId}/recovery` 原先空 `findOwnedKey` 直接 404；现查找后再核同 actor 当前 DB 权限。空结果撤权时 403 非 404。确认与 fileId 仍先规范化。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改列表发现或存储 DELETE。
- 新2unit、工作区全量2394unit/244类与1相关IT首轮全过00:37/05:19:54、00:19/05:18:54；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 fileId 997721004、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见owned-failed-media-recovery-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体内容读后当前授权

- GET `/admin/files/{fileId}/content` 原先仅 JWT `catalog:manage`；现 ID 先规范化，真实 `findManagedProductMedia` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且不返回 Location。缺失文件撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。本项不改上传或媒体关联写。
- 新7unit、工作区全量2392unit/244类与1相关IT首轮全过00:34/05:14:56、00:15/05:14:16；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照307；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 fileId 997711004、redirected true，模型0。既有管理文件容器 IT 3/3 同步通过。
- 5自有Java1生产3测1控制器/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-content-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体上传写后当前授权

- POST `/admin/files/product-media` 原先仅 JWT `catalog:manage`；现文件先规范化，真实 `insertUploading` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且不留下 ACTIVE 行。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改内容读取或媒体关联写。
- 新7unit、工作区全量2385unit/243类与1相关IT次轮全过00:49/04:51:27、00:15/04:52:16；新行程11HTTP=2登录+9应用。写后独立撤权403且 ACTIVE 仍0，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法文件名422保持；终态 originalName cover.png、status ACTIVE，模型0。既有上传容器 IT 4/4 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-upload-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目列表读后当前授权

- GET `/admin/categories` 原先仅 JWT `catalog:manage`；现真实 `findAllManaged` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且不返回行。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。本项不改创建/更新/启停/软删除或文件上传。
- 新7unit、工作区全量2378unit/243类与1相关IT首轮全过00:36/04:38:27、00:20/04:37:37；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 code CAT_LIST_AUTH、listed 1，模型0。既有类目容器 IT 7/7 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 品牌列表读后当前授权

- GET `/admin/brands` 原先仅 JWT `catalog:manage`；现真实 `findAllManaged` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且不返回行。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。本项不改创建/更新/启停/软删除或类目/文件上传。
- 新7unit、工作区全量2371unit/242类与1相关IT首轮全过00:36/04:33:49、00:20/04:32:58；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 code BRAND_LIST_AUTH、listed 1，模型0。既有品牌容器 IT 10/10 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目属性列表读后当前授权

- GET `/admin/categories/{categoryId}/attributes` 原先仅 JWT `catalog:manage`；现 ID 先规范化，真实查找后再核同 actor 当前 DB 权限。撤权403/身份改变403 且不返回行。缺失类目撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。本项不改创建/属性字典/文件上传。
- 新7unit、工作区全量2364unit/241类与1相关IT次轮全过00:34/04:29:22、00:20/04:28:31；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法ID 400保持；终态 categoryId 997671001、attributeId 997671004，模型0。既有类目属性容器 IT 6/6 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-attribute-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 属性列表读后当前授权

- GET `/admin/attributes` 原先仅 JWT `catalog:manage`；现真实 `findAllManaged` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且不返回行。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。本项不改创建/类目属性/文件上传。
- 新7unit、工作区全量2357unit/240类与1相关IT首轮全过00:38/04:24:19、00:20/04:23:24；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503保持；终态 code ATTR_LIST_AUTH、listed 1，模型0。既有属性容器 IT 6/6 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见attribute-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目属性创建写后当前授权

- POST `/admin/categories/{categoryId}/attributes` 原先仅 JWT `catalog:manage`；现 ID 与排序先规范化，真实 `insertBinding` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失类目/属性撤权时 403 非 404。绑定冲突撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改列表/属性字典/文件上传。
- 新7unit、工作区全量2350unit/239类与1相关IT首轮全过00:35/04:19:52、00:20/04:19:00；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 categoryId 997651001、attributeId 997651004，模型0。既有类目属性容器 IT 6/6 同步通过。
- 6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-attribute-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 属性创建写后当前授权

- POST `/admin/attributes` 原先仅 JWT `catalog:manage`；现编码、名称、值类型、单位与选项先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。编码冲突撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改列表/类目属性/文件上传。
- 新7unit、工作区全量2343unit/238类与1相关IT首轮全过00:37/04:14:52、00:21/04:13:47；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 attributeId 2116987076432162817、code ATTR_CREATE_AUTH、enabled true，模型0。既有属性容器 IT 6/6 同步通过。
- 6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见attribute-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体删除写后当前授权

- DELETE `/admin/products/{productId}/media/{fileId}` 原先仅 JWT `catalog:manage`；现版本先规范化，真实 `delete` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法版本 400 不访问仓储。缺失商品/关联撤权时 403 非 404。在售商品撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/替换。
- 新7unit、工作区全量2336unit/237类与1相关IT首轮全过00:36/04:08:36、00:22/04:07:38；新行程11HTTP=2登录+9应用。写后独立撤权403且关联仍存活，恢复后204且文件对象仍在；匿名401、错误角色403、暖JWT 403、池满503、非法版本 400保持；终态 productId 997631001、fileId 997631004、deleted true，模型0。既有媒体容器 IT 5/5 同步通过。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体替换写后当前授权

- PUT `/admin/products/{productId}/media/{fileId}` 原先仅 JWT `catalog:manage`；现媒体类型、主图约束、排序与说明先规范化，真实 `update` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失商品/关联/文件撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/删除。
- 新7unit、工作区全量2329unit/237类与1相关IT首轮全过00:35/04:04:48、00:20/04:03:55；新行程11HTTP=2登录+9应用。写后独立撤权403且说明仍为原值，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997621001、fileId 997621004、altText Replaced alt，模型0。既有媒体容器 IT 5/5 同步通过。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-replace-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品媒体创建写后当前授权

- POST `/admin/products/{productId}/media` 原先仅 JWT `catalog:manage`；现媒体类型、主图约束、排序与说明先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失商品/文件撤权时 403 非 404。已关联撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改替换/删除。
- 新7unit、工作区全量2322unit/237类与1相关IT首轮全过00:38/04:01:16、00:20/04:00:18；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997611001、fileId 997611004，模型0。既有媒体容器 IT 5/5 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-media-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE SKU 软删除写后当前授权

- DELETE `/admin/products/{productId}/skus/{skuId}` 原先仅 JWT `catalog:manage`；现版本先规范化，真实 `softDelete` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法版本 400 不访问仓储。缺失商品/SKU 撤权时 403 非 404。仍启用或仍有订单引用撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/替换或媒体写。
- 新7unit、工作区全量2315unit/236类与1相关IT首轮全过00:57/03:55:31、00:31/03:54:10；新行程11HTTP=2登录+9应用。写后独立撤权403且行仍存活，恢复后204；匿名401、错误角色403、暖JWT 403、池满503、非法版本 400保持；终态 productId 997601001、skuId 997601002、deleted true，模型0。既有 SKU 容器 IT 6/6 同步通过。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-sku-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE SKU 替换写后当前授权

- PUT `/admin/products/{productId}/skus/{skuId}` 原先仅 JWT `catalog:manage`；现编码、条码、价格、重量与排序先规范化，真实 `update` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失商品/SKU 撤权时 403 非 404。编码冲突撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/删除或媒体写。
- 新7unit、工作区全量2308unit/236类与1相关IT首轮全过00:71/03:50:28、00:21/03:48:17；新行程11HTTP=2登录+9应用。写后独立撤权403且编码仍为原值，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997591001、skuId 997591002、skuCode SKU_REPLACE_AUTH，模型0。既有 SKU 容器 IT 6/6 同步通过。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-sku-replace-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE SKU 创建写后当前授权

- POST `/admin/products/{productId}/skus` 原先仅 JWT `catalog:manage`；现编码、条码、价格、重量与排序先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失商品撤权时 403 非 404。编码冲突撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改替换/删除或媒体写。
- 新7unit、工作区全量2301unit/236类与1相关IT首轮全过00:35/03:12:09、00:21/03:10:48；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997581001、skuCode SKU_CREATE_AUTH，模型0。既有 SKU 容器 IT 6/6 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-sku-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品创建编号冲突当前授权

- POST `/admin/products` 编号已存在或插入撞键原先直接 409；现冲突后再核同 actor 当前 DB `catalog:manage`。撤权403 非 409 且不插入，仍授权的冲突 409。本项不改 SKU/媒体写。
- 新7unit、工作区全量2294unit/235类与1相关IT首轮全过00:34/02:58:26、00:21/02:57:45；新行程11HTTP=2登录+9应用。冲突后独立撤权403且计数仍1，恢复后快照409；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997571001、productNo PRODUCT-DUP-AUTH，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-create-duplicate-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 商品写后缺失详情当前授权

- POST `/admin/products` 与 PATCH `/admin/products/{productId}` 写入后 `requireDetail` 空结果原先直接 404；现空详情后再核同 actor 当前 DB `catalog:manage`。撤权403 非 404 且同事务回滚，仍授权的缺失 404。查找失败 503。本项不改 SKU/媒体详情或编码冲突窗口。
- 新7unit、工作区全量2287unit/235类与1相关IT首轮全过00:34/02:53:07、00:20/02:52:20；新行程11HTTP=2登录+9应用。缺失详情后独立撤权403且计数仍0，恢复后快照201 DRAFT；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 2116966588574113793 DRAFT，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-write-missing-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目软删除写后最终授权

- DELETE `/admin/categories/{categoryId}` 原先仅 JWT `catalog:manage`；现版本先规范化，真实 `softDelete` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法版本 400 不访问仓储。缺失类目撤权时 403 非 404。仍启用或仍有子类目/商品引用撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/更新/启停。
- 新7unit、工作区全量2280unit/235类与1相关IT首轮全过00:34/02:47:48、00:20/02:46:57；新行程11HTTP=2登录+9应用。写后独立撤权403且行仍存活，恢复后204；匿名401、错误角色403、暖JWT 403、池满503、非法版本 400保持；终态 categoryId 997551001、deleted true、version 2，模型0。既有类目容器 IT 7/7 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目启停写后最终授权

- PATCH `/admin/categories/{categoryId}/status` 原先仅 JWT `catalog:manage`；现版本先规范化，真实 `updateStatus` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失类目撤权时 403 非 404。仍有启用子孙撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。启停不是删除授权。本项不改创建/更新/软删除。
- 新7unit、工作区全量2273unit/235类与1相关IT首轮全过00:35/02:43:34、00:20/02:42:43；新行程11HTTP=2登录+9应用。写后独立撤权403且状态仍为ENABLED，恢复后快照200 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 categoryId 997541001、enabled false、version 2，模型0。既有类目容器 IT 7/7 同步通过。
- 6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-status-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目创建写后最终授权

- POST `/admin/categories` 原先仅 JWT `catalog:manage`；现编码与文案先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失父类目撤权时 403 非 404。编码冲突撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。创建不是删除/启停授权。本项不改更新/启停/软删除。
- 新7unit、工作区全量2266unit/235类与1相关IT首轮全过00:42/02:38:22、00:20/02:37:00；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 categoryId 2116962727746666498、code CAT_CREATE_AUTH、enabled false，模型0。既有类目容器 IT 7/7 同步通过。
- 6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 类目更新写后最终授权

- PATCH `/admin/categories/{categoryId}` 原先仅 JWT `catalog:manage`；现指定字段先规范化，真实 `update` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失类目/父类目撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。更新不是删除/启停授权。本项不改创建/启停/软删除。
- 新7unit、工作区全量2259unit/235类与1相关IT首轮全过00:33/02:32:32、00:20/02:31:54；新行程11HTTP=2登录+9应用。写后独立撤权403且名称仍为原值，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 categoryId 997521001、name Updated category、version 2，模型0。既有类目容器 IT 7/7 同步通过。
- 7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见category-update-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 品牌软删除写后最终授权

- DELETE `/admin/brands/{brandId}` 原先仅 JWT `catalog:manage`；现版本先规范化，真实 `softDelete` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失品牌撤权时 403 非 404。仍启用或仍有商品引用撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。本项不改创建/更新/启停。
- 新7unit、工作区全量2252unit/234类与1相关IT首轮全过00:34/02:23:50、00:20/02:23:09；新行程11HTTP=2登录+9应用。写后独立撤权403且行仍存活，恢复后204；匿名401、错误角色403、暖JWT 403、池满503、非法版本 400保持；终态 brandId 997511001、deleted true、version 2，模型0。既有品牌容器 IT 10/10 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-delete-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 品牌启停写后最终授权

- PATCH `/admin/brands/{brandId}/status` 原先仅 JWT `catalog:manage`；现版本先规范化，真实 `updateStatus` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失品牌撤权时 403 非 404。在售占用撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。启停不是删除授权。本项不改创建/更新/软删除。
- 新7unit、工作区全量2245unit/234类与1相关IT首轮全过00:34/02:19:57、00:20/02:19:19；新行程11HTTP=2登录+9应用。写后独立撤权403且状态仍为ENABLED，恢复后快照200 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 brandId 997501001、enabled false、version 2，模型0。既有品牌容器 IT 10/10 同步通过。
- 6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-status-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 品牌创建写后最终授权

- POST `/admin/brands` 原先仅 JWT `catalog:manage`；现编码与文案先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。编码冲突撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。创建不是删除/启停授权。本项不改更新/启停用/软删除。
- 新7unit、工作区全量2238unit/234类与1相关IT首轮全过00:34/02:16:10、00:20/02:15:31；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 brandId 2116957264380506113、code BRAND_CREATE_AUTH、enabled false，模型0。既有品牌容器 IT 10/10 同步通过。
- 6自有Java3生产3测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 品牌更新写后最终授权

- PATCH `/admin/brands/{brandId}` 原先仅 JWT `catalog:manage`；现指定字段先规范化，真实 `update` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失品牌撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。更新不是删除/启停授权。本项不改创建/启停用/软删除。
- 新7unit、工作区全量2231unit/234类与1相关IT首轮全过00:36/02:10:54、00:20/02:08:57；新行程11HTTP=2登录+9应用。写后独立撤权403且名称仍为原值，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 brandId 997481001、name Updated brand、version 2，模型0。既有品牌容器 IT 10/10 同步通过。
- 7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见brand-update-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 知识动作回执缺失查找当前授权

- POST `/admin/knowledge/versions/{versionId}/{operation}/result` 原先先查当前 `knowledge:manage`，缺失 `observe` 直接 404；现真实查找后再核同 actor 当前 DB 权限。撤权403/身份改变403，非法字段 400 不访问仓储。缺失版本撤权时 403 非 404。仍授权的缺失版本 404。NEVER 事务。本项不改发布/停用执行。
- 新7unit、工作区全量2196unit/232类与1相关IT首轮全过00:34/00:37:14、00:20/00:28:49；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 versionId 997431200、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-action-receipt-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-02 BE 索引清理工人目标加载当前授权

- 工人 `loadTargetForActor` 原先先查当前 `maintenance:manage` 再校验目标 id，缺失 `find` 直接 404；现 id 先规范化，真实查找后再核同 actor 当前 DB 权限。撤权403/身份改变403，非法 id 400 不访问仓储。缺失任务撤权时 403 非 404。找到后撤权 403 且不返回快照。仍授权的缺失任务 404。独立 READ_COMMITTED/5 秒。本项不改 HTTP `load`/`loadTarget`。
- 新7unit、工作区全量2189unit/232类与1相关IT次轮全过00:36/00:24:33、00:16/00:06:57；新行程11次=2登录+9应用。缺失查找后独立撤权403，恢复后404；匿名401、错误角色403、暖JWT 403、池满503、非法目标 400保持；终态 sourceJobId 997421000、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-worker-target-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识停用缺失查找当前授权

- POST `/admin/knowledge/versions/{versionId}/disable` 原先先查当前 `knowledge:manage`，缺失 `findPublication` 直接 404；现真实查找后再核同 actor 当前 DB 权限。撤权403/身份改变403，非法字段 400 不访问仓储。缺失版本撤权时 403 非 404。找到后撤权 403 且不写入。仍授权的缺失版本 404。NEVER 事务。本项不改发布/回滚。
- 新7unit、工作区全量2182unit/232类与1相关IT首轮全过00:23/23:58:49、00:16/23:58:19；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 versionId 997411200、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-disable-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识发布缺失查找当前授权

- POST `/admin/knowledge/versions/{versionId}/publish` 原先先查当前 `knowledge:manage`，缺失 `findPublication` 直接 404；现真实查找后再核同 actor 当前 DB 权限。撤权403/身份改变403，非法字段 400 不访问仓储。缺失版本撤权时 403 非 404。找到后撤权 403 且不调 ES。仍授权的缺失版本 404。NEVER 事务。本项不改停用路径。
- 新7unit、工作区全量2175unit/232类与1相关IT次轮全过00:28/23:53:36、00:16/23:53:03；新行程11HTTP=2登录+9应用。缺失查找后独立撤权403，恢复后快照404；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 versionId 997401200、authorizedMissing NOT_FOUND，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-publication-missing-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识来源状态写后最终授权

- PATCH `/admin/knowledge/sources/{sourceId}/status` 原先先查当前 `knowledge:manage` 再解析状态；现 status/version 先规范化，真实 `updateStatus` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失来源撤权时 403 非 404。同状态撤权时 403 非 409。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。状态流转不是删除/发布授权。本项不改创建/元数据/商品绑定。
- 新7unit、工作区全量2168unit/232类与1相关IT首轮全过00:24/23:47:07、00:16/23:46:27；新行程11HTTP=2登录+9应用。写后独立撤权403且状态仍为ENABLED，恢复后快照200 DISABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 sourceId 997391100、status DISABLED、version 1，模型0。既有来源容器 IT 17/17 同步通过。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-status-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识来源商品绑定写后最终授权

- PUT `/admin/knowledge/sources/{sourceId}/product` 原先先查当前 `knowledge:manage` 再解析 productId；现 productId/version 先规范化，真实 `updateProduct` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失来源/商品撤权时 403 非 404。已收版本撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。商品绑定不是删除/发布授权。本项不改创建/元数据/状态。
- 新7unit、工作区全量2161unit/232类与1相关IT首轮全过00:23/23:43:19、00:16/23:42:40；新行程11HTTP=2登录+9应用。写后独立撤权403且 productId 仍为空，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 sourceId 997381100、productId 997381001、version 1，模型0。既有来源容器 IT 17/17 同步通过。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-product-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对知识来源状态写或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识来源元数据更新写后最终授权

- PATCH `/admin/knowledge/sources/{sourceId}` 原先先查当前 `knowledge:manage` 再解析字段；现类型/标题先规范化，真实 `updateMetadata` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失来源撤权时 403 非 404。已收版本撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。元数据更新不是删除/发布授权。本项不改创建/商品绑定/状态。
- 新7unit、工作区全量2154unit/232类与1相关IT首轮全过00:23/23:40:11、00:16/23:39:28；新行程11HTTP=2登录+9应用。写后独立撤权403且标题仍为原值，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 sourceId 997371100、title Updated knowledge source、version 1，模型0。既有来源容器 IT 17/17 同步通过。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-metadata-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对知识来源商品绑定/状态写或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识来源创建写后最终授权

- POST `/admin/knowledge/sources` 原先先查当前 `knowledge:manage` 再解析字段；现编号/类型/标题先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失商品撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。创建不是删除/发布授权。本项不改更新/状态。
- 新7unit、工作区全量2147unit/232类与1相关IT首轮全过00:23/23:36:32、00:16/23:35:51；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201 ENABLED；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 sourceId 2116917131056848898 ENABLED，模型0。既有来源容器 IT 17/17 同步通过。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对知识来源更新写或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品状态写后最终授权

- PATCH `/admin/products/{productId}/status` 原先仅 JWT `catalog:manage`；现目标状态先规范化，真实 `updateStatus` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法状态 400 不访问仓储。缺失商品/详情撤权时 403 非 404。上架未就绪撤权时 403 非 422。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。出站失败 503。状态流转不是删除授权。本项不改创建/更新字段。
- 新7unit、工作区全量2140unit/232类与1相关IT首轮全过00:24/23:26:14、00:16/23:25:35；新行程11HTTP=2登录+9应用。写后独立撤权403且状态仍为DRAFT，恢复后快照200 PENDING_REVIEW；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997351001、status PENDING_REVIEW、mysqlVersion 3，模型0。既有状态容器 IT 6/6 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-status-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品更新写后最终授权

- PATCH `/admin/products/{productId}` 原先仅 JWT `catalog:manage`；现指定字段先规范化，真实 `update` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失商品/类目/品牌撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。更新不是删除/上架授权。本项不改状态流转。
- 新7unit、工作区全量2133unit/231类与1相关IT次轮全过00:26/23:21:06、00:17/23:20:35；新行程11HTTP=2登录+9应用。写后独立撤权403且标题仍为原值，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 997341001、title Updated product、mysqlVersion 3，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-update-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品状态写或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品创建写后最终授权

- POST `/admin/products` 原先仅 JWT `catalog:manage`；现编号与文案先规范化，真实 `insert` 后再核同 actor 当前 DB 权限。撤权403/身份改变403 且同事务回滚，非法字段 400 不访问仓储。缺失类目/品牌撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。创建不是删除/上架授权。本项不改更新。
- 新7unit、工作区全量2126unit/231类与1相关IT首轮全过00:31/23:16:39、00:17/23:16:02；新行程11HTTP=2登录+9应用。写后独立撤权403且计数仍0，恢复后快照201 DRAFT；匿名401、错误角色403、暖JWT 403、池满503、非法请求体 400保持；终态 productId 2116912138857824258 DRAFT，模型0。既有商品写容器 IT 同步通过。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品更新写或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品管理列表过滤先解析与读后最终授权

- GET `/admin/products` 原先仅 JWT `catalog:manage`；现过滤先规范化，真实 `findPage` 后再核同 actor 当前 DB 权限。撤权403/身份改变403，非法过滤 400 不访问仓储。详情缺失撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。列表不是删除授权。
- 新8unit、工作区全量2119unit/231类与1相关IT首轮全过00:26/23:07:00、00:17/23:05:46；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 total 1，模型0。既有列表/详情容器 IT 同步通过。
- 8自有Java4生产4测/当前33/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-list-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识块预览过滤先解析与读后最终授权

- GET `/admin/knowledge/versions/{versionId}/chunks/preview` 原先先查当前 `knowledge:manage` 再解析 versionId/page/size；现路径与分页先规范化，真实 `parseVersion` 后再核同 actor 当前权限。撤权403/身份改变403，非法过滤 400 不访问仓储。缺失文档撤权时 403 非解析失败。NEVER 事务、不持久化、不调 ES。预览不是删除/发布授权。
- 新7unit、工作区全量2111unit/230类与1相关IT首轮全过00:25/23:00:48、00:17/23:00:16；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 total 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-chunk-preview-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识来源列表过滤先解析与读后最终授权

- GET `/admin/knowledge/sources` 原先先查当前 `knowledge:manage` 再解析 productId/status/page/size；现过滤先规范化，真实 `findPage` 后再核同 actor 当前权限。撤权403/身份改变403，非法过滤 400 不访问仓储。详情 sourceId 先解析；缺失来源撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。列表不是删除授权。
- 新7unit、工作区全量2104unit/230类与1相关IT首轮全过00:26/22:57:02、00:17/22:56:30；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 total 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-source-list-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识版本列表过滤先解析与读后最终授权

- GET `/admin/knowledge/versions` 原先先查当前 `knowledge:manage` 再解析 sourceId/status/page/size；现过滤先规范化，真实 `findPage` 后再核同 actor 当前权限。撤权403/身份改变403，非法过滤 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。列表不是删除授权。
- 新7unit、工作区全量2097unit/230类与1相关IT首轮全过00:27/22:52:20、00:16/22:51:45；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 total 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-version-list-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品索引任务列表过滤先解析与读后最终授权

- GET `/admin/catalog/index-jobs` 原先先查当前 `catalog:manage` 与 `index-job:manage` 再解析 productId/jobType/status/stage/page/size；现过滤先规范化，真实 `findPage` 后再核同 actor 当前权限。撤权403/身份改变403，非法过滤 400 不访问仓储。详情/重试 jobId 先解析；缺失任务撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。列表不是删除授权。
- 新7unit、工作区全量2090unit/230类与1相关IT首轮全过00:31/22:48:11、00:17/22:47:35；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 total 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-index-job-list-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 知识索引任务列表过滤先解析与读后最终授权

- GET `/admin/knowledge/jobs` 原先先查当前 `knowledge:manage` 再解析 versionId/status/stage/page/size；现过滤先规范化，真实 `findPage` 后再核同 actor 当前权限。撤权403/身份改变403，非法过滤 400 不访问仓储。详情/重试 jobId 先解析；缺失任务撤权时 403 非 404。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。列表不是删除授权。
- 新7unit、工作区全量2083unit/230类与1相关IT首轮全过00:28/22:45:18、00:18/22:44:45；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 total 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-index-job-list-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 平台告警列表过滤先解析与读后最终授权

- GET `/admin/platform/alerts` 原先先查当前 `alert:manage` 再解析 status/severity/component/limit；现过滤先规范化，真实 `find` 后再核同 actor 当前权限。撤权403/身份改变403，非法过滤 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读短事务。确认/关闭缺失告警撤权时 403 非 404。列表不是删除授权。
- 新7unit、工作区全量2076unit/230类与1相关IT首轮全过00:28/22:41:51、00:17/22:41:12；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 alertId 997261001，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见alert-list-filter-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品索引诊断读后最终授权

- GET `/admin/catalog/products/{productId}/index-diagnostic` 原仅 JWT `catalog:manage` 与 `index-job:manage` 及 SQL 读前核权；现路径先校验，真实商品/投影/路由后再核同 actor 当前权限。撤权403/身份改变403，缺失商品撤权时 403 非 404，最终授权依赖失败 503，不返回诊断。非法额外查询 400。独立 REQUIRES_NEW/REPEATABLE_READ/5 秒只读短事务。诊断不是删除/重建授权。
- 新7unit、工作区全量2069unit/230类与1相关IT首轮全过00:27/22:35:08、00:17/22:34:32；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 productId 997251001，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-index-diagnostic-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 索引清理对账预览读后最终授权

- GET `/admin/catalog/index-cleanups/{taskId}/reconciliation-preview` 原仅 JWT `maintenance:manage` 及详情读后核权后直接观察索引；现路径先校验，真实 `detail`/`inspect` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回观察。非法额外查询 400。预览不是删除授权。
- 新7unit、工作区全量2062unit/230类与1相关IT首轮全过00:28/22:30:57、00:17/22:30:26；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200 INDEX_ABSENT；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 taskId 997241001，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-reconciliation-preview-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 索引清理候选预览读后最终授权

- GET `/admin/catalog/index-cleanup-candidates` 原仅 JWT `maintenance:manage` 且 SQL 快照先授权再校验分页；现筛选先校验，真实 `list`/`collect` 后再核同 actor 当前权限。撤权403/身份改变403，缺失目标撤权时 403 非 404，最终授权依赖失败 503，不返回页。非法额外查询 400。独立 REQUIRES_NEW/REPEATABLE_READ/5 秒只读短事务。预览不是删除授权。
- 新7unit、工作区全量2055unit/230类与1相关IT首轮全过00:26/22:25:29、00:16/22:24:59；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 items 0，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-preview-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 索引清理对账写后最终授权

- POST `/admin/catalog/index-cleanups/{taskId}/reconcile` 原仅 JWT `maintenance:manage` 后直接把 REVIEW_REQUIRED/CANCELLED 标为 COMPLETED；现真实 `complete`/`audit` 或 COMPLETED 幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，缺失任务撤权时 403 非 404，最终授权依赖失败 503，不返回 COMPLETED。路径与请求体先校验，非法额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。`reconciliationReplay` 同步读后复核。本项不发送 DELETE。
- 新7unit、工作区全量2048unit/230类与1相关IT首轮全过00:27/22:21:20、00:17/22:20:49；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后快照200 COMPLETED/ABSENT_CONFIRMED；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 taskId 997221001、sourceJobId 997221000 COMPLETED，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-reconcile-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理快照解析或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 索引清理恢复写后最终授权

- POST `/admin/catalog/index-cleanups/{taskId}/resume` 原仅 JWT `maintenance:manage` 后直接把 REVIEW_REQUIRED/CANCELLED 写回 PENDING；现真实 `resume`/`audit` 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，缺失任务撤权时 403 非 404，最终授权依赖失败 503，不返回 PENDING。路径与请求体先校验，非法额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。
- 新7unit、工作区全量2041unit/230类与1相关IT首轮全过00:25/22:16:34、00:17/22:16:03；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 REVIEW_REQUIRED，恢复后快照202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 taskId 997211001、sourceJobId 997211000 PENDING，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-resume-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理对账/快照解析或其它已放行独立窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 索引清理受理写后最终授权

- POST `/admin/catalog/index-cleanups` 原仅 JWT `maintenance:manage` 后直接插入清理任务；现真实 `insert`/`audit` 或幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 PENDING。路径与请求体先校验，非法额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。`replay` 同步读后复核。
- 新7unit、工作区全量2034unit/230类与1相关IT次轮全过00:28/22:13:27、00:18/22:12:52；新行程11HTTP=2登录+9应用。写后独立撤权403且任务计数仍 0，恢复后快照202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 sourceJobId 997201000 PENDING，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-request-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理恢复写剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 单品修复受理写后最终授权

- POST `/admin/catalog/products/{productId}/index-repairs` 原仅 JWT `catalog:manage` 与 `index-job:manage` 后直接插入修复任务；现真实 `insert`/`configureRepair`/`bind`/`audit` 或幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 PENDING。路径与请求体先校验，非法 productId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。缺失商品撤权时 403 非 404。平台管理员受理同步写后复核。
- 新7unit、工作区全量2027unit/230类与1相关IT首轮全过00:26/22:07:07、00:17/22:06:34；新行程11HTTP=2登录+9应用。写后独立撤权403且修复任务计数仍 0，恢复后快照202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 productId 997191001 PENDING，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-request-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写/恢复剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 单品修复预览读后最终授权

- GET `/admin/catalog/products/{productId}/index-repairs/preview` 原仅 JWT `catalog:manage` 与 `index-job:manage` 后直接读已发布代数与目录快照；现真实 `publishedGeneration`/`snapshot`/`projectionCounts` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回预览。路径先校验，非法 productId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒短事务。缺失商品撤权时 403 非 404。平台管理员预览同步读后复核。
- 新7unit、工作区全量2020unit/230类与1相关IT首轮全过00:27/22:03:26、00:17/22:02:52；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 productId 997181001，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-preview-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写/恢复或单品修复受理写剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 单品修复发布写后最终授权

- POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/publish` 原仅 JWT `catalog:manage` 与 `index-job:manage` 后直接开始发布；现真实 `beginPublication`/`audit` 或幂等 replay/重授权后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 PUBLISHING。路径与请求体先校验，非法 productId/jobId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量2013unit/230类与1相关IT次轮全过00:26/21:58:24、00:17/21:57:51；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 READY，恢复后快照202 PUBLISHING；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobId 997171001，productId 997171002 PUBLISHING，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-publish-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写/恢复或单品修复预览/受理写剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 单品修复取消写后最终授权

- POST `/admin/catalog/products/{productId}/index-repairs/{jobId}/cancel` 原仅 JWT `catalog:manage` 与 `index-job:manage` 后直接终止任务；现真实 `terminate`/`audit` 或 CANCELLED 幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 CANCELLED。路径与请求体先校验，非法 productId/jobId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量2006unit/230类与1相关IT首轮全过00:27/21:52:44、00:16/21:52:12；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 PENDING，恢复后快照200 CANCELLED；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobId 997161001，productId 997161002 CANCELLED，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-cancel-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写/恢复或单品修复预览/受理写/发布剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品索引清理任务取消写后最终授权

- POST `/admin/catalog/index-cleanups/{taskId}/cancel` 原仅 JWT `maintenance:manage` 后直接终止任务；现真实 `cancel`/`audit` 或 CANCELLED 幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 CANCELLED。路径与请求体先校验，非法 taskId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量1999unit/230类与1相关IT首轮全过00:28/21:47:57、00:19/21:47:25；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 PENDING，恢复后快照200 CANCELLED；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 taskId 997151001 CANCELLED，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-cancel-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写/恢复或单品修复预览/写后剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 单品修复详情读后最终授权

- GET `/admin/catalog/products/{productId}/index-repairs/{jobId}` 原仅 JWT `catalog:manage` 与 `index-job:manage` 后直接返回命名空间绑定修复任务；现真实 `find` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回详情。路径与 query 先校验，非法 productId/jobId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量1992unit/230类与1相关IT首轮全过00:25/21:42:10、00:16/21:41:40；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobId 997141001，productId 997141002，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写或单品修复预览/写后剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 单品修复列表读后最终授权

- GET `/admin/catalog/products/{productId}/index-repairs` 原仅 JWT `catalog:manage` 与 `index-job:manage` 后直接返回商品绑定历史页；现真实 `listRepairs` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回页。路径与筛选先校验，非法 productId/cursor/limit 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。
- 新7unit、工作区全量1985unit/230类与1相关IT首轮全过00:25/21:38:18、00:17/21:37:49；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 items 0，productId 997131001，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-repair-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写或单品修复预览/详情/写后剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品索引清理任务详情读后最终授权

- GET `/admin/catalog/index-cleanups/{taskId}` 原仅 JWT `maintenance:manage` 后直接返回任务；现真实 `find` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回详情。路径与 query 先校验，非法 taskId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量1978unit/230类与1相关IT首轮全过00:23/21:33:14、00:16/21:32:47；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 taskId 997121001，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理受理写或单品修复剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品索引清理任务列表读后最终授权

- GET `/admin/catalog/index-cleanups` 原仅 JWT `maintenance:manage` 后直接返回任务页；现真实 `list` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回页。筛选先校验，非法 cursor/limit 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。
- 新7unit、工作区全量1971unit/230类与1相关IT首轮全过00:25/21:29:53、00:16/21:28:34；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 items 0，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-cleanup-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理详情/受理写或单品修复剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品重建发布写后最终授权

- POST `/admin/catalog/index-rebuilds/{id}/publish` 原仅 JWT `maintenance:manage` 后直接开始发布；现真实 `beginPublication`/`audit` 或幂等 replay/重授权后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 PUBLISHING。路径与请求体先校验，非法 jobId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量1964unit/230类与1相关IT首轮全过00:24/21:22:23、00:16/21:21:55；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 READY，恢复后快照202 PUBLISHING；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobId 997101001 PUBLISHING，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-publish-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理/单品修复剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品重建取消写后最终授权

- POST `/admin/catalog/index-rebuilds/{id}/cancel` 原仅 JWT `maintenance:manage` 后直接终止任务；现真实 `terminate`/`audit` 或 CANCELLED 幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 CANCELLED。路径与请求体先校验，非法 jobId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量1957unit/230类与1相关IT首轮全过00:25/21:17:48、00:16/21:17:17；新行程11HTTP=2登录+9应用。写后独立撤权403且任务仍 PENDING，恢复后快照200 CANCELLED；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobId 997091001 CANCELLED，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-cancel-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品重建发布写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品重建受理写后最终授权

- POST `/admin/catalog/index-rebuilds` 原仅 JWT `maintenance:manage` 后直接插入任务；现真实 `insert`/`bind`/`audit` 或幂等 replay 后再核同 actor 当前权限。撤权403/身份改变403 且同事务回滚，最终授权依赖失败 503，不返回 PENDING。请求体先校验，非法 JSON 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/10 秒短事务。
- 新7unit、工作区全量1950unit/230类与1相关IT首轮全过00:24/21:14:19、00:16/21:13:50；新行程11HTTP=2登录+9应用。写后独立撤权403且任务回滚0，恢复后快照202 PENDING；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobCount 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-request-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品重建取消/发布写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品重建详情读后最终授权

- GET `/admin/catalog/index-rebuilds/{id}` 原仅 JWT `maintenance:manage` 后直接返回任务；现真实 `find` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回详情。路径与 query 先校验，非法 jobId 或额外查询 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。缺失任务撤权时 403 非 404。
- 新7unit、工作区全量1943unit/230类与1相关IT首轮全过00:25/21:08:54、00:16/21:07:45；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 jobId 997071001，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品重建受理写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品重建列表读后最终授权

- GET `/admin/catalog/index-rebuilds` 原仅 JWT `maintenance:manage` 后直接返回历史页；现真实 `list` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回页。筛选先校验，非法 cursor/limit 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。
- 新7unit、工作区全量1936unit/230类与1相关IT首轮全过00:25/21:03:20、00:16/21:02:49；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 items 0，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品重建详情或受理写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 商品重建预览读后最终授权

- GET `/admin/catalog/index-rebuilds/preview` 原仅 JWT `maintenance:manage` 后直接返回预览；现真实 `projectionCounts` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回预览。筛选先校验，额外 query 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。
- 新7unit、工作区全量1929unit/230类与1相关IT首轮全过00:25/20:57:50、00:16/20:57:18；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态 activeGeneration 1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-rebuild-preview-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品重建列表/详情或受理写后当前授权或清理/修复剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 工作台快捷入口读后最终授权

- GET `/admin/dashboard?view=shortcuts` 原仅 JWT 工作角色与对应权限后直接返回静态入口；现真实 `mayRead` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回入口。筛选先校验，非法查询 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。
- 新7unit、工作区全量1922unit/230类与1相关IT首轮全过00:23/20:51:09、00:16/20:49:28；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态入口 PLATFORM_HEALTH，模型0。
- 5自有Java3生产2测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见dashboard-shortcuts-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品重建/清理/修复剩余当前授权窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 工作台任务读后最终授权

- GET `/admin/dashboard?view=tasks` 原仅 JWT 工作角色与对应权限后直接返回任务页；现真实 `findPage` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回任务。筛选先校验，非法查询 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。非法投影与任务 SQL 失败 503 保持。
- 新7unit、工作区全量1915unit/230类与1相关IT首轮全过00:24/20:45:33、00:16/20:45:03；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态指标 PLATFORM_ALERTS，模型0。
- 8自有Java3生产5测/当前33/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见dashboard-tasks-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对工作台快捷入口当前授权或商品重建剩余窗口；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 工作台计数读后最终授权

- GET `/admin/dashboard` 原仅 JWT 工作角色与对应权限后直接返回计数；现真实 `counts` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回计数。筛选先校验，查询参数 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。计数 SQL 失败 200 UNAVAILABLE 保持。
- 新7unit、工作区全量1908unit/230类与1相关IT首轮全过00:24/20:40:47、00:16/20:40:07；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法查询 400保持；终态指标 PLATFORM_ALERTS，模型0。
- 5自有Java3生产2测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见dashboard-counts-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对工作台快捷入口或任务当前授权；B21 管理 UI 仍为前端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 工作台健康读后最终授权

- GET `/admin/dashboard?view=health` 原仅 JWT 工作角色与 `health:read` 后直接返回投影；现真实 `snapshot` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回投影。筛选先校验，非法 view 400。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。探测失败 200 UNAVAILABLE 保持。
- 新7unit、工作区全量1901unit/230类与1相关IT首轮全过00:24/20:33:47、00:16/20:32:51；新行程11HTTP=2登录+9应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503、非法view 400保持；终态投影 status UNKNOWN，模型0。
- 4自有Java1生产3测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见dashboard-health-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 平台健康读后最终授权

- GET `/admin/platform/health` 原仅 JWT `health:read` 后直接返回快照；现真实 `snapshot`/`taskSnapshot` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回健康。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。Dashboard 健康 JWT 窗口本项不覆盖。
- 新7unit、工作区全量1894unit/230类与1相关IT首轮全过00:24/20:28:37、00:16/20:28:07；新行程10HTTP=2登录+8应用。读后独立撤权403，恢复后快照200；匿名401、错误角色403、暖JWT 403、池满503保持；终态参考队列3，模型0。
- 8自有Java4生产4测/当前33/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见platform-health-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 Dashboard 健康当前授权或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE MCP工具列表读后最终授权

- GET `/admin/mcp/tools` 原仅 JWT `config:manage` 后直接返回注册表；现真实 `findActive` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回工具。筛选先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。
- 新7unit、工作区全量1887unit/229类与1相关IT首轮全过00:24/20:22:42、00:16/20:22:11；新行程11HTTP=2登录+9应用。列表读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、池满503、非法roleCode 400保持；终态参考工具3，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见mcp-tools-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE Prompt激活写后最终授权

- POST `/admin/ai/prompt-versions/{versionId}/activation` 原仅 JWT `config:manage` 后直接激活；现真实 `activate` 后再核同 actor 当前权限。撤权403/身份改变403，激活与审计回滚，最终授权依赖失败 503，不返回 ACTIVE。版本查无也先复核再 404。编号先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。作者自审仍 422。
- 新7unit、工作区全量1880unit/229类与1相关IT首轮全过00:24/20:18:17、00:16/20:17:46；新行程43HTTP=3登录+40应用。激活写后独立撤权403且目标仍DRAFT，版本查无后撤权403而非404，第二管理员恢复后激活200；匿名401、错误角色403、自审422、查无404、非法编号400保持；终态参考模型配置2、模板1、已保留草稿2、已激活2，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见prompt-activate-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE Prompt草稿写后最终授权

- POST `/admin/ai/prompt-templates/{templateCode}/versions` 原仅 JWT `config:manage` 后直接写入 DRAFT；现真实 `createDraft` 后再核同 actor 当前权限。撤权403/身份改变403，草稿与创建审计回滚，最终授权依赖失败 503，不返回 DRAFT。模板查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。激活写本项不覆盖。
- 新7unit、工作区全量1873unit/229类与1相关IT首轮全过00:26/20:13:15、00:51/20:12:40；新行程33HTTP=2登录+31应用。草稿写后独立撤权403且正文残留0，模板查无后撤权403而非404，恢复后草稿200；匿名401、错误角色403、查无404、非法正文400保持；终态参考模型配置2、模板1、已保留草稿2，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见prompt-draft-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 Prompt 激活写后授权或 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE Prompt版本列表读后最终授权

- GET `/admin/ai/prompt-templates/{templateCode}/versions` 原仅 JWT `config:manage` 后直接返回版本正文；现真实 `findVersions` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回版本。编号与筛选先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。草稿/激活写本项不覆盖。
- 新7unit、工作区全量1866unit/229类与1相关IT首轮全过00:42/18:57:57、00:19/18:57:07；新行程25HTTP=2登录+23应用。版本读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、非法status 400保持；终态参考模型配置2、模板1、版本1，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见prompt-versions-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 Prompt 草稿/激活写后授权或 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE Prompt模板列表读后最终授权

- GET `/admin/ai/prompt-templates` 原仅 JWT `config:manage` 后直接返回模板；现真实 `findTemplates` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回模板。筛选先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。版本 GET 与草稿/激活写本项不覆盖。
- 新7unit、工作区全量1859unit/229类与1相关IT首轮全过00:31/18:54:19、00:19/18:53:40；新行程18HTTP=2登录+16应用。模板读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、非法status 400保持；终态参考模型配置2、模板1，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见prompt-templates-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 Prompt 版本读后授权或 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE Prompt模型列表读后最终授权

- GET `/admin/ai/models` 原仅 JWT `config:manage` 后直接返回模型配置；现真实 `findModelProfiles` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回配置。筛选先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒只读。模板/版本 GET 与草稿/激活写本项不覆盖。
- 新7unit、工作区全量1852unit/229类与1相关IT首轮全过15:46/18:49:40、00:19/18:50:40；新行程11HTTP=2登录+9应用。列表读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、池满503、非法capability 400保持；终态参考模型配置2，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见prompt-models-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对 Prompt 模板/版本读后授权或 MCP 工具 GET 或 Admin 健康或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ审批写后最终授权

- POST `/admin/cs/faqs/{faqId}/versions/{versionId}/approve` 原仅 JWT `faq:manage` 后直接入队审批；现真实 `approveAndEnqueue` 后再核同 actor 当前权限。撤权403/身份改变403，审批标记、知识版本、索引作业与审批审计回滚，最终授权依赖失败 503，不返回已审详情。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。作者自审冲突保持。
- 新7unit、工作区全量1845unit/229类与1相关IT首轮全过00:24/18:01:41、00:17/18:02:10；新行程61HTTP=3登录+58应用。审批写后独立撤权403且审批人为空，FAQ查无后撤权403而非404，恢复后审批202；匿名401、错误角色403、自审409、查无404、非法编号400保持；终态合成FAQ3、已审版本2，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-approve-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ提交写后最终授权

- POST `/admin/cs/faqs/{faqId}/versions/{versionId}/submit` 原仅 JWT `faq:manage` 后直接把 DRAFT 改为 PENDING_REVIEW；现真实 `submit` 后再核同 actor 当前权限。撤权403/身份改变403，状态改写、FAQ 版本号与提交审计回滚，最终授权依赖失败 503，不返回待审。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。审批本项不覆盖。
- 新7unit、工作区全量1838unit/229类与1相关IT首轮全过00:24/17:55:21、00:16/17:55:48；新行程51HTTP=2登录+49应用。提交写后独立撤权403且版本仍为DRAFT，FAQ查无后撤权403而非404，恢复后提交200；匿名401、错误角色403、查无404、非法编号400保持；终态合成FAQ3、待审版本2，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-submit-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ草稿更新写后最终授权

- PUT `/admin/cs/faqs/{faqId}/versions/{versionId}` 原仅 JWT `faq:manage` 后直接改写 DRAFT；现真实 `updateDraft` 后再核同 actor 当前权限。撤权403/身份改变403，问答改写、FAQ 版本号与更新审计回滚，最终授权依赖失败 503，不返回已改草稿。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。提交/审批本项不覆盖。
- 新7unit、工作区全量1831unit/229类与1相关IT首轮全过00:24/17:36:36、00:16/17:37:00；新行程43HTTP=2登录+41应用。更新写后独立撤权403且问题残留0，FAQ查无后撤权403而非404，恢复后更新200；匿名401、错误角色403、查无404、非法编号400保持；终态合成FAQ3、草稿版本2，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-update-draft-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ草稿写后最终授权

- POST `/admin/cs/faqs/{faqId}/versions` 原仅 JWT `faq:manage` 后直接写入 DRAFT 新版；现真实 `createDraftVersion` 后再核同 actor 当前权限。撤权403/身份改变403，新版、FAQ 版本号与草稿审计回滚，最终授权依赖失败 503，不返回新草稿。FAQ 查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。更新草稿/提交/审批本项不覆盖。
- 新7unit、工作区全量1824unit/229类与1相关IT首轮全过00:26/17:32:25、00:17/17:32:52；新行程35HTTP=2登录+33应用。草稿写后独立撤权403且问题残留0，FAQ查无后撤权403而非404，恢复后草稿200；匿名401、错误角色403、查无404、非法编号400保持；终态合成FAQ3、草稿版本2，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-draft-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ创建写后最终授权

- POST `/admin/cs/faqs` 原仅 JWT `faq:manage` 后直接写入 DRAFT；现真实 `create` 后再核同 actor 当前权限。撤权403/身份改变403，FAQ、首版与创建审计回滚，最终授权依赖失败 503，不返回新建详情。商品查无也先复核再 404。字段先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。草稿/提交/审批本项不覆盖。
- 新7unit、工作区全量1817unit/229类与1相关IT首轮全过00:24/17:28:20、00:16/17:28:45；新行程27HTTP=2登录+25应用。创建写后独立撤权403且标题残留0，商品查无后撤权403而非404，恢复后创建201；匿名401、错误角色403、查无商品404、空白标题400保持；终态合成FAQ3，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-create-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ详情读后最终授权

- GET `/admin/cs/faqs/{faqId}` 原仅 JWT `faq:manage` 后直接查详情；现真实 `findDetail` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回详情。查无也先复核再 404。编号先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒。写接口本项不覆盖。
- 新6unit、工作区全量1810unit/229类与1相关IT首轮全过00:32/17:22:16、00:16/17:22:40；新行程19HTTP=2登录+17应用。详情读后独立撤权403，查无后撤权403而非404，恢复后详情200；匿名401、错误角色403、查无404、非法编号400保持；终态合成FAQ1，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-detail-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE FAQ列表读后最终授权

- GET `/admin/cs/faqs` 原仅 JWT `faq:manage` 后直接翻页；现真实 `findPage` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回页。筛选先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/5 秒。详情/写接口本项不覆盖。
- 新7unit、工作区全量1804unit/229类与1相关IT首轮全过00:32/17:19:01、00:16/17:19:25；新行程11HTTP=2登录+9应用。列表读后独立撤权403，恢复后列表200；匿名401、错误角色403、非法status400保持；终态合成FAQ1，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见faq-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE Embedding超时配置读写后最终授权

- Embedding 超时配置管理原仅开始 `mayManage`；现 `read` 在 ACTIVE/历史后再核同 actor，`publish` 在真实审计后再核。撤权403/身份改变403，写后旧退役/新版本/审计回滚，ACTIVE 中途变化409。独立 READ_COMMITTED/5 秒。不应用待批客户端超时补丁，不新增 Security 精确匹配，管理 HTTP 仍 denyAll。
- 新8unit、工作区全量1797unit/228类与1相关IT首轮全过00:31/17:06:01、00:15/17:15:15；新行程8服务观察。读后独立撤权403，写后独立撤权回滚1版本/1审计，恢复后发布2/2；终态模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding客户端保持，本轮无独立全树副本。见embedding-timeout-settings-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它已放行独立当前授权窗口或 B21 管理 UI 后端接线，不触待批 Embedding 客户端/安全匹配，UI/正式质量容量/多实例/系统Gate待，持续目标活动。

### 2026-11-01 BE 审计导出下载写后最终授权

- GET `/admin/platform/audit-logs/export-requests/{requestId}/download` 原仅 JWT `audit:export` 后直接标记已下载并返回流；现真实 `markDownloaded` 后再核同 actor 当前权限。撤权403/身份改变403，下载标记与下载审计回滚，最终授权依赖失败 503，不返回文件。查无可下载对象也先复核再 409。编号先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒。
- 新6unit、工作区全量1789unit/228类与1相关IT首轮全过00:31/17:01:28、00:16/17:01:54；新行程38HTTP=3登录+35应用。下载写后独立撤权403，恢复后下载200；匿名401、错误角色403、非法编号400保持；终态合成审计行2、导出作业2、可下载作业2、审批人1，模型0。
- 3自有Java1生产2测/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见audit-export-download-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE 审计导出审批写后最终授权

- PATCH `/admin/platform/audit-logs/export-requests/{requestId}/decision` 原仅 JWT `audit:export` 后直接写入审批；现真实 `decideExport` 后再核同 actor 当前权限。撤权403/身份改变403，作业与审批审计回滚，最终授权依赖失败 503，不返回 APPROVED/REJECTED。查无申请也先复核再 404。编号/理由先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒；GET 下载仍仅 JWT 入口，本项不覆盖。
- 新6unit、工作区全量1783unit/228类与1相关IT首轮全过00:31/16:56:30、00:17/16:56:57；新行程32HTTP=3登录+29应用。审批写后独立撤权403，恢复后审批200；匿名401、错误角色403、自审422、过短理由400保持；终态合成审计行2、导出作业2、审批人1，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见audit-export-decision-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对审计导出下载或其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE 审计导出申请写后最终授权

- POST `/admin/platform/audit-logs/export-requests` 原仅 JWT `audit:read` 后直接写入 PENDING；现真实 `appendExportRequest` 后再核同 actor 当前权限。撤权403/身份改变403，作业与申请审计回滚，最终授权依赖失败 503，不返回 PENDING。理由/确认词/筛选先校验，非法参数 400 不访问仓储。独立 REQUIRES_NEW/READ_COMMITTED/10 秒；PATCH 审批/GET 下载仍仅 JWT 入口，本项不覆盖。
- 新5unit、工作区全量1777unit/228类与1相关IT首轮全过00:31/16:50:45、00:17/16:51:17；新行程24HTTP=2登录+22应用。申请写后独立撤权403，恢复后申请202；匿名401、错误角色403、过短理由400保持；终态合成审计行2、导出作业1，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见audit-export-request-write-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对审计导出审批/下载或其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE 审计导出申请详情读后最终授权

- GET `/admin/platform/audit-logs/export-requests/{requestId}` 原仅 JWT `audit:read` 后直接返回作业详情或 404；现真实 `findExportRequest` 装配后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回已读详情。查无详情也先复核再 404。编号先解析，非法参数 400 不访问仓储。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；POST 申请/PATCH 审批/GET 下载仍仅 JWT 入口，本项不覆盖。
- 新6unit、工作区全量1772unit/228类与1相关IT首轮全过00:32/16:44:10、00:16/16:44:45；新行程18HTTP=2登录+16应用。详情/缺失详情读后独立撤权两次403，恢复后详情200；匿名401、错误角色403、非法编号400保持；终态合成审计行2、导出作业1，模型0。
- 4自有Java2生产2测/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见audit-export-request-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对审计导出申请写后授权或审批/下载或其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE 审计日志列表读后最终授权

- GET `/admin/platform/audit-logs` 原仅 JWT `audit:read` 后直接返回脱敏页；现真实 `find` 装配后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回已读页。筛选先解析，非法参数 400 不访问仓储。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；导出申请/审批/下载仍仅 JWT 入口，本项不覆盖。
- 新5unit、工作区全量1766unit/228类与1相关IT首轮全过00:30/16:38:48、00:16/16:39:14；新行程11HTTP=2登录+9应用。列表读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、满池503、非法resultCode 400保持；终态合成审计行2，模型0。
- 7自有Java4生产3测/当前32/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见audit-log-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对审计导出或其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B26 搜索分析趋势读后最终授权

- GET `/admin/catalog/search-analytics/trends` 原仅 JWT `catalog:manage` 后直接返回按日填空聚合；现真实 `findDailyTrends` 装配后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回已读点。日期先解析，非法或超范围 400 不访问仓储。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；列表 GET 读后授权保持。
- 新5unit、工作区全量1761unit/228类与1相关IT首轮全过00:24/16:33:26、00:16/16:33:56；分析18HTTP=前11+本项7。趋势读后独立撤权403，恢复后趋势200；匿名401、错误角色403、暖JWT 403、非法区间400保持；终态合成检索日志2行，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见search-analytics-trends-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B26 搜索分析列表读后最终授权

- GET `/admin/catalog/search-analytics` 原仅 JWT `catalog:manage` 后直接返回装配页；现真实 `findPage` 装配后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回已读页。筛选先解析，非法参数 400 不访问仓储。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；趋势 GET 仍仅 JWT 入口，本项不覆盖。
- 新5unit、工作区全量1756unit/228类与1相关IT首轮全过00:24/16:27:56、00:16/16:28:27；新行程11HTTP=2登录+9应用。列表读后独立撤权403，恢复后列表200；匿名401、错误角色403、暖JWT 403、满池503、非法outcome 400保持；终态合成检索日志2行，模型0。
- 6自有Java4生产2测/当前31/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见search-analytics-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对搜索分析趋势读后授权或其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B05 商品索引任务列表/详情读后最终授权

- GET `/admin/catalog/index-jobs` 与详情原仅读前当前权限后直接返回装配页/详情；现真实 `findPage`/`findDetail` 装配后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败 503，不返回已读内容；查无详情也先复核再 404。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；重试写后授权与审计边界不变。
- 新6unit、工作区全量1751unit/228类与1相关IT首轮全过00:24/16:21:56、00:16/16:22:19；重试33HTTP=前30+本项3。列表/详情/缺失详情读后独立撤权三次403，恢复后原404与重试/审计链保持；终态4队列对/4审计，模型0。
- 3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见product-index-job-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE 本人失败媒体恢复写后最终授权

- POST `/admin/files/{fileId}/recovery` 原仅读前 `catalog:manage` 后直接调用内核；现真实 `markDeleted` 后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败保持 DataAccess，不返回 DELETED。独立 REQUIRES_NEW/READ_COMMITTED/10 秒；元数据同事务回滚，存储 DELETE 事务外；列表 GET 与上传补偿边界不变。
- 新3unit、工作区全量1745unit/228类与1相关IT首轮全过00:24/16:18:08、00:24/16:18:47；恢复24HTTP=前23+本项1。写后独立撤权403且元数据回滚 FAILED，恢复后 SQL 拒绝500、重试200 DELETED、再次 ALREADY；终态 1 ACTIVE/0 FAILED/1 DELETED/1 对象，模型0。
- 3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见owned-failed-media-recovery-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对商品索引任务列表/详情读后授权或其它独立当前授权窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE 本人失败媒体列表读后最终授权

- GET `/admin/files/product-media/failed` 原仅读前 `catalog:manage` 后直接返回装配页；现真实 `countOwnedFailed`/`findOwnedFailed` 装配后再核同 actor 当前权限。撤权403/身份改变403，最终授权依赖失败保持 DataAccess，不返回已读页。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；恢复 POST、上传补偿与存储事务外边界不变。
- 新3unit、工作区全量1742unit/228类与1相关IT首轮全过00:25/16:11:48、00:24/16:12:18；发现28HTTP=前27+本项1。列表读后独立撤权403，恢复后 GET 发现 ID 与确认恢复200；终态本人可见 FAILED 2、外人 FAILED 保留、1 ACTIVE 对象，模型0。
- 3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见owned-failed-media-list-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对本人失败媒体恢复写后授权或其它独立当前授权窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理领取已完成捷径读后最终授权

- 领取发现 COMPLETED 时原直接返回完成视图；现真实锁定 `findTask` 与完成校验装配后再核同 actor 当前权限。撤权403/依赖503，不返回完成视图，不开始 HEAD/DELETE。领取审计、删除许可、完成、列表详情、HEAD 校验与回执恢复边界不变。
- 新3unit、工作区全量1739unit/228类与1相关IT首轮全过00:26/16:07:34、00:24/16:08:04；清理76HTTP=前75+本项1，登记41不变。捷径读后独立撤权403且无额外存储调用，恢复后自然重放200；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。
- 3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-claim-completed-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理完成回执读取读后最终授权

- 回执原在读到 COMPLETED 后直接返回视图；现真实 `findTask` 与完成校验装配后再核同 actor 当前权限。撤权403/依赖503，不返回完成视图。编排把回执路径 403 升为最终失败，不再被提交回执丢失的 503 盖住；未完成仍 null 以便 defer。领取、删除许可、完成审计、列表详情与 HEAD 校验边界不变。
- 新4unit、工作区全量1736unit/228类与1相关IT首轮全过00:25/16:04:08、00:21/16:04:40；清理75HTTP=前73+本项2，登记41不变。回执读后独立撤权403且完成意图已提交，恢复后自然重放200；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。
- 5自有Java2生产3测/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-receipt-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对领取已完成捷径读后授权或其它独立窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理 HEAD 校验读后最终授权

- 校验原在锁定自有文件/RUNNING 租约后直接返回地址；现真实 `findTask` 与围栏后再核同 actor 当前权限。撤权403/依赖503，不返回地址。已领取租约 defer 为 PENDING，不开始 HEAD/DELETE；领取、删除许可、完成与列表详情边界不变。
- 新3unit、工作区全量1732unit/228类与1相关IT首轮全过00:24/15:57:46、00:21/15:59:37；清理73HTTP=前72+本项1，登记41不变。校验读后独立撤权403且无HEAD/DELETE，恢复后原删除确认200；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。
- 3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-validate-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理完成回执读取读后授权或其它独立窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理列表/详情读后最终授权

- 列表/详情原仅读前授权，现真实 `listOwned`/`findOwned` 装配后再核同 actor 当前权限；查无详情也先复核再 404。撤权403/依赖503，不返回已读内容。独立只读 REQUIRES_NEW/READ_COMMITTED/5 秒；领取、删除许可、完成与存储事务外边界不变。
- 新9unit、工作区全量1729unit/228类与1相关IT首轮全过00:24/15:51:38、00:21/15:52:08；清理72HTTP=前69+本项3，登记41不变。读后独立撤权三次403，缺失详情不回404；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。
- 3自有Java2改/当前28/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-read-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对其它独立当前授权窗口或 B21 管理 UI 后端接线，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理删除许可审计后最终授权

- 许可原在次数/REVIEW 写后、审计前复核；现真实 `KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED` 与 `KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED` 后再核同 actor 当前权限。撤权403/依赖503，次数、REVIEW 与审计同事务回滚。已领取租约 defer 为 PENDING，不开始 DELETE；领取、完成与存储事务外边界不变。
- 新8unit、工作区全量1720unit/228类与1相关IT首轮全过00:25/15:48:10、00:21/15:48:35；清理69HTTP=前68+本项1，登记41不变。ATTEMPT 审计实际新增后独立撤权403，次数回滚为0且无DELETE，恢复后原删除确认200；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD35/DELETE11/委托8，模型0。
- 4自有Java3改/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-permit-audit-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理列表/详情读后授权或其它独立窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理领取审计后最终授权

- 领取原在意图插入/RUNNING 租约写后、审计前复核；现真实 `KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED` 与 `KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED` 后再核同 actor 当前权限。撤权403/依赖503，意图、租约与审计同事务回滚。未形成可 defer 租约，不开始 HEAD/DELETE；删除许可、完成与存储事务外边界不变。
- 新8unit、工作区全量1712unit/228类与1相关IT首轮全过00:25/15:45:05、00:21/15:45:30；清理68HTTP=前67+本项1，登记41不变。CLAIMED 审计实际新增后独立撤权403，无意图残留且无存储调用，恢复后原缺失确认200；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD34/DELETE11/委托8，模型0。
- 4自有Java3改/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-claim-audit-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理删除许可审计后授权或其它独立窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 清理完成审计后最终授权

- 完成原在文件 DELETED/意图 COMPLETED 写后、审计前复核；现真实 `KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED` 后再核同 actor 当前权限。撤权403/依赖503，删除标记、完成意图与审计同事务回滚。物理 DELETE 在事务外，保留 FAILED/PENDING 供确认缺失；领取/删除许可、列表详情与存储事务外边界不变。
- 新5unit/1类、工作区全量1704unit/228类与1相关IT首轮全过00:25/15:39:17、00:21/15:39:51；清理67HTTP=前64+本项3，登记41不变。完成审计实际新增后独立撤权403，FAILED/PENDING/回执0，恢复后确认缺失200且无第二次DELETE；终态11完成意图/11审计/11DELETED，4已登记文件/对象保留，HEAD34/DELETE11/委托8，模型0。
- 5自有Java1新4改/当前30/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-cleanup-audit-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理领取或删除许可审计后授权或其它独立窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-11-01 BE-B07 上传最终登记审计后最终授权

- 登记原在激活/版本/任务写后、审计前复核；现真实 `KNOWLEDGE_VERSION_RECEIVED` 后再核同 actor 当前权限。撤权403/依赖503，文件激活、版本、任务与审计同事务回滚。`committed()`/`abandon()`、URL/字段/202、hash 去重、存储事务外边界不变。
- 新5unit/1类、工作区全量1699unit/227类与1相关IT首轮全过00:25/15:27:28、00:24/15:26:07；登记41HTTP=前40+本项1，五登录。审计实际新增后独立撤权403，基线1版本/1审计保持，恢复后原成功/写后撤权/确认丢失/补偿通过；终态4登记/4审计/4ACTIVE+9FAILED/5对象，puts13/删除9完成8，模型0。
- 4自有Java1新3改/当前29/4证据 HASHES_MATCH；V1–V22/三POM/安全配置/Embedding保持，本轮无独立全树副本。见knowledge-upload-audit-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对清理完成审计后授权或其它独立窗口，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-10-31 BE-B06/B07 写入审计后最终授权

- 来源创建/元数据/商品绑定/启停、知识任务retry保留原审计前复核，真实审计后再核同actor当前权限；撤权403/依赖503，业务/版本/任务/租约/次数时间与审计同事务回滚。URL/CAS/成功角色/预算/退避不变，REQUIRED外层事务与最后检查窗口仍在。
- 新15unit/1类、最终1694unit/226类+2相关IT/2类首轮全过01:09/12:39:30；原管理97HTTP=前92+新五审计后撤权，旧retry50共147TCP观察，五外层RR读服务检查单列。审计实际新增后独立撤权，五分支403与快照全回滚，创建无残留，恢复后原成功/CAS/终态retry通过；模型0。
- 4自有Java1新3改/1488输入稳定，当前29/4证据与快照1471/4 HASHES_MATCH，17资源另核；V1–V22/三POM/安全配置/Embedding保持。见knowledge-write-audit-final-authority契约/证据/报告，无新DDL/真实库秘密/提交推送部署。下一项核对上传登记审计后授权与提交核实/补偿，UI/正式质量容量/多实例/系统Gate待，持续目标活动。


### 2026-10-31 BE-B06/B07 五类读取返回前授权

- 来源列表/详情、版本列表、任务列表/详情原仅读前授权，现读后同actor当前DB复核；查空详情也先复核再404。五入口独立只读REQUIRES_NEW/RC/5秒，外层RR不传播旧权限快照；内部只看已提交数据、嵌套增加连接需求，最终响应窗口/count-items非原子仍在，写入/retry/原preview不改。
- 新17unit，全1679unit/225类首快照全过，旧重试/失败摘要2IT通过；扩展管理IT外层JWT夹具未标认证致401而失败，仅修夹具后单IT通过27.713秒/12:34:49。三个不同IT分两命令，不称一次整体全绿；92管理HTTP=69旧+23新、五读后撤权/两查空/池满恢复通过，另五外层RR服务检查单列，旧50/66共208TCP观察、模型0。
- 5自有Java1新4改/1487输入稳定；当前30/6证据与最终快照1470/6 HASHES_MATCH，17资源另核；V1–V22/三POM/安全配置/Embedding不变。见knowledge-read-final-authority契约/证据/当日报告，无新DDL/真实库秘密/提交推送部署。UI/正式质量容量/多实例/系统Gate仍待；下一项核对来源写入/任务retry审计后授权，持续目标保持活动。


### 2026-10-31 BE-B21 知识检索参数与组合快照

- 新knowledge-retrieval-settings组发布阈值/两路topK，默认0.72/10/10、阈值0..1最多六小数/topK整数1..10；完整旧三键兼容到首次组发布，组version0与旧键版本分开，部分/坏配置503。当前管理员最终授权/CAS审计/历史20；无DDL/种子改写。
- 普通问答检索前、导购摘录阶段组合捕获引用+检索参数，独立RC双读变化拒绝；真实两路窗口/阈值及整答共用。修复ES raw_score需2*score-1后非负夹值，raw0.8/cos0.6通过0.5被0.7/0.72拒绝，零阈值可放行有效关键词/零分候选。生成中发布保留快照、下一答新值、历史回放保持；旧显式兼容重载检索默认边界见契约。
- 最终1662unit/224类、21相关IT/8类首轮全过03:34/11:59:25，新47unit/1IT81HTTP；实际Prompt[5,10,7,1,10,1]、导购[3,0]、37引用/v24审计24/历史20，本机Chat6/Embedding17。七参数授权74/旧知识142购物155引用70保留51共573TCP观察，12传输/3存储IT单列；非正式质量或全部新增。
- 29自有Java16新13改/1486输入稳定，当前54/8证据与快照1469/8 HASHES_MATCH，17资源另核；另一聊天Dashboard两变化非本项归属。V1–V22/三POM/原Embedding客户端保持，Security仅精确新增本路由，原待批Embedding补丁未应用。契约/knowledge-retrieval-settings-*20261031/当日报告已归档，无既有库/秘密/提交推送部署。
- B21仍部分完成：原待批Embedding、管理UI、末次授权窗口/外层事务及正式质量容量/多实例/系统Gate待；下一轮按后端计划核对独立缺口继续，持续目标保持活动。


### 2026-10-30 BE-B01 工作台全仓能力当前管理员复核

- 缓存admin曾直接绕过仓库映射。现共用DashboardTaskReadSql对allWarehouses=true另查当前ACTIVE未删账户/ACTIVE PLATFORM_ADMIN关系，失败退当前映射，false仍只映射；OR括号保持原任务过滤。仅一生产文件/一旧HTTP测试改动，不碰另一聊天B21/知识/安全迁移/UI或target。
- 18既有unit首轮通过7.666秒/19:15:15，1扩展IT首轮通过21.915秒/19:17:08；64TCP观察=10登录54GET，新增12GET/旧52含登录，非新增JUnit。暖缓存前后仍含admin，撤关系/禁角色/改角色码均退本仓2，无映射0，恢复全仓4；计数/明细一致，false hint两仓储各2。旧严格参数/伪高JWT/过滤/调仓/满池503恢复保留，模型0。
- Git6734f35+两自有文件独立1348输入无漂移；见dashboard-global-scope-validation-20261030、专用契约/当日报告。新MySQLRedis/939xxx合成夹具/临时关系角色恢复/精确关系清理/新容器清理已具体获批，不拉镜像/真实认证/provider/既有库。先在任务tmp准备验证，再通过运行时具体审批写回项目，保留所有并行改动；非共享根全量/V22或后续物流精度验收，未提交推送。
- 仅收窄全仓能力；其他B01工作角色/grant仍有缓存，账户禁用/软删后的映射退路不改，不声称通用403，两个账户分支未新增HTTP注入。RR快照读取后撤权/请求间一致性/多实例/UI/正式质量容量/系统Gate仍待，不重跑已完成旧测量。原Embedding精确补丁仍待原答复。


### 2026-10-30 BE-B21 订单支付保留参数与扫描消费者

- 新 order-payment-retention-settings 固定 trade.pending-payment-retention，默认30/整数5..120，严格确认/CAS/当前管理员读后写后复核/版本审计；沿用部署 pending-payment-timeout 并收紧为5..120整分钟。每批选单前一次读策略和时刻，查询/行锁复核同cutoff，下一批新值作用所有仍待付旧/新订单；发布本身不取消/释放/启停扫描，在途批次保留旧值，不承诺逐单冻结期限，不恢复已取消订单。
- 最终不可变快照首轮1615unit/219类、11相关IT/5类全过，02:25/19:11:11；新30unit/4类、1IT51治理HTTP。11订单最终9取消+1已付+1待付，9释放/9SYSTEM状态变更、reserved4；精确边界/差1ms、批次中发布、坏配置/池耗尽不选单、重复扫描已验。新场景直接调真实任务、固定Clock/SQL夹具，仓储spy委托真SQL仅屏障，不宣称墙钟/新checkout验收。
- 六类最终授权64HTTP、各六组读后撤权/审计后回滚/读时发布冲突，12版本12审计；旧引用70购物155，总340TCP观察，7既有MockMvc/SQL生命周期含支付竞争另列，不相加。新场景/授权/生命周期模型0，旧回归合成provider另列。先前1615unit通过单列不累计。
- 16自有Java12新4改、1470输入稳定；当前41声明/6数据证据与快照1453/6 HASHES_MATCH，17资源另核。V1–V22/三POM/Embedding客户端保持，Security精确新增GET/POST本参数；待批Embedding未应用。契约/证据order-payment-retention-settings及当日报告，无新DDL/现有库/前端/提交推送部署。
- B21仍部分完成：原相似度/两路topK配置实际消费者与单回答一致性、管理UI风险说明/发布接线、末次授权窗口/外层事务、正式质量容量/多实例与系统Gate待。下一项只读核对已有检索键/硬编码窗口与完整要求后继续实现，不扩改保护补丁，持续目标保持活动。

### 2026-10-30 BE-B21 回答引用额度与实际证据选择

- 新 answer-citation-settings 固定 rag.answer-citation-limit，默认 5、整数 1..10；严格确认/CAS/版本审计/当前管理员读后写后复核。普通 RAG 检索前捕获一次，真实证据窗口/Prompt/trace/hits/citation/SSE 使用同一 selected；导购摘录阶段一次快照、整答共用，额度耗尽保留剩余卡片并明确 CITATION_LIMIT_REACHED。分数/Prompt 总长与每商品一条/每答三卡保持，不要求凑满。
- 最终 1585 unit/215 类、17 IT/6 类全过，03:58/19:01:40；新 38 unit（五新类 34+旧类 4）/1 HTTP IT70观察。真实 Prompt `[5,1,10,1,10]`，生成中发布保留十条、下答新值、导购 `[1,3]`、历史与回放不重算，SQL citation31、v24/24审计/历史20；新场景合成 Chat/Embedding5/11，外部 provider0。
- 五参数真实平台授权54HTTP（各五组读后撤权/写后回滚/读时发布冲突，最终10版本10审计），旧限流74/购物155/知识142分列，总495观察，非JUnit/全新增；另12传输IT通过，不加入门禁JSON观察数。前两次unit各三夹具错误、第三次17IT八失败三错误独立保留；最终修测试夹具及传输压力额度，生产门禁/20与100默认未放宽。
- 28自有Java14新14改、1458输入稳定，当前53声明/7证据与快照1441/7 HASHES_MATCH，17资源另核。V1–V22/三POM/Embedding客户端不变；精确新增参数GET/POST安全路由，原待批Embedding补丁未应用。契约 answer-citation-settings、同名前缀证据与当日报告已归档，无新DDL/前端/现有库/提交推送部署。
- B21仍部分完成：其他检索/阈值/订单保留、管理UI/正式质量容量/多实例与系统Gate待；最终授权到commit/响应及外层事务限制保持。下一项核对订单支付保留参数与现有扫描取消任务，明确对已存在待支付订单的影响后接消费者，持续开发目标保持活动。

### 2026-10-30 BE-B21 助手每小时请求额度与实际准入

- 管理 GET/POST assistant-request-rate-settings 与固定 assistant.hourly-request-limits，20/100 部署默认、游客 1..10000/账号更大至 100000；严格确认/CAS/版本审计、当前管理员读后/写后复核。游客按连接 peer/账号按 UID 用途分离 HMAC，普通/导购流及模型预览共用 Redis TIME 整点小时原子额度，发布不重置。确认/所属历史/GET 回放不消耗；重发/下游失败照计，预览+流两次，非成功问题/费用。
- 最终 1547 应用 unit/210 类、11 IT/6 类全过，02:41/18:37:29；新 48 unit/6 类、7 IT/2 类，74 新 HTTP 含 4 登录。Redis 48 并发恰好 10 准入；最终 v24/24 审计/历史 20，升降保留用量、同 peer 换 cookie/转发头无旁路、账号隔离、损坏/故障关闭通过。Redis 超时 503 后排队计数恢复时 4→5，业务调用增量 0，不许将 503 解释为一定未扣次数。
- 扩展平台授权四键读后撤权/写审计后撤权全回滚/读时发布一致性 44 HTTP，最终 8 版本/8 审计；既有入口 61、购物 155、知识五阶段共 142 重跑，总 476 HTTP 非 JUnit/全新增。新准入场景业务服务显式 mock/模型 0，旧 RAG/导购真实业务回归使用本机合成 provider，不能说整命令模型 0；并行物流 16 unit 不归本轮增量。
- 27 自有 Java/21 新6改，1444 输入稳定；当前 52 声明/7 数据证据与快照 1427/7 HASHES_MATCH，17 资源另核，V1–V22/三 POM/原 Embedding 客户端不变。Security 仅新增本限流参数精确两方法路由，原待批 Embedding 补丁未应用；未新 DDL/真实库/前端/安装/提交推送部署。证据 assistant-request-rate-*20261030/专用契约/当日报告，失败尝试分列且保留。
- B21 仍部分完成：其他检索/阈值/引用数/保留参数、真实管理 UI、末次授权窗口/外层事务、正式质量容量/多实例与系统 Gate 待。下一项继续核对引用数等参数的真实消费者与单请求配置快照，不触原待批 Embedding 补丁。


### 2026-10-30 BE-B11 物流事件毫秒精度与自然重放

- 普通/MOCK事件原输入纳秒而DATETIME(3)落库毫秒，原键重试可能查不到或误判倒退。现仅ShipmentEventService参数边界截断毫秒，查重/排序/写入/首响应同值；同毫秒小数变体重放，同毫秒不同内容可新增，旧键在新事件后仍可重放。Controller/安全/JDBC/迁移/trade/UI未改。
- 新8参数化方法/16执行与旧授权38/Mock6共60单测首轮全过，7.845秒/18:19:57；新2与旧6共8IT首轮全过，14.940秒/18:27:53。两source实际SQL验证落库/重放/前一毫秒拒绝，两线程并发201/200同ID一行；原授权撤回回滚、可见性和双仓发货保持。MockMvc+签名Bearer/实际验签RBAC/MySQLRedis，新TCP/登录/模型0，不把循环/旧阶段/另一聊天总数相加。
- Git6734f35普通基线+三自有文件独立快照1349输入前后稳定，当前三源码匹配，7引用档integrity匹配；见shipment-event-precision-validation-20261030、专用契约与当日报告。获本轮具体新MySQLRedis/限定合成夹具/权限恢复/缓存/固定ID清理/新容器清理审批；不拉镜像、真实凭证/provider或现有库。非当前共享根全量/V22验收，未提交推送。
- 历史行、自动领取/发货时间未迁移/修改；末次授权窗口/外层事务/多实例、正式质量容量/UI及系统Gate仍待。下一独立候选B01工作台缓存admin全仓旁路，先核对当前合约/并行归属；本轮未扩改。另一聊天继续B21限流/知识及其在途安全迁移UI，不接手/发消息或共用target；原Embedding问题待原答复。

### 2026-10-30 BE-B21 已接通参数最终授权与一致快照

- 审查消费者发现预算/Chat超时/入口管理仅开始授权。现三类read短RC5秒，ACTIVE/history后重读ACTIVE并复核同actor；撤权403优先、配置变409无混合snapshot。publish在真实audit写完后复核，已提交撤权/末次故障回滚旧退役/新版本/审计。五运行时方法体、预算/默认/超时/入口消费者不变，不新增路径/参数或嵌套连接。
- 新24unit/1HTTP IT（34观察含2登录）；最终1483unit/203类、4IT/4类通过，01:51/13:14:27。三组真实读后撤权/写后撤权回滚/读时另HTTP发布v2冲突与恢复均验，最终三键6版本/6审计，池满503恢复。旧预算64/Chat34/入口61另计，共193HTTP不是193JUnit，不加旧85IT/前端计数。
- 新场景模型/预算键0；旧Chat4+入口3为回环合成模型，不能写整命令模型0。7Java1新6改/1422输入稳定，当前32/6证据与快照1405分别HASHES_MATCH，17资源单核，V1–V22/Embedding客户端/安全保护源保持；首Container导入编译失败0测试，显式导入另冻final通过。见platform-settings-authority契约/证据及当日报告，无新前端/既有库/推送部署。
- B21其余检索/阈值/限流/保留参数和真实管理UI仍待；下一项先锁定实际要求/默认与单请求配置快照，再做消费者，不触待批Embedding补丁。末次检查/提交响应窗口、外层事务、任意历史修改/多实例/正式质量容量与系统Gate未关闭。

### 2026-10-30 既有消息DTO与窄范围静态契约门禁

- 修商城senderType/sequenceNo/citations、四发送方/五消息状态/三会话状态及可空省略字段；quote_snapshot允许NULL，引用大ID不转Number。AVAILABLE计划公开对象/historical=true与NONE/UNAVAILABLE作判别联合，内容保持unknown需收窄，不新增plan渲染/执行语义。
- 原应用tsconfig只含src，现新窄配置实际检查探针/现有传输测试，纳入type-check脚本。三负向守卫（role/seq/无plan对象读取）在独立去注释副本真实退出2，2xTS2339+1xTS2322；正副本不变，预期拒绝不计unit失败/数量。
- 应用+契约类型检查、129既有测试/34文件及3TS文件lint全过，无新unit/HTTP。5文件2新3改，278输入两份各自稳定，当前5自有匹配；7未变Java/SQL锚点/4证据HASHES_MATCH，旧HTTP仅引用，未重跑旧后端全量/管理端。见rag-history-dto契约/证据及当日报告；无Java/DDL/运行时/UI变化、安装/既有库/推送/部署。
- DTO接线局部完成；下一项只读复核B21参数实际消费者与并行/保护范围，避开待原具体答复的Embedding补丁。完整B08/UI/版本对比、正式质量容量/多实例/P1与系统Gate继续待验。

### 2026-10-30 既有P0引用SSE字段与来源版本接线

- Java真实wire sourceTitle/sourceVersion/pageNo现正确投影sourceFile/version/page，单条/旧批量共用，保留quote片段/大ID字符串；旧mock别名兼容，非法/缺失版本不猜值。助手全页/抽屉/引用列表显示“来源版本 vN”，只表达引用快照，无新私有下载或P1历史功能。
- 新12unit/3DOM，商城类型检查/129测试（34文件）与7文件lint全过；DOM引用列表与其他两处共同格式调用/typecheck分开，不当作全页浏览器验收。Node22.22.2在engines内，依赖未安装。另1个真实发布旅程IT通过39.037秒/12:13:40，新增断言两个实际SSE与历史HTTP引用逐字段相等；历史32/旧110为重跑，无新增HTTP或Java单测，旧1459/85/342不累加。
- 商城3新4改/276输入稳定，后端仅1测试改/1421输入稳定，1404与2证据及当前29/4证据分别HASHES_MATCH，额外17资源另核，TS/Vue手工hash不扩宽校验器。Java生产/V1–V22不变，未部署/迁移现有库/推送；见citation-wire-projection契约/证据与接线报告。
- 下一项审查商城既有消息DTO的role/seq与Java senderType/sequenceNo/citations不一致；仅修已有类型契约，不提前接P1历史页面。完整B08/UI/版本对比、协调发布/正式质量容量/多实例及系统Gate继续待验。

### 2026-10-30 BE-B08 历史引用真实HTTP追溯

- 仅新helper/原旅程插桩，两份测试文件，验证已有owner消息接口，不增加P1历史功能或角色旁路。两个实际SSE答案基线逐字段匹配持久citation，停用/回滚/替换后四消息/两引用快照及HTTP数据不变；新检索仍ACTIVE-only。
- 新32HTTP观察（含1登录）验证真实缓存到期/replay409与历史保留、Redis暂停仍可读、SQL池满503恢复、其他游客/运营/管理员200空、认领后旧cookie失效/新owner内容保持、owner现有DELETE软删后隐藏而另一会话可读。来源13/版本审计13保持，claim审计1另计，历史读取模型新增0。
- 最终24既有unit/2类和1扩展IT全过，37.886秒/12:04:05；不是32JUnit，也不与旧1459unit/85IT或前端342相加。首轮误读accepted wire字段在baseline前失败，仅修夹具另冻final通过。1421输入稳定，当前27/7证据与快照1404分别HASHES_MATCH，额外17资源另核，生产/DDL/UI不改，V1–V22保持；见knowledge-historical-citation契约/证据及当日报告。
- 下一项修既有P0商城引用字段映射：真实sourceTitle/pageNo/sourceVersion未映射到sourceFile/page/version，标题退化ID且页码/版本未显示。仅修已有契约和版本呈现，不新增P1历史页面；B08/UI、协调发布/正式质量容量/多实例及系统Gate仍待。

### 2026-10-30 BE-B08 动作提交结果明确核实

- 新只读POST /knowledge/versions/{id}/{publish|rollback|disable}/result复用原严格确认体，当前DB R4/R6读前/返回前复核；精确本人/目标/动作/来源确认和原因审计，COMMITTED给原结果，UNCONFIRMED显式null仅表示暂未证实，不能确定失败。当前观察状态与历史结果分开，不借当前ACTIVE推断提交；核实不写状态/审计/ES/模型。
- 管理端保存本页原请求，提供明确核实并阻止重复动作；输入后来修改不改变核实内容，未证实或依赖失败保留；明确结束提示不代表失败。上下文只在组件内存，页面卸载不支持恢复；本轮未部署。
- 最终1459unit/203类、85IT/17类全过（03:33，11:50:45），管理端类型检查/342测试通过；新54unit/21仓储IT用例/22HTTP观察/9前端测试。真实commit后独立连接观察再响应故障503可查回执；后续状态变化/审计拒写/暖撤权/读后撤权/池满503恢复均验。六个此前其他旅程未重跑，不累加先前70或失败尝试。
- 1420输入稳定，当前37输入/13证据与快照1403分别HASHES_MATCH，额外17资源/前端179另核；自有12Java（10新2改）/4前端修改，无并行额外输入差异，V1–V22未改。首轮4IT失败、前端类型检查与另一次编译失败均保留并修正后独立副本复验；见knowledge-action-result契约/证据和当日报告。
- B08仍部分满足；下一项完整历史引用真实HTTP/UI追溯。受控故障不证明任意OS死亡，多实例/正式质量容量/协调发布及G3/G4/P0继续待验，无既有库迁移或提交推送。

### 2026-10-29 BE-B08 明确确认与回滚原因事务审计

- 修复回滚弹窗原因未传API：发布/停用/回滚严格绑定操作、目标与来源版本confirmation，回滚reason规范后1..500码点；service/JDBC入口均复核，旧未确认请求400。当前R4/R6授权、ES核验/单ACTIVE规则不变，原因及hash与状态/实际角色/trace同事务，审计失败或写后撤权全回滚。管理端增加文字确认，捕获打开弹窗时来源版本；取消不请求，拒绝保留输入。
- 最终固定副本1405unit/201类、70IT/22类全过（14:05，21:28:16），管理端类型检查与333测试/40文件通过；自身新增68unit、1直接仓储IT用例、30真实HTTP观察、9前端测试。其他91unit增量为并行履约/客服，不归本项；初定向/失败尝试不累加，目录测试旧选择器仅维护测试后独立最终副本复验。
- 后端1410输入稳定，快照1393与当前49输入/14证据分别HASHES_MATCH，额外17资源和前端179输入单核；自有24Java（7新17改）/5前端文件，V1–V22未改。原归档保留，v2追加归属澄清；见knowledge-publication-consent契约/证据及当日报告。无部署或现有库迁移。
- B08保持部分完成：提交结果不确定的回执核实、完整历史引用HTTP/UI、协调客户端/后端发布、正式资料质量容量与多实例/系统Gate继续待验。下一项先推进提交结果核实，不将503当作确定未提交，也不将2条SQL引用保留等同完整追溯。

### 2026-10-29 BE-7.4 黄金集材料声明离线检查准备

- 新增独立`check_golden_materials.py`、最终31项新测试、两条合成元数据和专用文档；父实现/集成，两个子代理分测试/文档，另作只读复核。只核对80条目标分层20/15/15/10/20、主标注声明、分层复核至少4/3/3/2/4、记录摘要绑定与分歧解决日期，不读取问题/答案/qrels/标注原文，不接P1管理接口。
- `declarationStatus=COMPLETE`仅表示声明机械完整；gate/formalDatasetReview固定NOT_EVALUATED、dataAuthenticity/reviewerIdentity固定NOT_VERIFIED。不同ID/日期/hash不能证明真人、独立性、正确标签或真实资料，不能用字段校验关闭黄金集复核或系统Gate。
- 初30/30后只读复核发现超长JSON整数可能逃出固定错误分类；仅新工具限制整数转换长度/包装ValueError并新增1测试，重新冻结6输入，final31/31通过0.010秒，无失败/错误/跳过，30+31不相加。两版实际CLI仍仅同2条合成元数据、声明标注1/复核1/INCOMPLETE；另独立冻结零case超长整数探针，实际退出2/INVALID_JSON/无stderr。完整数量正例只测试聚合计数，未生成80条记录，旧指标25不改不跑。
- 1MiB输入白名单、隐藏路径/符号链接/非普通文件拒绝，输出独占新文件，不覆盖/删除，测试临时材料保留；DB/模型/HTTP/Maven/Docker为0，无安全/迁移/UI/并行文件改动。final6输入执行后两根匹配，另1探针前后匹配；初/最终日志与源字节包均归档，见golden-materials-tool-validation-final-20261029、专用契约和当日报告。新切片未提交推送。
- 正式80条真实分层材料、至少16条独立人类复核及分歧结论、真实资料/参数冻结、具体授权后的正式运行/质量容量与全角色UI仍待。P0/G4/G5保持未关闭；无新增真实资料/许可时不重复本轮30、旧25/CLI或hash轮询，也不提前接收P1。Embedding原保护补丁仍待原答复。

### 2026-10-29 BE-B14 只读咨询队列当前授权

- 先核对P0/P1 Gate和并行范围，仅补B14，未提前接收B15/P1。3份main给原GET/筛选/脱敏DTO增加正身份与当前ACTIVE非删账户/ACTIVE角色csread查前查后复核；任意显式grant角色保留，无CS/admin白名单。只读RC5秒，授权DB故障固定503/撤权403，查询故障沿原全局；不改安全/迁移/RAG/UI或另聊天文件。
- 首49定向(23新/3旧unit、18启动、5架构)通过17.509秒；HTTP编译2.092秒。首IT因Docker socket目标不存在在容器/应用前报1环境错误/HTTP0；获批启动现有Docker并确认就绪后同源码1IT通过20.500秒，19:30:05结束。49未重跑，不计2不同IT或首轮全绿。
- 最终44真实TCP观察(5登录39 GET)=旧30回归+新14。暖cache下五类账户/角色/权限撤回403无data及恢复、自定义角色仅csread登录读取、真实查询5条后另一autoCommit连接已提交撤权403不泄露/恢复、池满503恢复均验。8存储/5可见/cs_ticket0/模型0；合成MCP/trace/反馈不冒充实际执行或provider故障。
- Git ef32ae7 V1–V21+自有依赖、本轮unit1030/HTTP1031输入无漂移、6源码匹配。见support-queue-authority-validation-20261029、专用契约及当日报告；非当前共享根全量/并行V22验证，无新迁移或提交推送。
- count/items非原子，最后授权到响应有窗口/REQUIRED受外层影响；UI整链/正式质量容量/多实例/系统Gate仍待。后续先核对7.4正式评测输入/独立复核准备，不能用合成80条或字段校验代替人工黄金与独立复核。P1仍待Gate，不重复已测授权；Embedding原具体保护补丁仍待原答复。

### 2026-10-29 BE-B11 队列与物流事件当前授权

- 两子代理分别改队列/事件，父代理补Mock授权和集成；避开并行knowledge/file/search/UI/安全/迁移及共享target。队列/普通事件当前ACTIVE账户/角色双grant，DBadmin才全仓；Mock仅当前ACTIVE admin+fulfillment:manage，不新增order读取权限。
- 队列RC5秒、查询前和脱敏映射后复核；事件RC5秒，新写/自然键重放/唯一键回退三返回分支均复核对应权限和锁定shipment仓库，原CREATED/时间/查重/source/visibility保持。顾客timeline继续订单getOwned后调用，不套员工guard或改trade。
- 首127定向全过（新unit68=队列24/事件38/Mock6，影响回归36、启动18、架构5），17.748秒；首30IT(旧26新4)全过17.896秒，14:14:51结束。真实读后撤权队列无内容、新事件写后回滚、已有重放撤权/恢复、Mock无order权限仍可用且cachedadmin降权拒绝均验；唯一键回退仅unit，不冒称真实竞态。
- MockMvc+签名Bearer/RBAC/MySQLRedis，非真实登录/TCP；TCP/登录/模型新增0，不并入旧122观察。1028独立输入无漂移/9源码匹配，基线ef32ae7 V1–V21+自有依赖，不含并行V22/知识新实现，不声称共享根全量。见fulfillment-queue-event-validation-20261029、契约及当日报告。
- count/headers各时点过滤映射、loadLines沿头部、最后不比映射集合；读后调仓/total-items原子性、提交窗口、外层REQUIRED、多实例/UI/质量容量/P1/系统Gate仍待。新改动未提交推送；下轮按独立实际功能/验证缺口选片，不重复已有授权场景。旧Embedding精确许可仍待原答复。

### 2026-10-29 BE-B06/B07 知识版本与任务公开失败摘要

- 版本列表原先直接透传SQL error_code/error_message，现与任务列表/详情共用API白名单：21种精确代码/固定摘要，未知非null代码含空白/大小写/换行变体统一通用失败，null代码抑制孤立诊断。任务原15摘要保持，补识别实际读取/完整性/内联/来源停用6种；不修改数据库/解析器/worker诊断或其余DTO字段、分页筛选/状态机与授权。
- 新32unit/1类及1真实登录JWT/MySQL/Redis HTTP IT。66观察含5登录，31组历史版本/任务覆盖21认可、8未知、孤立/无错误各1；运营/管理员/获权客服读取、分页/失败/待审核筛选、逐份任务详情，匿名/FAQ-only/错误角色/暖缓存撤权拒绝、连接池满503与恢复均验。完整原始SQL行保留，来源version0、审计/模型新增0；不冒充31类实际provider故障。
- 最终同命令1246unit/195类、63相关IT/16类通过，03:42、14:02:08结束；35定向不累加。原清理64/上传40/来源69/发布27+31/重试50/调度34均回归，阶段终态独立，不混作新增脱敏HTTP。
- 1399复制输入前后无漂移，快照1382 Java/SQL/POM、额外17资源/config/seed单独hash；当前6自有Java+22迁移+3POM=31与11证据，两根HASHES_MATCH。4新增/2修改Java，无新迁移，V1–V22不变；前清理后无额外并行Java差异，其他模块内容仍只作上下文。见knowledge-failure-redaction契约/summary/snapshot-inputs及当日报告，系统Gate均NOT_EVALUATED。
- B06/B07继续部分完成。已定位下一项B08：回滚UI收集reason但API client仅发送expectedSourceVersion，后端请求亦无明确确认/原因字段，实际原因未通过此契约落审计；先核对高风险交互/审计需求再实现。UI、正式资料/provider质量、容量/多实例/G3/G4/P0仍待，无真实秘密/既有库操作/外部提交或部署。

### 2026-10-29 BE-B07 自有失败与停滞知识上传的明确清理

- 新增本人知识上传列表/详情/明确清理三入口，当前DB R3/R4/R6+knowledge:manage，管理员也不越owner；闭合指纹/确认请求、正Long/分页、no-store及实际OpenAPI。10分钟静默期/合法元数据/所有已知引用保护，ACTIVE登记文件不可清理。
- 短RC事务将过期UPLOADING转FAILED、创建唯一意图/审计/60秒token租约，防原上传恢复激活；HEAD/DELETE在实际SQL事务外且之前复核授权/指纹/引用/租约。每意图最多3次持久删除许可，预算尽后可确认缺失、无第4次DELETE；无自动清理worker。
- 真实JWT/MySQL/Redis/MinIO覆盖暂停实际PUT后的过期接管/旧token/上传恢复409、请求审计回滚、HEAD后撤权/新增引用、删除确认丢失、完成审计回滚及实际commit完成后确认丢失；自然重放0额外存储。逻辑Clock前移721秒，不冒充OS死亡或真实等待，最终检查至外部请求仍有窗口。
- 新清理64HTTP观察=63业务API+1OpenAPI，10意图/10完成审计/10 DELETED，原4ACTIVE/4对象字节hash保留，版本/任务/上传审计各4不变；HEAD31/DELETE端口10（3故意不执行/7实际委托），5次SDK夹具补对象/1次移除另记。上传旧40HTTP为前阶段，不能混写终态；worker关闭/模型0仅证明受理和清理。
- 新44unit/3类；最终固定副本1214unit/194类与62不同相关IT/15类通过，13:48:55结束。首命令1214/34后发现部分类筛选名不符，第二命令仅补缺失5类/28IT，不重复、不累加前两次44或首次2IT。新迁移IT验证V21→V22保留3文件/1引用、重复0、约束与81业务表。
- 1395复制输入前后无漂移；独立校验1378 Java/SQL/POM，额外17资源/config/seed单独hash；当前原工作区19自有Java+22迁移+3POM=44，10证据，两边HASHES_MATCH。其他21个库存/告警/履约Java差异不归本轮。见knowledge-upload-cleanup专用契约、summary/snapshot-inputs及当日报告，系统Gate均NOT_EVALUATED。
- V22纯追加意图表/约束与在线文件owner状态索引，不改V1–V21，无既有库迁移；发布DDL元数据锁/容量及回退保留历史仍须评估。B06/B07仍部分完成，下一项其他知识版本DTO原始错误脱敏与B08明确确认/原因，UI/正式资料/provider质量/多实例/G3/G4/P0仍待，无外部提交或部署。

### 2026-10-29 BE-B11 领取、发货当前授权与事务回滚

- 本聊天两个子代理分别推进claim/ship，父代理新增DB授权端口及集成；不接手另一聊天知识上传恢复/安全/迁移或共用target。当前ACTIVE非删账户+ACTIVE角色权限并集包含fulfillment:manage及order:read-authorized，显式自定义角色与跨角色组合可用；当前DB ACTIVE admin才全仓，目标仓仍ENABLED/当前映射，不信缓存admin。
- 两写服务RC/5秒，scope actor贯穿原订单动作/库存流水。领取写完订单状态/日志和shipment/items后、发货写完库存/流水/订单项/shipment/event及最后一仓订单迁移后，再查权限和目标仓；403使事实全回滚，原state/version/预留/重复tracking规则保留，trade核心/接口不改。
- 新36unit、启动18、最终架构5，共59不同定向通过；最终26IT(旧21/新5)通过18.068秒、13:15:16结束。首compile漏白名单已有TestAccessTokens在测试前停止；首54/26通过后架构1项发现测试auth-domain依赖，改中性probe与既有缓存helper、不放宽断言，再验5架构及同26IT通过；不累计52IT。
- 新5场景为MockMvc+真实签名Bearer/RBAC/Redis/MySQL：暖缓存撤任一权限/禁用账户角色、cached admin降权、自定义双grant仅本仓，以及领取/发货真实写后另一连接提交撤权403/完整回滚/恢复；旧双仓旅程/连接KILL恢复也回归。非实际登录/TCP HTTP，新增TCP/登录/模型请求均0，不并入旧122TCP。
- Git ef32ae7基线+前阶段自有依赖及本轮代码，1025独立输入无漂移、11自有源码匹配；fulfillment-authority-validation-20261029/专用契约/当日报告及原始日志归档。不是共享根全量；无新迁移/安全/真实库/provider或新提交推送。
- 最后检查到提交有窗口，REQUIRED可能继承外层事务；不推断任意晚到/多实例永久原子撤权。下一独立候选队列读取及timeline/event/mock-events当前权限，须先核对原合约；B11整项/P1/质量容量/UI/系统Gate未关闭。旧Embedding精确许可仍待原人类答复。

### 2026-10-29 BE-B07 知识上传暂存、原子登记与提交结果核实

- 上传继续原multipart路由/响应字段，移除调用方actor参数，当前DB R3/R4/R6+knowledge:manage贯穿预检/暂存/存储前/最终登记前后；FAQ-only和错误角色拒绝，额外获权客服可上传。成功no-store，路径ID正Long；实际空流和控制字符文件名拒绝，原10MiB/MIME/签名/内容hash规则保留。
- 修复旧FileObjectLifecycle.activate独立REQUIRES_NEW提前提交的问题：先短事务锁启用来源/查重/持久UPLOADING，存储put在实际SQL事务外，最终短READ_COMMITTED事务复核来源版本/权限，文件模块MANDATORY激活与版本、PENDING任务、KNOWLEDGE_VERSION_RECEIVED审计同提交。来源锁串行分配versionNo，不自动发布/不改来源版本。
- 失败先核实登记结果；只能锁定完全匹配的自有UPLOADING/FAILED元数据、排除所有已知引用并提交FAILED后，才在事务外删除自有对象。真实审计拒写、put后及文件/版本/job写后撤权、put期间来源状态/元数据变化均回滚/拒绝并补偿；不会删除ACTIVE或有引用的登记文件。
- 真实数据库完成commit后注入两次确认丢失：完整回执可查则恢复原202和已分配版本号；检查不可用则503但保留ACTIVE文件/版本/任务/审计/对象，随后同内容409不重复建任务。并发相同内容两次已暂存/put，202+409只登记一份，失败方仅清自身随机key；已登记原字节持续核验保留。
- 新40应用HTTP含5登录/2来源创建/实际私有MinIO预览；存储端口put12、delete尝试8/委托完成7，不等于SDK底层HTTP次数。最终12文件元数据=4ACTIVE+8FAILED，4版本/4任务/4上传审计、版本号1..4，5物理对象=4登记+1失败清理保留；模型预算/分块0、worker关闭仅证明受理，失败对象明确恢复继续待办。
- 最终不可变快照1134应用单测/188类及48相关IT/11类通过，02:46、2026-10-29 12:51结束；上传自身新增20unit/2类、1HTTP IT，其他库存/告警共享改动不归本轮。25定向、两次失败2IT、专项2通过和共享目录1134/48均不累加：两次失败为事务代理设桩和未先预热运营JWT缓存的夹具问题。
- 共享目录首轮虽全过，但期间其他模块测试输入变化，改在独立target不可变复制复验。1360复制输入前后无漂移；独立校验器覆盖快照1348 Java/SQL/build及当前工作区36声明输入（12自有Java+21迁移+3POM），其余12配置/测试资源/seed另作复制前后hash。两边HASHES_MATCH、8份证据，当前自有12与快照一致；不声称整个共享工作区停止变化。V1–V21不变，无新迁移/既有库迁移。
- B07继续部分完成：暂存/原子受理与谨慎补偿已验，下一项明确失败/中断知识上传的当前授权查看和恢复，保留静默期、引用/归属/审计及未知删除结果边界。其他版本DTO脱敏、B08确认/原因、UI/正式资料/provider/质量容量/多实例/G3/G4/P0仍待；无真实秘密/provider、外部提交或部署。

### 2026-10-29 BE-B11/B24 并发库存与告警当前授权

- 按人类明确并发指示，本聊天独占告警和库存服务/授权仓储/对应测试，两子代理分工、父代理集成；另一聊天继续知识上传与提交补偿。未改并行知识/搜索/安全/迁移或共享target。
- 告警当前DB ACTIVE账户/角色实际alert:manage前后复核，READ_COMMITTED/5秒状态与实际授权角色审计同事务，成功no-store；显式自定义grant保留，旧审计失败500/状态规则保留。库存当前DB权限和管理员身份、SQL仓库范围、调整/幂等重放写后与目标复核；缓存admin降权不全仓，原inventory:manage自定义授权契约保留。
- 70不同定向分阶段通过：普通单元47（告警24/库存23）、架构5、启动路由18。首轮14IT通过后发现实现额外角色门槛比旧契约窄，移除并补显式自定义角色真实HTTP，再仅复验库存12通过；不同IT仍14，不相加26。最后12IT 36.236秒，2026-10-29 12:48:47结束；首次父reactor缺子目录在测试前停止，改-f模块后成功。
- 最终适用TCP应用HTTP122：告警新47/旧36、库存最终39，库存初31不再相加、MockMvc不计TCP；模型0。四个真实JDBC读/写后独立连接已提交撤权点403及回滚、冷暖满池503/恢复、最终6告警审计/3CLOSED和4库存流水通过。
- Git ef32ae7普通基线叠加自有代码，HTTP1015输入前后无漂移，19自有源码匹配；见parallel-authority-validation-20261029、专用契约及当日B11/B24报告。不是当前共享根全量或P0 Gate。读取中途调仓不回溯已读列表，total/items非原子快照；最后复核至提交/响应仍有窗口，不推断多实例。
- 新切片尚未提交/推送；原Embedding具体补丁仍待原人类答复，不重复问。下一独立候选为B11领取/发货当前授权复核，先查并行归属；正式资料/provider/独立质量/容量/UI及P1仍待。

### 2026-10-28 BE-B06 来源管理当前授权、事务审计与私有预览

- B06/B07来源CRUD/列表/详情、版本列表和分块预览新增当前DB授权：ACTIVE未删除用户、ACTIVE客服/运营/管理员角色及活动角色授予的knowledge:manage。默认FAQ-only和错误工作角色带grant403，额外获权客服无需商品双权限；B08发布范围不扩大。
- 来源写入短READ_COMMITTED/5s事务先授权，保留规范化/乐观版本/接收版本后禁止改资料或商品归属，实际写入后再次复核同actor，再同提交KNOWLEDGE_SOURCE_*审计。create移除调用方actor形参，实际角色取当前SQL；审计保留身份/类型/商品/状态/版本及标题/描述SHA-256，不写原文，中文UTF-8摘要实际核验。
- 真实触发器拒写使创建/元数据/商品归属/停用四类503全回滚；停用失败连同任务/版本/错误/租约一起回滚。来源写后另一线程已提交撤权403回滚；并发停用200+409/一次审计。最终8来源审计、正常来源版本5/夹具来源2，管理员兼CUSTOMER仍记PLATFORM_ADMIN。
- 停用沿用同事务终止未完成任务/版本，并补清heartbeat_at；启用来源不会恢复预算或自动重启，明确旧任务retry才排队，次数1→2、版本仍FAILED。新夹具最终2来源/8来源审计/1重试审计，Embedding/Chat预算0、分块/Outbox/重建/清理新增0，worker关闭仅证明受理与状态事务。
- 私有预览Propagation.NEVER，解析前及返回前当前授权；实际内联解析委托器断言无SQL事务，读后已提交撤权403且无预览内容。来源/版本筛选与预览ID为1..Long.MAX_VALUE，非法0/负数/unsigned溢出400，写版本必须0..2147483646；成功no-store，SQL故障固定503。
- 首轮18专项中旧17通过/新HTTP1因实际安全白名单漏PATCH /knowledge/sources/*/status而失败403；仅补这一精确authenticated路由，新增匿名401/错误角色403后18专项全过。旧MockMvc补持久运营身份/明确关闭worker及provider/AFTER_CLASS清理，未引入生产审计删除接口。
- 最终同一命令1070应用单测/182类、47相关IT/10类全部通过，02:31、20:34结束；新增36unit/2类及1HTTP IT/69观察（5登录/2审计查询）。44定向与两轮18专项不累加，旧26/37/69IT并非本轮全量复跑。1331 Java/SQL/build输入前后无漂移，19本轮源码/6份证据一次HASHES_MATCH；配置/seed仅归档时hash，V1–V21不变，无既有库迁移。
- B06/B07保持部分完成：上传仍缺当前权限/审计且SQL事务包住对象存储，提交失败补偿边界需继续实现；版本其他错误DTO脱敏、B08确认/原因、UI/正式资料/provider/独立质量容量/多实例/G3/G4/P0仍待。下一项复核上传staging/最终登记/提交未知与补偿，沿用文件模块已有模式；无真实秘密/provider、外部提交或部署。

### 2026-10-28 BE-B08 知识发布当前权限与事务审计角色

- 依据功能分配B08 R4/R6，publish/rollback/disable现在要求当前DB ACTIVE未删除用户、ACTIVE商品运营/管理员角色及活动角色授予的knowledge:manage。FAQ-only、明确获knowledge权限的客服、错误角色带grant均403；B07客服任务权限不扩成B08发布权限，默认授权不改。
- 服务在真实ES验证前检查当前权限；验证仍在SQL事务外。最终activate/disable短READ_COMMITTED/5s事务在来源加锁前及版本/来源写入后、审计前再次检查；保留完整已验证快照比对、每来源单ACTIVE、旧版停用和来源版本CAS。
- 仓储接口移除调用方actorRole参数，审计使用当前SQL实际角色（管理员优先于运营），不再按缓存角色排序。真实审计拒写503回滚状态/时间/来源版本；真实ES验证后撤权403阻止提交，写入后另一线程已提交撤权403回滚整个事务。成功no-store，SQL依赖固定503，sourceVersion最大可更新值2147483646。
- 扩展真实FAQ发布IT新增31HTTP（3登录/2审计查询），并发停用200+409/一次审计；管理员兼有CUSTOMER角色仍记PLATFORM_ADMIN。新增4成功动作/4审计、4真实ES验证读取，Embedding/Chat新增0。先前27HTTP源版本3/审计3是前阶段快照，新阶段最终源版本7/审计7、ACTIVE/1物理文档/1分块/2历史引用。
- 最终同一命令1034应用单测/180类及26相关IT/6类全部通过，01:50、19:48结束；新增8unit、2直接仓储IT，既有真实HTTP扩展31观察。15定向/16专项不累加，之前37/69IT未全数重跑。1325 Java/SQL/build输入执行前后无漂移，8本轮源码/5份证据由独立校验器HASHES_MATCH绑定；配置/seed仅归档时hash。
- 无新迁移，V1–V21不变，隔离空库回放/重复迁移仍通过；既有业务库未迁移。当前权限是受理点复核，不保证撤权与提交永久原子，也不把ES验证和SQL提交变成分布式事务。
- B08改为部分满足：当前授权/审计/已有发布链已验，明确确认/原因与UI、正式资料/provider/独立质量容量/多实例/G3/G4/P0仍待。下一项B06来源CRUD/版本查询仍仅依赖缓存权限且写入缺少当前actor和同事务审计，继续补齐；上传的网络存储/补偿边界单独处理。本轮无真实秘密/provider、外部提交或部署。

### 2026-10-28 BE-B07 知识任务当前授权、生命周期重试与审计

- 知识任务列表/详情/retry保留knowledge:manage入口，服务逐次查询当前DB ACTIVE用户、ACTIVE客服/运营/管理员角色及活动角色授予的knowledge:manage。默认FAQ客服不自动增权；单独获知识权限的客服无需商品双权限，错误角色带grant仍403。暖JWT撤权、停用用户/角色均拒绝。
- retry使用5s READ_COMMITTED事务：授权→原失败状态/剩余预算→joined CAS校验启用未删除来源、UPLOADED/PARSING/INDEXING/FAILED版本、非DONE任务及当前次数→排队/清旧故障租约→再授权→KNOWLEDGE_INDEX_JOB_RETRY_REQUESTED审计同提交。真实拒写503及入队后另一连接已提交撤权403均完全回滚；并发202+409/一次审计。
- 不重置原累计预算或30/60/120秒退避，不改变来源/版本状态、不自动发布；排队后重复409。缺失/非知识/删除来源404；停用来源、ACTIVE版本、DONE及耗尽409。0/负数/unsigned溢出在version筛选/详情/retry均400，Long.MAX_VALUE仍可用。成功no-store，错误摘要仅返回固定允许清单文案，未知码转通用失败且不暴露存储原文。
- 新50实际HTTP含5登录、2审计查询，最终5排队/5审计、实际角色与trace/UTC毫秒nextAt一致，客服不增加audit:read。已耗尽仍3，版本9 FAILED/1 ACTIVE保持；新夹具关闭调度、领取端口0，模型预算/分块/Outbox/重建/清理新增0，仅证明受理排队。
- 最终同一命令1026应用单测/180类及37相关IT/9类全部通过；新增14unit/1类及3IT用例（新HTTP1、既有repository新增2）。20定向与两轮12专项不累加；真实发布27、调度34、耗尽33、商品重试30为当前独立回归，不宣称旧18/69IT全数重跑。
- 首轮12专项11过/1测试末尾误判常驻WorkerService应不存在；改为调度器不存在且claimBatch从未调用后12全过，再完成37全回归。声明1324 Java/SQL/build输入执行前后无漂移，9本轮源码、6份证据由独立校验器HASHES_MATCH绑定；V1–V21不变，配置/seed仅归档时hash。
- B07改为部分满足：任务授权/重试后端已验，上传/来源/版本其他入口当前授权仍待，UI/真实资料/provider/独立质量容量与G3/G4/P0未关闭。已确认下一项版本发布/回滚/停用沿用缓存身份且最终事务无当前权限复核，继续补齐。无既有业务库迁移、真实凭证/provider、外部提交或部署。

### 2026-10-28 BE-B05 旧商品任务当前授权与重试事务审计

- 旧/index-jobs列表/详情/重试现查当前DB ACTIVE用户、ACTIVE商品运营/管理员角色及catalog:manage/index-job:manage双权限，JWT入口仍index-job:manage。暖缓存撤权、带双grant但错误角色403；成功no-store，原筛选/分页/字段保留。
- retry短READ_COMMITTED事务先授权，校验原FAILED/关联DEAD/未耗尽及job-event类型/商品/版本/计数一致，更新两队列后再次授权，再写PRODUCT_INDEX_JOB_RETRY_REQUESTED审计。真实拒写503和另一线程已提交撤权403均回滚两队列。
- 审计actor/实际角色、请求trace、新次数/UTC毫秒nextRetryAt与响应及两队列一致；管理员查询可见4条，运营没有因此获得audit:read。并发202+409/一次增量和审计，排队后重复409。缺失/非商品retry改为契约404，状态不符/无或错配Outbox/耗尽仍409，不重置次数或30/60/120秒退避。
- 新30HTTP最终4队列对/4审计，次数2/2/2/1，耗尽仍3，模型预算/ES写端口0。worker关闭只证明排队注册，不宣称索引已完成；已受理事件也不因之后撤权自动取消，当前权限检查不是与提交永久原子撤权。
- 最终同一命令1012应用单测/179类及18相关IT/8类全部通过；新增6unit/1实际HTTP IT（30请求含3登录、2审计查询），旧MockMvc3例补持久身份与生命周期。13定向、8专项及首轮1012/18不累加，前一阶段69IT未全数重跑。1322声明Java/SQL/build输入执行前后无漂移，7本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V21未改，YAML/seed仅归档时hash。
- 首轮1012/18断言全过，但旧MockMvc容器销毁后缓存上下文仍调度审计worker访问旧DB；补无关worker/provider关闭、AFTER_CLASS清理及零审计worker断言后，同范围全复验，已知旧调度栈最终0。原日志/输入hash保留，正式结论绑定修正后源码。
- B05旧重试后端缺口已补，UI/正式保留/资料与质量容量、B07及G3/G4/P0仍部分完成。下一项知识任务源码也发现当前授权/审计与unsigned-ID边界缺口，先复核FAQ/知识管理角色范围再实施。本轮无迁移、真实provider/秘密、外部提交或部署。

### 2026-10-28 BE-B05 运营单商品修复、明确发布与恢复

- 新增产品路径/catalog/products/{productId}/index-repairs的预览/受理/历史/详情/取消/明确发布；当前DB ACTIVE商品运营/管理员及catalog:manage/index-job:manage双权限。六字段REPAIR只从路径取商品，四字段发布须PUBLISH_REPAIR，闭合JSON/no-store/独立OpenAPI；全量及其他商品路径任务404，不能借此执行全量或清理。
- 受理、worker领取/预留/READY、发布切换按持久任务实际operation授权。FULL/cleanup仍仅maintenance管理员；REPAIR可用原管理员维护权或独立运营双权限。单撤maintenance并不撤销仍有效的修复权限；原管理员入口仍检查维护权，停止新修复许可须撤回对应角色/catalog/index权限。
- 沿用已发布同契约源、目标唯一重算/其他向量严格复用、O(N)新代复制/全覆盖验证与明确alias发布，不改业务版本/不为其他商品自动付费补算。幂等/namespace锁/预算/审计保留；取消后的目标调用不退款。新操作审计记录真实PRODUCT_OPERATOR，不再硬写PLATFORM_ADMIN；历史收尾无当前活动角色时可空。
- 实际自动调度新增38HTTP：4运营任务（2成功发布/1READY后取消/1预留前撤权失败），新增本机Embedding2、删除端口新增0、手工worker0；业务版本4未变，原目标同版本损坏修复、非目标源内容保留、墓碑0调用，最终active12。切换前撤权保持PUBLISHING/alias6，管理员明确重新授权后恢复；并发同键一任务/一审计、审计故障回滚、范围404/历史游标均断言。
- 新V21仅加(namespace,repair_product_id,id)商品历史索引，INPLACE/LOCK=NONE；实际V20→21保留4旧全量/repair历史的范围/状态/来源/请求人/预算，EXPLAIN使用新索引，重复迁移0，80业务表。V15/V17升级/旧无契约任务终止也通过；既有业务库未迁移。
- 最终同一命令1006应用单测/179类及69IT/16类全部通过；新增27unit（service9/预留2/切换1/闭合controller15）、1个V20升级IT，扩展既有HTTP38请求。74定向及4专项IT不累加。1321声明Java/SQL/build输入执行前后无漂移，20本轮源码与16份证据经独立校验器HASHES_MATCH绑定；V1–V20不变，仅追加V21。YAML/seed仅归档时hash。
- 首轮74定向73通过/1Mockito重复设桩递归错误，改doAnswer后同74通过；首轮新IT编译AssertJ泛型歧义、0用例执行，局部变量修正后4专项与最终全回归通过。旧管理员53/预览19/删除32/核对20在新运营38之前，原模型8与新增2分列；历史active6/保留事实不是新阶段终态。
- 发布先迁移21并升级全部worker，再启用运营意图；旧worker会按旧管理员规则拒绝运营任务，不支持混合旧二进制。回退停用执行并保留索引/任务/所有代；小型EXPLAIN/LOCK=NONE不等于生产metadata锁/容量验收。SQL/ES非原子，不能撤回已许可在途网络调用；任意手工ABA/跨实例晚到边界仍待。
- B05继续部分完成：运营修复后端链已验，UI/正式保留/真实资料与独立质量/容量/多实例/全角色和G3/G4/P0未关闭。下一项核对旧index-jobs重试入口的当前DB授权与事务审计，保持普通失败重试和新明确重建的语义区分；无真实provider/秘密/外部提交或部署。

### 2026-10-28 BE-B05 商品实时索引版本对账

- 新增GET /api/v1/admin/catalog/products/{productId}/index-diagnostic，规范正Long、无query/namespace/generation覆盖，JSON/no-store和独立OpenAPI。当前DB ACTIVE商品运营/管理员角色及catalog:manage/index-job:manage双权限；带双grant但角色不符仍403，暖JWT撤权和ES读取后撤权均阻止返回。
- 独立返回businessVersion、confirmedProjectionVersion、当前ES源/外部版本及状态、活动读代/route revision/物理UUID；原商品详情esVersion继续是SQL确认值，不改旧外层契约。只GET productId/version/status，realtime，严格external=source+1；SQL确认2不冒充ES观察4。
- 区分VERSION_MATCH、MISSING_DOCUMENT、ABSENT_NOT_INDEXABLE、INVALID_DOCUMENT、VERSION_CONFLICT、ES_BEHIND、ES_AHEAD、STATE_MISMATCH；OFF_SALE墓碑不误算缺失。lastIncrementalSuccessAt仅为该商品跨代增量成功历史最大时间，不等同当前代发布/最后真实同步时间；失败和任务历史沿用index-jobs。
- 当前SQL/实际单一过滤读alias对齐，GET前后核对index UUID/alias元数据，返回前再次读当前角色/catalog/route。alias/商品/route变化409，依赖故障503与SQL商品不存在404分开；观察非分布式原子，VERSION_MATCH不证明完整内容、向量、刷新可检索或语义质量。
- 新HTTP28通过，实际读持久代3而非配置代1；明确关闭/重开隔离v3验证503及恢复。16次元数据端口调用断言无实际SQL事务；worker关闭/provider空，outbox/维护意图/审计新增0、SQL确认仍2。合成最小元数据和权限/商品/alias屏障为故障夹具，非正式搜索质量数据。
- 最终同一命令979应用单测/178类及14相关IT/7类全部通过；新增36unit/4类、1HTTP IT/28应用HTTP（含3登录、1OpenAPI）。36定向与首轮失败1IT不累加，之前67IT属于前一阶段、当前未全数重跑。1315个Java/SQL/build输入执行前后无漂移，13本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V20未改，YAML/seed仅归档时另记hash。
- 首轮HTTP1失败保留：前27观察符合预期，末尾OpenAPI因测试漏开springdoc开关返回500/NoResourceFoundException；仅补测试配置后随最终命令整链通过。Tomcat上下文关闭异常保留诊断，不宣称停机/生产时序SLA。
- B05继续部分完成：管理员全量/单品及发布/删除/人工核对已验，运营实时只读对账补齐；运营单商品重建授权/执行与UI、正式保留策略/真实资料与独立质量/容量/多实例/G3/G4/P0仍待。下一项先核对运营单商品修复的范围/版本/预算与既有增量重试语义，保持管理员全目录发布和删除边界；无既有库迁移、真实provider/凭证、推送或部署。

### 2026-10-28 BE-B05 原UUID缺失或替换的人工核对终结

- 新增GET /index-cleanups/{taskId}/reconciliation-preview与POST /{taskId}/reconcile，严格五字段physicalIndex/indexUuid/observedIndexUuid/observationFingerprint/confirmation=CONFIRM_ORIGINAL_ABSENT；observedIndexUuid即使为空也须显式null。当前DB ACTIVE平台管理员+maintenance:manage、JSON/no-store、闭合OpenAPI。
- REVIEW_REQUIRED或CANCELLED只有原UUID缺失才可确认COMPLETED/ABSENT_CONFIRMED；同名新UUID及其alias保留，关闭的原索引仍算存在。两次ES元数据读取、绑定任务/观察指纹、SQL任务锁与完整快照重检，重新批准可使旧观察409，SQL提交前再次授权阻止读后撤权。
- 完成和PRODUCT_INDEX_CLEANUP_RECONCILED审计同事务；触发器拒写可回滚后重试，并发相同确认只写一次审计。同证明自然重放先验持久审计，不再依赖ES；不同证明或普通worker完成无该证明409，重放仍复核当前角色。原requester/authorizedBy不改，实际确认人记审计actor。
- 不新增删除许可、计数、删除端口或模型调用，执行开关关闭也能核对。新增实际HTTP20（两个人工结论/两审计）及独立关闭worker HTTP4（含登录/一次审计）均通过；v5原对象受保护、v8替换且带alias仍保留，v7缺失。原删除32/预览19/修复53按先后阶段分列，旧保留事实不冒充后来夹具终态。
- 内部原13删除IT+新8观察IT共21通过，覆盖实际UUID替换、closed原索引、审计回滚、并发重放、读后撤权、重新授权竞态、两读之间创建新UUID及取消任务核对；新8项调用删除端口0，模型0/每日预算0，每项源历史3保留。测试会明确直接删除/重建/关闭隔离v2作故障夹具，不是生产核对入口发DELETE或OS进程崩溃。
- 最终同一命令943应用单测/174类、67IT/14类全部通过，新增12unit、8内部核对IT和1关闭执行开关的HTTP IT，另扩展既有修复HTTP20请求；定向21/33unit、20内部IT与2HTTP IT不累加。1303个声明Java/SQL/build输入执行前后无漂移，14本轮源码和13份证据经独立校验器HASHES_MATCH绑定，V1–V20均未改；YAML/seed仅另记归档时hash。
- 观察与SQL提交不是分布式原子操作，不保证此后物理名永远缺失、不撤回旧在途DELETE；结论只限原UUID的历史观察。正式保留策略、UI/商品运营角色授权边界、真实资料/provider与独立质量/容量/多实例仍待；B05/G3/G4/P0保持部分完成，无既有库迁移、真实provider/凭证、推送或部署。
- 下一项补PRD-06实际版本对账：现商品详情esVersion来自MySQL search_version，仅是已确认投影值；应独立读取当前读代ES文档并区分业务版本/外部版本/SQL确认值、缺失与依赖故障，运营只读授权独立核对，不扩大管理员全目录发布/删除权限。保留期限和真实数据验收不自行拍定。

### 2026-10-28 BE-B05 明确确认的旧代删除与未知结果恢复

- 新增/index-cleanups受理/历史/详情/取消/重新授权，六字段DELETE_INDEX严格确认一个源任务/物理名/UUID/新预览指纹，当前DB ACTIVE平台管理员+维护权限；请求幂等、对象UUID唯一任务、源/namespace锁与审计同事务，JSON/no-store及独立OpenAPI。执行默认关闭，未知/跨namespace/通配对象均不接受。
- V20新增持久意图、60s授权人/owner/token租约、独立心跳、3次登记窗口及累计数；SQL与ES分离。当前资格/UUID/所有alias/实际读代重检，源历史与审计保留，只有精确旧对象可删。登记是许可计数，不等于实际HTTP次数，登记后未发出也不退还。
- 未知响应/超时或删除后的SQL确认故障保持DELETING、30s延期；观测缺失可在旧授权人撤权后确认历史结果，不发新DELETE。新保护/权限/UUID变化或达到上限需REVIEW_REQUIRED；首次登记前取消自然重放一次审计，登记后409，取消任务可用新eligible预览明确重批。
- 内部13IT真实MySQL/ES，12原执行场景+1实际NULL完成结果/终态时间CHECK拒绝。代理真实转发DELETE后丢响应，观测1次实际DELETE HTTP，重领缺失确认不重复删除；请求/尝试/完成审计触发器、撤权/新管理员重批、UUID替换、旧租约、登记后未发送恢复及上限覆盖。显式principal/历史/alias/poll/租约/延期为夹具，服务重建不等于OS崩溃。
- 新增实际删除32应用HTTP，无额外模型，生产自动调度完成v2/v4两任务，11审计/3登记/3删除端口调用（一次因新alias保护）/两索引删除；独立心跳、并发同键、取消栅栏/重新确认、当前搜索3卡与1/3/5/6保留均断言。原修复53HTTP/8本机Embedding与只读预览19分列；预览保留事实在后续明确删除前成立，不扩称全流程终态。
- 最终同一命令931应用单测/173类及58IT/13类全部通过，新增23unit/13内部IT、扩展既有HTTP1类；此前34定向、混合14与补跑2IT不累加。1298声明Java/SQL/build输入执行前后无漂移，32本轮源码与12份证据由独立校验器HASHES_MATCH绑定；继承的其他配置用例包含在总数中，不归本轮新写。
- 首轮14IT中13通过/1夹具数字类型失败，实际重批任务已完成，JDBC Integer/Long改Number.longValue后补跑2IT通过；新IT Container导入和HTTP复合var两次编译0执行保留。V1-V19不变、V20空库/V15/V17升级到20/重复验证，80业务表，既有库未迁移；DDL/物理删除回滚边界和保留策略仍需正式评审。
- 下一项明确：REVIEW_REQUIRED遇到目标缺失/替换UUID时，目前resume要求新eligible同对象，仍需无新DELETE的人工核对终结入口。SDK只有按名删除，预读UUID/alias不是原子CAS；不支持并发手工同名重建/任意迟到请求。UI/商品运营角色、正式资料/质量/容量/多实例及B05/G3/G4/P0保持部分完成，无生产删除、真实provider/凭证、推送或部署。

### 2026-10-27 BE-B05 旧代清理候选与首次部署初始化保护

- 新增GET/index-cleanup-candidates，当前DB ACTIVE平台管理员+maintenance:manage，JSON/no-store、规范keyset、默认10/最大20，仅当前namespace已知任务目标。返回物理索引/UUID、候选指纹和逐项保护原因，不自动创建索引/切alias/改历史/调用模型或删除。
- 终态至少7天、索引存在且无任何alias，才可能候选；保护当前/配置/上一发布来源/在建目标/未决发布源与目标。SQL短只读快照后在事务外读ES，返回前复核当前授权、route/revision/活动意图和actual alias；变化409、异常/不一致503，不冒充可删。7天与一个上一来源是候选策略，尚非正式保留期批准。
- 实际清理预览19应用HTTP（含1OpenAPI，无额外登录/模型），与原修复53应用HTTP/8本机Embedding分开；在建READY3已实际保护。8天历史/缺失目标/外namespace等夹具下，2/4候选、3上一来源/5额外alias/6当前保护、7不存在且未创建；索引1..6保留、删除0。SQL revision漂移409、alias过滤故障/满池503、撤权403及恢复，48次spy远程读确认不在SQL事务内。
- 最终同一命令908应用单测/168类及45IT/12类通过，零失败/错误/跳过。新增15unit（预览11/初始化保护4），扩展既有1个HTTPIT，无新增JUnit集成类/总数；定向11/18和首轮独立HTTP1不累加。1272声明输入执行前后无漂移，14本轮/适配源码及1并行provisioner源码分别标注，9证据由独立校验器HASHES_MATCH绑定。
- 第一完整尝试904单测2失败、IT未执行：共享新增无条件初始化器强制依赖provisioner。保留首次部署能力，改为initialize-read-alias显式开关/默认关，持久路由或历史存在时不按旧配置初始化；缺少依赖不破坏调度，日志不带上游正文。并行ensureReadAlias helper保留，不归本轮原创；最初枚举导入编译/Mockito重设桩失败也保留。
- 不新增迁移，V1-V19未改、既有业务库未迁移，无真实provider/秘密/推送部署。实际清理受理/删除/未知结果恢复/审计、正式保留策略/UI/商品运营权限/质量/容量/多实例仍待，B05/G3/G4/P0保持部分完成。下一项继续做严格确认和可恢复的删除工作流，任何实际删除按具体对象范围授权。

### 2026-10-27 BE-B05 单品修复与同契约向量复用

- 新增严格/index-repairs预览及REPAIR受理，当前DB ACTIVE平台管理员/维护权限、规范ID/UUID、闭合七字段/独立OpenAPI、幂等跨全量/单品空间；任务详情增加operation/repairProductId，仍独立PUBLISH。
- 来源必须同契约已PUBLISHED。完整新代仅目标生成向量，其他在售商品核对来源业务/external版本与嵌入文本、合法向量后用当前SQL重组公开元数据，墓碑不调用模型；非目标失败不自动扩大付费范围。复制为O(N)，不是单行操作，目标已经花费不退款。
- 真实HTTP4件商品含3在售/1草稿，53应用请求（3登录/1OpenAPI）与8本机Embedding/Chat0。全量3调用、目标修复1、非目标损坏失败场景0、取消READY修复1、墓碑修复0；坏目标同版本向量在新代修复，业务4/external5不变，最终代6，旧索引保留、自动worker无手动调用。零调用复制失败特指目标排最后，不能泛化到已调用目标的顺序。
- V19纯前向DDL范围/来源FK/CHECK/历史索引，V15/V17到19/重复运行通过，旧行NULL保持全量。FK/CHECK可能扫描/锁，不承诺零停机；既有库未迁移、V1-V18未改。真实约束拒绝NULL错配与自引用。
- 当前同一命令893应用单测/165类及45IT（12类）全通过，新增13unit/1HTTPIT；定向39单测与此前3IT被覆盖，不重复累加。完整输入1264项在执行前后无漂移，29本轮源、8证据由独立校验器HASHES_MATCH绑定。既有并行模型设置用例包含在总数中，不全归本轮新写。
- 失败轮据实保留：两轮Mockito快照夹具、GetResponse泛型编译，以及新增仓储final导致真实Spring CGLIB启动失败（生产修复，非纯夹具）。完整回归未掩盖失败；参见product-single-repair契约/证据与当日单品修复报告。
- B05仍部分完成：商品运营角色范围/UI、旧代清理与正式质量/容量/多实例继续待；模型指纹不证明语义质量/同名权重不变，不支持同代混合不同模型或旧worker。无真实provider/秘密/外部提交/部署，G3/G4/P0不关闭。下一步准备旧代保留/清理的只读候选核对，实际删除必须另有具体范围授权。

> 文档版本：v1.2（独立评审闭环版）  
> 编制日期：2026-09-15  
> 文档角色：后端负责人、数据库负责人、项目执行负责人  
> UI 唯一基线：`/Users/ahs/Documents/毕设/mall-ui-prototype/`  
> 技术与范围最高基线：`/Users/ahs/Documents/毕设/docs/01-任务与开题/毕业设计任务说明书.md`
> 本版变更依据：`/Users/ahs/Documents/毕设/docs/05-评审与报告/后端实施计划独立评审报告.md`

## 1. 文档目的与执行规则

### 2026-10-27 BE-实验准备：离线检索指标（18:07验证）

- Embedding超时限定补丁尚无人类答复，未应用保护文件/新路由，未重复91定向或预备HTTP。独立实现backend/tools/retrieval-eval/score_retrieval.py，对应7.4实验指标准备，不是B19评测管理API或正式80条数据完成。
- 来源级二元Recall@5/观测排名窗口MRR/NDCG@K；同来源分块首次得分、保留原rank，不把无期望来源计满分。依赖失败单列，成功有标注宏平均与故障计零服务调整值并列；明确分母/贡献轮次，预热不混入正式中位数/min/max。冻结数据/索引/模型/Prompt/参数hash及单BM25/KNN/RRF，重复trace或缺失样本拒绝。
- 首23工具测试通过后补强检索器绑定及2用例，最终25/25通过（0失败/错误/跳过，0.008s），按25不同用例计、不计48。实际CLI仅2人工排名样本、1预热/3正式；成功Recall中位数0.5与失败计零中位数0展示分母差异，不是实际检索质量/独立实验。初版输入/输出保留，最终另存不覆盖。
- 输入仅工具inputs内有界普通JSON，输出仅day65/evidence新文件，拒绝越界/符号链接/覆盖；测试仅保留新合成临时文件，未删除。无网络/DB/provider/Maven/Docker/前端或并行源码操作。retrieval-metrics-tool-validation-20261027保存25逐例、工具/文档归档hash及两份样例输出hash；未创建运行前隔离快照，不据归档hash声称持续根保证。
- 下一项需正式80条分层标注/20%独立复核、固定实际资料/参数与经具体授权的运行/脱敏导出；当前没有真实导出器、生成/拒答质量指标或正式provider调用。gate/formalDatasetReview均NOT_EVALUATED，P0/G4/G5不关闭；保留Embedding具体问题待答复、不重问/扩大旧许可。B05仍归另一聊天，其全量HTTP命令最终结果待归档，不接手或复跑。

### 2026-10-27 BE-Day 60 B21 Embedding请求超时候选（13:51编译，待限定补丁批准）

- 新固定model.embedding-request-timeout管理/版本审计/独立读取端口，当前DB ACTIVE管理员/config权限、严格confirmed/expectedVersion/3..60整数秒，缺ACTIVE精确部署默认/坏值DB503；候选消费者每次新尝试读超时，预算/发送前拒绝坏设置，保留connectTimeout/模型维度批次/重试/预算及协议，不追溯已构建请求。
- 首73中70通过、3新消费测试Mockito嵌套桩错误，修夹具后仅补失败3通过（2.138s、13:50:30）。最终73不同用例新19/旧54，不计76/非首轮全绿，规则未放宽/通过项未重复。预备新HTTP IT候选编译1.421s/13:51:15通过，实际IT/应用HTTP/模型HTTP0，不能挪用旧Chat测试。
- 新7Bean后另跑主应用启动/安全18通过（8.672s、13:53:57），73未重跑，跨阶段91不同定向，实际HTTP仍0；追加embedding-timeout-candidate-startup-20261027、969输入，不改原73证据hash。
- 7新main/2管理unit/1预备HTTP IT已写，保护Embedding客户端/管理GET-POST四行仅在独立候选快照；embedding-timeout-consumer-route-proposal.patch已提出一次具体许可问题，当前待答复，不扩展旧Chat/AI入口许可或重复问。证据embedding-timeout-proposal-validation-20261027、候选契约/当日待批准报告/矩阵同步，966初始/968预备普通输入、2保护根未改。
- 接续待具体许可后最窄应用，再审查/审批新隔离环境及清理执行真实HTTP；不提前报生效/系统完成。订单支付保留时长现按created_at全局cutoff，动态改值可能影响旧订单，本轮未改该核心/迁移。并行B05保持只读、不共用target，不自动提交/推送；B21/正式provider资料/独立质量/UI/容量/多实例/全角色仍待，P0未关闭。

### 2026-10-27 BE-Day 60 B21 AI入口开关闭环（12:46/12:47验证）

- 用户对assistant-entry-consumer-route-proposal.patch明确“允许这份限定补丁”，两RAG Controller接线已应用；精确公开GET两行/管理GET-POST四行已在共享安全中，保留另一聊天/admin/ai规则，不再重复待批准状态。固定assistant.entry-flags管理/原子审计/公开三布尔与问答、导购、游客入口消费已接通；关闭新POST含幂等重发，保留已接受流/所属GET回放历史/状态重置。
- 原Oct26候选30不同逻辑用例（初1架构测试包错误后只补11）保留；本轮当前普通源码启动/安全18通过、新IT首轮1/1，61应用HTTP含5登录+3本机合成Chat分列。跨阶段48定向不是当前全量，30未重跑新B05。IT23.422s/Maven24.871s、12:47:26结束；启动12:46:07结束，未重复旧728或媒体HTTP。
- 实际持有流时关问答仍完成；问答关而导购显式清预算预览/确认成功、轮次0，导购/游客关而登录问答可用；全关仍历史/回放/重置，外人404。最终消息6/trace3/引用3/轮次提交0、ChatUsed3/Embedding0；并发200/409、4版本/4审计/1ACTIVE、严格参数、当前DB撤权夹具403、坏配置/满池503及审计回滚恢复通过。检索/知识为合成fixture，非真实ES/正式provider或完整导购质量。
- 上次环境验证请求中断、原tmp消失且无执行结果，未重造；当前新建948输入快照含捕获B05/V17/V18，949声明与3证据一次HASHES_MATCH，14自有Java/两YAML匹配。见assistant-entry-settings-*20261027、契约/当日闭环报告/矩阵；不是持续共享根/B05执行/全后端Gate，未编辑迁移、前端或并行实现/共用target。
- 下一项按B21核实其他参数真实消费者并选择独立缺口，不再重复入口实现/同一许可。配置读与后续动作非原子切换，不回溯取消已准入；能力不等于健康/全局模型停用。正式provider资料/80独立质量/UI/容量/多实例与全角色系统仍待，B21/G5/P0保持部分完成，不自动提交/推送。

### 2026-10-27 BE-B05 管理员HTTP与自动重建发布闭环（14:27验证）

- 新增/index-rebuilds预览、keyset历史、详情、REBUILD受理、confirmed取消、PUBLISH发布六操作，限定URL GET/POST与方法维护权限，应用层逐次DB ACTIVE平台管理员复核。闭合JSON/重复字段/尾随值/规范UUID-ID/有界分页及JSON/no-store，独立OpenAPI模型/bearer，保留其他后台规则。
- 真实登录JWT：维护grant但非平台role仍403；实际维护授权撤销/恢复、数据库池耗尽503/恢复、输入400/未知任务404/并发和状态409均验证。23商品/主图/SKU经HTTP创建，自动worker构建中模型阻塞时心跳续约/HTTP可响应，取消自然重放不退额度；下一请求分配第三代，23行READY后须明确PUBLISH，自动跨20项确认全部分项并切alias。无手动worker调用，只有初始部署alias夹具。
- 新HTTP记录80应用请求（含3登录/1OpenAPI）+1本机存储GET，6Embedding/1Chat本机。图片/搜索/导购读取新代，普通更新只写持久新代、旧seq_no不变，下架后真实版本6 tombstone/当前检索导购隐藏。发布不新增向量，旧索引保留。
- 实际发现并修复NULL品牌JDBC误读0导致FK500、ON_SALE通用编辑缺失Outbox；现在NULL保留，编辑与PRODUCT_UPSERT同事务，真实拒写触发器下503且内容/版本/事件全回滚。DRAFT/OFF_SALE编辑沿用旧策略，历史未投影编辑不自动追溯计费。
- 当前同命令880应用单测/163类+44IT全通过，Maven8m27、14:27:19结束；新16unit/1IT，目标33/38及前一绿5IT不累加。880含15并行Embedding超时新增用例（另10源），不全归本轮；并行HTTPIT未选择。原商品编辑4而非按@Test字符串误数的5。
- 失败逐轮保留：分页空游标/初始guide revision夹具、OpenAPI形状校验、真实商品编辑500（生产修复，非夹具）；新单测accessor编译错误0执行后修正。product-rebuild-http证据1254输入/10证据HASHES_MATCH、11本轮源，API7.24/迁移追踪/矩阵/报告同步。多个HTTP类末AsynchronousCloseException与上下文关闭一致，断言通过，不推生产SLA。
- **B05仍部分完成**：全量管理员HTTP/自动调度链已验，单品修复、UI/清理和正式质量/容量待；V17/V18未改、既有库未迁移，无真实provider/秘密/推送部署，G3/G4/P0不关闭。接续按真实单品范围/成本和严格版本语义实现修复，不用全量付费或简单重投递冒充。

### 2026-10-27 BE-B05 内部明确发布/alias恢复/版本确认（13:24验证）

- 内部requestPublication需PUBLISH及详情代际/契约确认，逐次当前DB平台管理员+maintenance:manage；namespace/job锁下先PUBLISHING与publisher/审计，重复自然重放、变更409。撤权阻止新切换，另一当前管理员可明确再授权并使旧SQL租约失效，保持未知ES结果可恢复。
- 60s可恢复发布租约/owner/token/publisher、独立心跳、5s SQL事务及期限；源/目标单一正确filter/nonwrite/no-routing alias检查，已存在目标mapping验证，manifest逐项及当前目录版本/状态/external+1覆盖，不只比较数量。原子remove source mustExist+add target，旧请求在第三代发布后不能添加回旧代。
- ES切换后才激活DB并清building，保持PUBLISHING活动namespace槽直到分项search_version GREATEST/安全业务版本确认及最终审计完成；SQL拒写回滚不半确认。未知响应/依赖故障保留PUBLISHING、30s延期；实际alias已target时不受旧publisher撤权/provider配置阻断，不新增向量。旧索引全部保留。
- 当前同命令849应用单测/159类、37IT全通过（发布13/执行10/增量6/路由5/迁移1/真实V17存量升级1/导购1），新19unit/14IT。目标53及初21不重复加计；一次初编译工作目录错误未执行测试，随后backend编译通过。最终Maven6m47，13:24:39结束。
- 发布13场景实际MySQL/ES/本机Embedding16/每日预算16（含回填与两次普通增量，发布本身0模型调用），14任务最终PUBLISHED。真实代理转发1次ES切换后丢弃HTTP响应，观测alias新/DB旧后恢复；真实激活/确认拒写、撤权再授权、过期token、并发、同数量错误manifest版本及READY后新行/版本变化均验证。显式poll/principal/SQL故障夹具，service重新构造不等于OS崩溃。
- 旧执行另9Embedding/9预算/应用HTTP0；导购155应用HTTP及45Embedding/15Chat另列。关闭上下文附近Tomcat AsynchronousCloseException保留日志hash，155HTTP断言通过，与关停一致不推断生产SLA。product-rebuild-publication证据1240输入/4证据HASHES_MATCH、20本轮源，849含并行设置不全归本轮；V17/V18未改/既有库未迁移，无真实provider/秘密/推送部署。
- **B05仍部分完成**：当前内部READY→PUBLISHED链已验，严格管理员HTTP/JWT/自动调度全链及单品修复接续，正式数据/质量/UI/容量待。付费回填maxProducts与当前目录检查10000上限区分；混合旧writer/任意并发手改alias不支持，G3/G4/P0不关闭。

### 2026-10-27 BE-B05 内部受理与分批重建到READY（13:00/13:01验证）

- V18为V17前向纯DDL扩展契约hash、重试时间及未来发布字段，NULL旧契约不能悄然执行；MySQL8.0.36空库/旧数据升级到18及重复运行通过，79业务表。既有/共享库未迁移。
- 内部preview/request/detail/cancel逐次复核DB ACTIVE平台管理员及maintenance:manage；namespace锁下二次幂等查询、任务/代际绑定/审计原子，失败代不复用。同键同内容重放，变更409；历史重放仍要求当前授权。
- 默认关闭，分批主键扫描全部现存商品含tombstone；每件模型调用前持久预留maxRetries+1，失败/取消/崩溃不退款，每日预算仍按实际HTTP尝试独立约束。60s owner/token租约、独立心跳及批次期限，正常批末释放后续游标继续，遗留过期owned任务失败、不自动重复付费工作。READY不动alias/search_version，取消与分项/游标受栅栏。
- 最终新执行10/旧worker6/路由5同命令21IT通过；迁移1在此前混合失败命令中单独通过，导购1后续通过，最终23不同IT分轮。完整830应用单测/157类通过（新31；目标36含5架构不重复），含并行AI设置不全归本轮。初10IT夹具商品数误9应12，次7IT unsigned Long/Integer断言失败；仅改测试，未掩盖失败轮。
- 新执行10场景实际MySQL/ES+本机合成Embedding HTTP9/每日预算尝试9，应用HTTP0；12行/11tombstone到READY，旧alias/_seq_no/search_version不变；真实模型中取消、撤权停费、重试超限、审计/分项拒写回滚及并发同键有证据。显式poll和principal/目录/撤权/过期为夹具，不是管理员HTTP/JWT/自动调度。
- 当前导购155应用HTTP、45Embedding/15Chat本机另列。product-rebuild-execution证据1227输入/3证据一次HASHES_MATCH、25本轮源另列，契约/迁移/追踪/矩阵及当日报告同步；不含原始配置/秘密/外部提交/部署。
- **B05仍部分完成**：明确发布/真实alias覆盖检查/未知结果恢复/版本确认、严格管理员HTTP全链及单品修复接续；保留旧索引、不SQL回退，G3/G4/P0不关闭。

### 2026-10-27 BE-B05 重建代际/双写底座（00:42/01:03验证）

- V17纯DDL新增重建任务/持久代际/分项三表，旧表/历史不回填；活动namespace/目标代唯一约束，代际/维度/限额CHECK。无状态沿用配置代，有状态以持久active为准，维度不符拒绝；增量同一向量先building后active，tombstone同序无模型。
- 未发布building异常可单条SQL失败任务/清绑定并继续active；PUBLISHING不能放弃后只写旧代。真实ES同版本不同内容冲突、错误mapping、SQL拒写双表回滚、失败代不复用及新service读取持久代均补证；代际切换为SQL夹具，不当作实际alias发布。
- 目标12单测/12IT通过，随后全793单测/导购1IT通过；最终793/13不同IT分轮，不重复目标12。新9单测/5IT，旧worker6/迁移1/导购1，155HTTP、45Embedding/15Chat本机。V2→V14→V15→V17、79表/旧媒体消息/重复运行通过；初测试Container导入编译失败未执行，日志保留。
- product-rebuild-routing证据1206声明输入/2证据归档HASHES_MATCH，11本轮源绑定；793含并行模型设置不归本轮新写。全回归17m58，测试上下文/方法外耗时未定位，不推断生产SLA。契约/执行计划、迁移登记/追踪/B05矩阵/报告同步；既有本机/共享库未升级，无真实provider/秘密/外部提交/部署。
- **仍非完整重建**：尚无受理API、分页执行/调用前限额、明确发布/未知结果恢复、当前DB管理员/幂等审计闭环。接续实现这些链路，再做完整HTTP与单品修复；所有writer需route-aware后才启用，混合旧二进制/旧应用直接回滚不支持，旧索引不自动删除。B05/G3/P0继续部分完成。

### 2026-10-26 BE-Day 60 B21 AI入口开关候选（23:12编译，待限定补丁批准）

- 新assistant.entry-flags管理/公开布尔投影/版本审计实现及拟议消费者补丁，目标独立问答/导购/游客开关。只拒绝对应新POST（含幂等重发），保留已接受流/GET回放历史/状态读取重置；默认保留既有入口行为，非模型健康。本轮不扩大为MCP/P1或首页推荐控制。
- 初30中29通过，跨模块接线测试误放admin包触发1架构失败；归bootstrap后新输出目录只跑接线6/架构5共11通过，最终30逻辑用例不重复计数，保留规则/原输出无删除。拟议HTTP测试23:12编译通过，实际集成/应用HTTP/模型HTTP均0，不提前计验收。
- 只在保留22:03基线的独立快照验证，B05/V17不纳入；共享RagChatController/RagGuideProposalController及本轮6行安全匹配未应用。assistant-entry-consumer-route-proposal.patch已异步请求具体人类批准，当前待答复，不重复问/扩大旧许可。证据assistant-entry-proposal-validation-20261026.json、候选契约/当日待批准报告/矩阵同步。
- 获具体许可后才应用入口补丁，再对新MySQL/Redis/本机Chat/合成检索及正常新状态清理逐项审批运行。当前不能宣称开关已生效，P0未关闭，不提交/推送；前端静态联调报告中版本/热词描述与当前POM/脱敏设计有差异，系统Gate引用前仍需实际请求和构建绑定证据，未据该报告关闭后端验收。

### 2026-10-26 BE-Day 60 B21 Chat请求超时发布（22:01/22:03验证）

- 新固定非敏感model.chat-request-timeout，GET/POST chat-timeout-settings、严格confirmed/expectedVersion/3..60整数秒、当前DB管理员/config权限、版本历史/原子审计；仅缺ACTIVE部署默认，运行时独立事务读取。用户明确“允许这份限定补丁”后，只接Chat适配器超时端口与精确GET/POST四行，不改协议/重试/额度/流读取或连接建立限额，无迁移。
- 首48中44通过，4消费模拟地址被既有HTTPS策略拒绝，改测试地址后仅4补跑通过；主应用18另轮通过，共66不同检查，非首轮全绿/全量，旧728未重复。新IT首轮1/1、34应用HTTP含4登录+4本机Chat HTTP分列；33.640s/Maven36.154s，22:01结束，主应用22:03结束。
- 同一3.4s响应头延迟：默认6s成功3422ms→发布3s超时3017ms→提高4/5s成功3410ms。SSE即发头/3.3s后正文在请求超时3s下仍3309ms DONE，证明非全流期限；在途请求不回溯改，设置/额度/HTTP非分布式事务。实际ChatUsed4/Embedding0，坏设置未增加请求/额度；并发200/409、审计回滚、权限403/依赖503恢复，3版本/3审计/1ACTIVE+2RETIRED通过。
- 934兼容基线输入/932声明一次SOURCE_CHANGED仅并行B05两生产文件，3证据/13自有Java/2YAML匹配，V17及声明外B05新文件不纳入，不宣称根/全量通过。证据chat-timeout-settings-*20261026、契约/当日Day60报告/矩阵同步；无共享target/env/认证/前端，不自动提交。
- 下一项核对B21功能开关或其他参数真实消费者/默认状态，保护文件/新路径继续具体审阅许可，不扩大已获批准范围。SSE全流期限、Embedding参数、UI/正式provider资料/独立质量/容量/多实例/全角色仍按事实待验，P0未关闭。

### 2026-10-26 BE-Day 60 B21模型调用上限版本发布（21:22/21:24验证）

- 实际核对B21此前仅额度快照接后端，参数发布/历史仍前端本地，sys_config表可承载不等于管理链已实现。本轮补固定非敏感model.daily-call-budget：GET/POST model-call-budget-settings、严格confirmed/expectedVersion/两整数、当前DB ACTIVE管理员/config权限、递增版本/最多20历史/同事务审计，无迁移/任意键/密文读取。
- 生产每日预算通过共享端口每次独立READ_COMMITTED读当前上限，缺ACTIVE才部署默认，DB/坏文档503。原Redis计数/UTC窗/TTL保留，发布不清已用数，0和降低上限生效；配置读取/Redis准入非分布式事务，不回溯取消已读取/在途请求，不是费用预算。
- 首轮33定向（新18/旧15）、新增依赖后主应用启动安全18另轮通过，51不同检查，旧728未重跑。新1IT首轮64应用HTTP/4登录、内部consume门禁，24成功版本/24审计/1ACTIVE+23RETIRED/历史最近20，已用1/2保持；并发200/409、审计拒写回滚、当前权限夹具403、坏配置/满池/Redis暂停503恢复通过。IT30.616s/Maven35.427s、21:22结束，主应用21:24结束。
- 922普通输入/920声明与3证据一次HASHES_MATCH，2YAML/13自有Java匹配，无共享target/env/认证/前端。用户具体委托“帮我决定，怎么安全怎么来，”后仅应用GET/POST四行路由，不扩大权限范围；证据model-budget-settings-*20261026、契约/当日Day60报告/矩阵同步。
- B21其余功能开关/超时/检索参数持久发布及消费者仍未实现，前端本地发布未改；下一项核对独立参数与并行范围，必须证明实际生效，不只存配置。正式资料/provider、独立质量/容量/多实例与UI/全角色仍待，P0未关闭，不自动提交/推送。

### 2026-10-26 BE-商品ES已写/SQL未确认的进程重放（21:17验证）

- 新ProductPostWriteCrashHttpIT用合成商品FOR UPDATE行锁阻止SQL确认，放行实际ES写入并确认search可见业务4/外部5、search_version3且任务未终止；锁内实际终止worker/waitFor，再rollback释放，无业务UPDATE或租约/次数/时钟改写。
- 新JVM原60s期限前ready，506次检查不抢占；到期同事件/job新owner/token/count1恢复。SQL推进4并成功，ES全部source/非空seq_no/primary_term/外部5不变，支持严格external冲突read-back的REPLAYED（未独立统计传输409）。确认滞后不等于不可查询：ES有效且实时SQL资格通过的卡片仍可读，后台search_version是进度而非门禁；知识发布后引用1、回放/历史无新增模型、下架5及旧计划保留通过。
- 首轮新1IT通过（98.777s），26应用HTTP、8Embedding/2Chat本机；历史728/30及旧进程用例未重复。仅一测试新增，启动支持复用，无本轮生产/默认配置/迁移修改，契约/API7.17精确措辞+7.23/矩阵/报告同步。
- product-postwrite-crash证据1177输入/2证据归档HASHES_MATCH；含并行模型预算新增/既有源码变化不由本轮验收。收尾SOURCE_CHANGED仅并行ModelBudgetSettingsHttpIT，本轮测试/两证据保持，见closeout，原快照不覆盖；归档筛目录修正无测试重跑/证据覆盖。
- 接续回P0矩阵B05单品/全量重建执行缺口，先核对契约/版本代际/成本与并发；当前一次受控窗口/顺序重启不代表多实例/任意迟到写入/整个API故障。正式provider资料/UI/独立质量/容量/全角色仍待，Day54/G4/P0继续部分完成。

### 2026-10-26 BE-商品worker实际进程死亡/投影恢复（21:08验证）

- 新ProductProcessCrashHttpIT首商品JVM在版本4 Embedding等待中实际强制终止；第二JVM原租约前ready，489次检查未提前抢占。默认60s期限保持，无SQL时间/次数改写/worker直调；到期后同Outbox/同job新owner/token，两表重试均1，放行前search_version仍3。
- 独立API/知识宿主持续运行，真实知识上传/索引/发布完成，商品投影前仍0候选；恢复业务v4/ES外部5，导购真实卡片与1引用/回放/历史成立。新下架v5自动投影、当前0候选且旧历史保持。最终3PUBLISHED事件/4成功任务/总重试1，无重复任务。
- 初轮测试误将ES外部版本与业务版本相等而失败；按既有v+1协议分别断言后同1用例通过（98.4s），失败/重复不计。26应用HTTP、8Embedding/4Chat本机；728/30旧IT及知识进程用例未重复。仅两测试/支持源新增，无生产/默认配置/迁移变化；子进程清环境/生产classpath/target内合成配置与log，只操作自建Process。
- product-process-crash证据1165输入/2证据归档HASHES_MATCH，相对知识进程快照仅两本轮源新增、既有源不变；失败/最终JUnit及两轮/子日志hash留档，契约/API7.22/矩阵/报告同步，不声称并行功能或系统Gate。
- 下一项ES写入后、SQL确认前进程丢失的幂等重放/版本一致性；当前仅Embedding前一次死亡/顺序重启，非同时多实例/连续崩溃/迟到写入/整个API故障。默认时序/容量、正式provider资料/UI/独立质量/全角色仍待，Day54/G4/P0部分完成。

### 2026-10-26 BE-知识worker实际进程丢失/重启（19:49验证）

- 新KnowledgeProcessCrashHttpIT运行两独立worker JVM，首个在Embedding等待中实际强制终止/waitFor确认退出；第二个在原租约到期前ready。保持默认60s租约，无SQL时间/次数改写或worker直调，477次到期前读检查旧owner/count0不变；第二请求不早于存储UTC期限，同job新owner接手，重试1。
- API宿主知识worker关闭、商品worker自动投影。业务均真实HTTP；崩溃时发布409，恢复1job/1chunk/1ES文档，版本仍INDEXING，明确publish后才1引用；回放/历史不新增模型。子进程清环境、仅复制入口+生产classpath，home/temp/合成配置/log均target内，只停止自建Process，清理经JUnit确认。
- 首轮新1IT通过（100.482s），25应用HTTP、8Embedding/1Chat本机；历史728/30IT未重复。本轮仅两测试/支持源，无生产/默认配置/迁移变化；knowledge-process-crash证据1163输入/2证据归档HASHES_MATCH，既有源相对上一快照不变，额外并行AlertLifecycleHttpIT不声明验收。契约/API7.21/矩阵/报告同步。
- 一次知识Embedding前死亡/顺序重启且API宿主活着，不替代同时多实例、连续崩溃耗尽、整个API故障或迟到ES写入。下一项商品worker真实进程丢失与同版本投影恢复；默认时序/容量、正式provider/资料/UI/独立质量/全角色仍待，Day54/G4/P0部分完成。

### 2026-10-26 BE-Day 60 平台告警操作与审计HTTP（19:45补证）

- 新AlertLifecycleHttpIT补确认/关闭真实业务链，生产main/配置/迁移/安全未改。实际登录/JWT/DB权限→三告警状态→6审计；并发确认200/409仅一成功审计，重复操作不增。工作台计数3→3→2→1→0与待办同步，初始告警为合成夹具非自动监控生成。
- 仅948103审计插入拒写，确认/关闭状态与时间同事务回滚；预期500脱敏ERR-017、故障恢复成功。暖授权满池503不改状态/审计，恢复可关闭，不冒充真实断连、未知提交或进程死亡。
- 首轮8定向通过（告警3/模块5）；新IT两轮测试预期错误（400误写422、无符号BIGINT类型比较）保留，修断言后仅该IT最终1/1、36应用HTTP/3登录，IT17.177s/Maven19.330s。前11/16请求不计通过，8检查及旧728未重复。
- 908普通输入独立当前快照，907声明与3证据一次HASHES_MATCH、默认YAML/新IT匹配，无共享target/env/认证/前端。证据alert-lifecycle-*20261026及当日Day60报告；并行知识租约另由对应聊天闭环，未接手/代审批。下一项按P0矩阵补真实操作/审计或正式验收明确缺口，不重复此专项，G4/P0未关闭。本轮不自动提交/推送。

### 2026-10-26 BE-知识索引过期重领预算（18:33/19:35分轮验证）

- 修复知识RUNNING过期重领不计retry_count而可无限重领：过期重领消费已有预算，耗尽单条SQL将job/version一起FAILED、固定KNOWLEDGE_LEASE_EXPIRED并清租约/心跳/期限。PENDING/RETRY_WAIT不重复扣次数，领取清next_retry_at；默认3次/60s租约/依赖退避不变，无迁移。
- 新MySQL7项含精确到期/连续耗尽/零预算/禁用来源/并发只扣一次/旧owner拒绝与新owner完成/触发器拒写原子回滚/依赖和过期共用预算。旧Repository两项夹具错指ACTIVE版本，改自有未发布版本并补ACTIVE排除，保留生产资格门禁。
- 初始新6红例；生产修复后新6/完成13通过但旧夹具2失败，首命令整体失败原样保留。夹具修正后728全量单测/Repository9整体成功；加第7混合用例后新7/HTTP重试1整体成功，生产未再变。最终30不同集成分轮组合（完成13来自首整体失败命令中通过class），不称单次30整体通过、不重复计数；728含并行媒体单测，不归本轮新写。
- HTTP回归27请求、10Embedding/2Chat本机，各503/真实30s退避正常恢复。knowledge-lease-recovery证据1160输入/2证据归档HASHES_MATCH，142单测class及全部日志/JUnit hash留档；一生产Repository/两测试变动，契约/API7.20/矩阵/报告同步，无正式秘密/外部提交或并行媒体验收。
- **边界/下一项**：MySQL租约使用逻辑时间，未杀进程/实等60s；下一项真正worker进程丢失、重启过期抢占。多实例/迟到ES对账、默认时序/容量、正式provider资料/UI/独立质量/全角色待补，Day54/G4/P0继续部分完成。

### 2026-10-26 BE-Day 65 主应用全量单测快照（17:57补证）

- 捕获主应用全部默认单测142类/728不同用例最终通过，0失败/错误/跳过；默认命名143候选中1无注解helper，执行类逐项匹配无遗漏。149非IT测试/helper，108 IT源码不复制/不执行，不声明全测试源码或mall-ops-mcp/reactor全量。
- 首次728中727通过，1项因快照漏application-dev.yml错误；检查仅普通日志/开发配置，YamlPropertySourceLoader不激活dev或跟随.env导入，未复制.env。补资源后仅跑该1项通过，原失败保留，不计729不同用例，不是首轮全绿；业务/测试Java与断言未改。
- 1056最终普通输入/1052声明源码与3证据一次HASHES_MATCH，4配置/合成JSON资源独立匹配。单测新TempDir/服务暂存删除及字体缓存具体批准，java.io.tmpdir/pdfbox.fontcache均限定任务目录；无Docker/正式依赖/共享target/认证/env/前端，不把MockMvc当真实HTTP。证据app-full-unit-*20261026.json及当日主应用全量单测快照回归报告。
- 整体单测基线从旧697更新为本次快照728，并非连续共享根或系统Gate。另一聊天正修知识租约预算6个MySQL回归，避开其文件/target；后续只按具体变化与矩阵选独立缺口/定向补证，不机械重跑728。正式provider/数据/系统角色/独立质量/容量/多实例/UI仍按原范围待验，P0保持未关闭。

### 2026-10-26 BE-Day 54 自动重试耗尽与终态（17:19验证）

- 新ExhaustedIndexJobsHttpIT生产双调度器并行走完真实30/60/120秒退避；每类初次+三重试共4次503、同job/新owner，最终FAILED且retry_count=max_retry=3，商品outbox DEAD，清租约/期限且finished_at固定。两类retry API耗尽各409，无预算改写/worker直调。
- 失败商品仍旧投影/0候选，旧知识0chunk/发布409/无引用。provider恢复后新的商品下架事件和第二知识版本自动成功，随后10秒87次观察旧job不恢复、完成时间/计数不变；不以停止整个调度器冒充终止，也不宣称无限时间实测。
- 首轮新1IT通过（251.171s），33应用HTTP、12Embedding/4Chat本机，8预期503；最终5任务=3成功+2失败/总重试6/0引用。1159输入/2证据归档HASHES_MATCH，测试运行中hash一致；697单测/旧IT未重复，无生产/默认配置/迁移修改，不声明并行媒体/整体Gate。
- 下一项处理知识RUNNING租约过期重领不消耗预算的源码缺口，并补旧owner隔离/有界终止；当前503耗尽不替代崩溃/租约过期。多实例、默认时序/正式provider与资料、UI/独立质量/容量及全角色仍待，Day54/G4/P0部分完成。契约exhausted-index-jobs/API7.19/矩阵/当日报告同步。

### 2026-10-26 BE-Day 54 自动依赖失败、真实退避与恢复（17:08验证）

- 新RetryingProductGuideHttpIT生产双调度器自动运行；两类worker各一次本机Embedding503，RETRY_WAIT释放owner/lease、固定错误码，各重试1。保留真实30s退避，核对存储deadline/请求不提前/同job与新owner，无SQL时间重写或worker直调。
- 商品失败等待仍旧投影/0候选；知识失败0chunk、发布409/无引用，恢复1SQL chunk/1ES文档，明确发布才生成引用，回放/历史无新增模型。最终3PUBLISHED商品事件/4SUCCEEDED任务/2总重试/1引用、错误码清空，无重复数据。
- 首轮新1IT通过（90.52s），27应用HTTP、10Embedding/2Chat本机合成；697单测/旧集成仅历史未重复。retrying-product-guide证据1158声明Java/构建/迁移输入/2证据归档HASHES_MATCH，含并行媒体源码不声明其验收；契约/API7.18/矩阵/当日报告已同步。
- 仅测试新增，生产/默认配置/迁移未改。下一项持续失败的重试耗尽和停止自动重试；进程死亡/租约抢占/多实例、正式provider/资料、UI/独立质量/容量及全角色仍待，Day54/G4/P0继续部分完成。

### 2026-10-26 BE-Day 57 本人FAILED发现→恢复HTTP闭环（16:56验证）

- 用户就具体GET提案回复“帮我决定，要安全，不改动整体的核心逻辑就行”，按最窄范围仅加GET /admin/files/product-media/failed authenticated两行。保留catalog方法/当前DB/本人/配置桶门禁和旧POST规则，不改上传/恢复核心。列表元数据只读、同RR total/page、不接客户端范围；不访问MinIO或承诺资格。
- 前32定向原unit待批准记录保留，后仅跑新1IT，首轮27应用HTTP＋2成功GET/1缺失HEAD通过。真正失败上传ID由GET第一页取得，再confirmed POST恢复，total3→2；8条过滤/分页夹具无对象、外人失败记录保持，MinIO暂停列表200、撤权403/DB503、严格query400、近期409/恢复成功均实际覆盖。
- 911输入/910声明与4证据一次HASHES_MATCH，8本轮文件/YAML匹配。证据owned-media-discovery-journey-*20261026.json、契约owned-media-discovery-http-contract.md、当日发现与恢复闭环报告。原unit阶段hash/报告保留，GET许可已解决，不重复问/单测；非全量/持续根/系统Gate。
- 媒体发现/显式恢复后端合成核心链已闭环，下一轮回主计划/P0矩阵选独立缺口，结合新main/路由变化核实是否需一次当前全量单测（先审全部副作用/临时清理并具体审批），不继续编造媒体功能。前端/正式provider数据/独立质量/并发容量/晚到对账/多实例和系统验收仍未由此证明。

### 2026-10-26 BE-Day 57 本人FAILED发现（16:41单测；GET路由待批准）

- 新增本人FAILED元数据只读查询/Controller及自有Repository/JDBC分页：配置桶/创建人/PRODUCT_MEDIA/FAILED未软删，page1..200/size1..50默认1/10，created_at/id稳定降序，同一RR只读事务权限/total/page。只返ID/状态/创建时间/大小/白名单MIME，未知MIME固定octet-stream，无文件名/存储键/身份/原文，不依赖MinIO或承诺可恢复。
- 首轮32定向通过（新查询8/参数4、旧本人恢复6/内核9/模块5），新发现到恢复IT已编译但未运行。911输入/910声明和2证据一次HASHES_MATCH，7自有文件匹配；证据owned-media-discovery-unit-*20261026、契约owned-media-discovery-http-contract.md及当日待批准报告。
- 新GET /admin/files/product-media/failed默认未放行；具体两行补丁failed-media-discovery-route-proposal.patch已异步请求人类批准，当前待回复，未扩大已获POST许可/修改共享安全链。获许可后再按具体隔离测试副作用审批跑实际HTTP；未跑不能计新GET验收。无许可不重复问/测，继续独立事项；P0仍未关闭。

### 2026-10-26 BE-Day 57 本人失败媒体恢复HTTP（16:16验证）

- 接通POST /admin/files/{fileId}/recovery：唯一严格JSON confirmed=true，无query/重复键/客户端creator/bucket/key；方法catalog:manage和当前数据库ACTIVE账户/角色权限复核，本人创建文件才可读键并进入内核，另一创建人404。wrapper READ_COMMITTED，沿用状态/创建年龄/引用栅栏与重试，成功只返回fileId/recoveryState、no-store。
- 人类明确批准“允许这两行路由配置变更”后，仅新增该POST authenticated匹配，保留共享安全原改动；不放宽其他路由。初轮24定向（新增10）通过，隔离级别明确后只重跑wrapper6；最终新1IT首轮通过，23应用HTTP＋3成功GET＋1缺失HEAD分列。暖权限缓存仍在时同JWT数据库撤权403，存储/DB503、真实DELETE后SQL500再重试DELETED/ALREADY通过，ACTIVE基准保持，最终1ACTIVE/1DELETED/1对象。
- 908普通输入独立快照，907声明源码/3证据一次HASHES_MATCH，8份本轮文件/YAML匹配。证据owned-media-recovery-*20261026.json、契约owned-media-recovery-http-contract.md、当日本人失败媒体恢复HTTP报告；初轮/跟进/HTTP不重复计数，不是全量/持续根/系统Gate。
- 尚无失败文件发现列表，测试JDBC定位ID，不代表后台完整操作链。下一项核对本人FAILED有界发现/资格读取，正确GET路由须具体共享变更许可，不复用POST绕审批；前端/自动扫描/晚到写入对账/多实例/容量/正式数据/provider与全角色Gate仍待。另一聊天已恢复自动调度/心跳验证，避开其文件及target。

### 2026-10-26 BE-Day 54 自动调度/续租到导购可见性（15:19最终补证）

- 新ScheduledProductGuideHttpIT真实启用商品与知识生产定时器，测试配置1s扫描/心跳、30s任务上限；无poll/claim/execute/process直接调用或业务SQL写入。商品alias只在业务前显式初始化一次，后续任务与知识alias由生产调度/执行链自动推进；默认配置和生产源码未改。
- 本机Embedding两道阻塞观测实际product-/knowledge- owner保持，heartbeat_at和lease_until均推进；商品/任务查询API仍响应。商品投影未完0候选，知识任务未完发布409；任务成功但未publish仍无引用，明确发布后真实引用/回放/历史成立，自动下架投影后新会话0候选。两道阻塞均主动释放、index job重试总数0，排除超时重试掩盖成功。
- 新1IT首轮通过，补强实际到期时间/主动释放/零重试断言后再通过，仍只计1不同JUnit用例。34应用HTTP、9Embedding/4Chat本机合成；商品3PUBLISHED、index jobs4SUCCEEDED、引用1。仅新增测试，未重复全量697或旧集成，697保留为上一切片历史基线，不并入本轮新验证。
- 契约scheduled-product-guide-contract.md、API7.17；证据scheduled-product-guide-{http,summary,manifest,integrity}-20261026.json，归档1147输入/2证据HASHES_MATCH；收尾SOURCE_CHANGED仅并行FailedProductMediaRepository/JDBC两文件，测试/2证据仍匹配，差异另存closeout，原快照不动，不声称当前全工作区构建或恢复验收。无迁移/正式provider/秘密/推送部署，未触碰并行恢复源码。
- **Day54/G4/P0仍部分完成**：下一项自动依赖故障与重试恢复；本轮成功受控延迟不等于故障恢复。默认生产时序/SLA、进程死亡/抢占/多实例、UI、正式资料/provider、独立质量/容量与全角色仍待。

### 2026-10-26 BE-Day 57 FAILED媒体显式单对象恢复（13:38验证）

- 新增内部FailedProductMediaRecoveryService/领域端口/JDBC三份：锁定ID+创建人+配置桶+PRODUCT_MEDIA，核对精确生成对象键/FAILED未软删/创建年龄≥300秒及schema已知7类FK与订单图片键无引用；实际DELETE后才条件标DELETED，失败保留可重试状态，已软删返回ALREADY_MARKED_DELETED。无HTTP/鉴权/队列/扫描/定时调用，不自动删既有数据。
- 首轮14检查（新增单测9/模块5）与新1IT通过，3应用HTTP制造真实孤儿、11内部恢复调用、4成功GET＋1缺失HEAD分列。暂停MinIO保留FAILED；错scope/ACTIVE/近期/头像引用拒绝；实际DELETE后SQL拒绝保持FAILED+对象已无，恢复重试DELETED并幂等，基准ACTIVE字节保留。最终1ACTIVE/1DELETED/0FAILED/1对象，商品/消息0。
- 904输入独立快照，903声明源码/3证据一次HASHES_MATCH，5自有文件与YAML匹配；证据failed-media-recovery-*20261026.json/契约failed-media-recovery-contract.md/当日Day57失败媒体单对象恢复报告。无共享target/前端/env/认证/迁移编辑，不冒充全量或系统Gate。
- 创建年龄由合成时间夹具取得，不等于FAILED后静置或任意晚到写入安全；SQL与存储无分布式事务，timeout不是硬取消。下一项按计划核对真实管理/任务重试调用与授权范围，再补独立闭环；扫描/迟到写入对账/多实例/容量、正式provider/数据/UI/全角色仍待。另一聊天真实创建发布到导购已另归档697单测/3集成；14:30只读状态systemError停在自动调度/心跳检查，不代恢复或接手相关文件。

### 2026-10-26 BE-Day 54 真实商品/知识发布到导购引用（13:26及13:29补证）

- 新PublishedProductGuideHttpIT通过实际登录、商品/媒体上传绑定/SKU/状态、知识来源/TXT上传/发布、MERGE确认、导购SSE/回放/历史接口生成唯一商品/SKU/来源/分块和2引用。SQL只准备身份/叶分类/Prompt，不插入业务对象或直接ES文档；生产商品worker3次（版本3/4/5）与知识解析/分块/Embedding executor1次显式调用，商品alias显式测试发布，不冒充调度。
- 首轮发现实际商品公开搜索有图而导购丢图，修复同SKU查询固定NULL封面，改取当前ACTIVE/PRODUCT_MEDIA/IMAGE未删除文件。计划/历史只放行规范站内文件入口，外链/签名参数/查询fragment/遍历/编码/非法ID继续拒绝；实际图片字节可读、下架后入口404且旧历史保留原值。修复初次record访问器同名编译失败已限定调用并留档。
- 29定向/新1IT通过，随后全697单测（新增1）/旧购物与历史2IT通过，最终3不同集成分轮组成，失败/重复不计。新整链40应用HTTP＋1单列存储GET，10Embedding/3Chat均本机合成；上传未索引/已索引未发布和停用无新引用，发布/回滚引用真实chunk；回放历史无再生成，第6轮409，下架旧ES仍ON_SALE时新候选0。
- 契约published-product-guide-contract.md、API7.16和历史封面约束已同步；证据published-product-guide-{http,summary,manifest,integrity}-20261026.json，1144声明输入/2证据HASHES_MATCH。包含并行FailedProductMedia恢复3份源码快照，不据此声称运行/验收该恢复服务；本轮两份生产源码在定向成功后未再改动。无迁移/正式provider/秘密/推送部署。
- **Day54/G4/P0仍部分完成**：下一项核对自动调度到导购可见性的时序验证，不再把显式worker调用当调度证明；零库存候选不等于可购买，UI、正式资料/provider、独立质量/容量/多实例及全角色仍待。

### 2026-10-26 BE-Day 54 显式清空、删除与库存开关（13:08–13:11验证）

- MERGE先处理整条受控编辑命令，支持分类/预算双边或单边/场景/规格/排除品牌/全部槽位清空、规格名称或明确代码移除、品牌排除撤销及库存开关；最多10条，混合/模糊不部分推断，重复/相反/重叠拒绝。分类清空不自动清规格，完整结果仍目录复核；明确代码可修复停用旧轴。所有操作仍预览→布尔true确认，不重置/增加轮次。
- API只读proposalSource区分MODEL_SLOT_EXTRACTION/EXPLICIT_SLOT_EDIT，显式路径零Chat、不依赖抽取模板，无虚构Prompt ID；缓存显式来源与空Prompt严格配对，消费保留来源。旧模型缓存序列化逐字节保持，Lua/现有确认边界不改。新程序读旧模型缓存已验；旧二进制消费新显式格式/多版本发布未验，本轮无部署。
- 首轮40定向、全量696单测（新增13）/26集成全部通过。确认136HTTP、23Chat/预算一致且显式编辑零新增；购物155HTTP、25商品/5来源/10引用、45Embedding/15Chat全本地合成。新会话候选3→4→23→24，库存快照true/false/false/false，规格/预算/场景移除影响实际候选与追问，最终round4且三次确认不占轮次；Prompt停用、预览未应用、名称歧义/代码修复、无变化TTL、reset及旧模型回归均验证。
- 契约guide-explicit-slot-edit-contract.md、API7.15、证据guide-explicit-edit-{confirmation-http,shopping-http,summary,manifest,integrity}-20261026.json；1140声明输入/3证据HASHES_MATCH。无迁移/正式provider/秘密/推送部署，不改并行上传恢复源码；旧结果不累计。
- **Day54/G4/P0仍部分完成**：受控中文短句不冒充任意自然语言、混合赋值+删除或正式质量验收。下一项核对真实商品创建、知识发布到导购候选/引用的整链衔接，补现有购物fixture直接SQL/ES准备的边界；UI、正式资料/provider、独立质量/容量/全角色继续待办。

### 2026-10-26 BE-Day 54 场景来源质量参考集与V2修复（12:56最终HTTP补证）

- 冻结68条/8类合成开发参考样本，修复前复现34个错误肯定（12个明确肯定均保留），包括模态/条件、转述/竞品、疑问和输出指令。V2增加声明边界、当前商品指代/精确标题及扩展语境阻断；同一输入下34误判降至0，12肯定/56拒绝全匹配。代理编写参考标签并用于开发，不称独立盲测/正式准确率，68样本只计1个JUnit用例。
- assessment.scenarioPolicy记录V2，缺省/null旧历史归一V1，未知版本拒绝；历史无论哪个版本都按当前规则校验，旧误判肯定不能用V1降级绕过，安全旧计划继续可读。不确定原文仍可持久化引用但不成为肯定适配，失效计划的正文/正常引用保留且不重新生成。
- 全量683单测通过（新增1语料＋2版本历史），首次购物夹具误用同版本覆盖被不可变ES读回校验正确拒绝，其余23集成通过；仅修夹具为新版本2/新chunk后购物1IT通过，最终24不同集成分两轮组成。130应用HTTP、25商品/5来源/6引用、35Embedding/13Chat本地合成；旧V1误判、历史/回放无再生成与既有整链回归均验证。失败/重复不计，生产代码两轮间未改。
- 契约guide-scenario-quality-contract.md、API7.14版本补充，证据guide-scenario-quality-{before,after,corpus,http,summary,manifest,integrity}-20261026.json；1136声明输入/5证据HASHES_MATCH，resource/归档/前后dataset hash一致，包含并行测试快照不声明已执行它们。无迁移/正式provider/秘密/推送部署，不改并行媒体补偿源码。
- **Day54/G4/P0仍部分完成**：有界参考集不证明开放语义、来源真伪或综合推荐质量。下一项核对并补自然语言清空/删除/库存切换的受控显式契约，保留确认/版本边界；独立标注/真实资料/provider、UI/容量/全角色验收继续待办。

### 2026-10-26 BE-Day 57 真实上传激活失败补偿（12:41验证）

- 新增ProductMediaCompensationHttpIT，生产main/配置无改。隔离触发器限定本次账号/PRODUCT_MEDIA/文件/ACTIVE转换，延迟4秒后拒绝；期间真实GET生产PUT对象并见提交UPLOADING行，失败后生产DELETE补偿、HEAD为NoSuchKey、元数据FAILED，基准对象字节不变。控制位关闭后重传新ID/键，旧失败不复活。
- 首轮新1IT通过，4应用HTTP（200/201/500/201）符合预期，4成功GET＋1缺失HEAD分列、内部list3；观察器可能额外NoSuchKey探测，不冒充存储总流量。最终2ACTIVE/1FAILED/0UPLOADING/2对象、商品/消息/任务0。人工SQL45000为脱敏500/ERR-017，不当成断连/提交未知；旧mock/模块未重复跑。
- 897普通输入独立快照，896声明源码/3证据一次HASHES_MATCH，新IT/默认YAML匹配；证据product-media-compensation-*20261026.json、契约product-media-compensation-contract.md及当日Day57真实上传激活失败补偿报告。不使用共享target，不代表全量/持续根/系统，旧证据保留。
- 仅补偿成功已证，删除异常目前仅日志；下一项按计划核实FAILED对象恢复/有界重试并选独立实施，具体审批故障夹具/仅新对象删除及清理。孤儿对账/进程死亡/多实例/容量、正式provider/数据/UI及全角色Gate仍待。另一聊天已补MERGE聊天历史与候选说明，当前修正质量规则，避开其文件。

### 2026-10-26 BE-Day 54 有证据约束的候选说明与价格比较（12:19–12:21验证）

- CANDIDATES新增assessment：同SKU硬条件摘要、逐商品场景依据及展示组内全部价格配对。仅精确商品摘录具有明确肯定场景谓词且通过已知否定/疑问/条件/指令阻断时，复用原引用序号；只有关键词/相关卖点不推断适配，含否定/不确定表述提示需核对。固定模板生成，无新模型调用、不改变向量顺序。
- 对展示匹配SKU按实际目录价格计算LESS/EQUAL/GREATER及两位差额，范围仅DISPLAYED_MATCHING_SKUS；说明为本轮目录复核快照，不宣称全市场最低或综合性价比。历史独立复算场景状态/引用、商品/分类/预算及全部配对，缺primitive/未知结论/跨商品或价格不一致整计划UNAVAILABLE，正文和正常引用保留；旧历史无字段兼容。
- 首轮定向22项、全量680单测（新增7）、购物链1/历史1/接收4/账本6/SSE12共24集成全部通过。122购物HTTP，25合成商品/5知识文档/4引用、31Embedding/13Chat均本地；SQL匹配SKU110而原ES夹具100，实际比较100/110/100差10/0/10。明确/否定/无证据三类场景与篡改差额后保留引用均验证，既有MERGE整链/回退/轮次/原子回滚仍通过。
- 契约guide-candidate-assessment-contract.md、API7.14、证据guide-assessment-{http,summary,manifest,integrity}-20261026.json；1133声明输入/2证据HASHES_MATCH，编译后仅Java说明注释调整及并行测试属于当前快照，不声明逐文件执行。无迁移/正式provider/秘密/推送部署，不改并行媒体补偿源码。
- **Day54/G4/P0仍部分完成**：下一项建立说明质量样本与更完整的条件/不确定/否定范围覆盖，再决定开放语义适配/比较理由方案；当前仅有界字面来源归因与价格比较，不冒充中文蕴含、来源真伪、综合推荐质量、UI/正式数据/容量/全角色验收。

### 2026-10-26 BE-Day 54 增量确认到导购与历史整链（11:54–11:55验证）

- 在同一真实游客会话，公开MERGE确认分类/预算/场景/品牌并保留显式库存checkbox；颜色预览未确认时聊天仍22候选，聊天推进revision后原提案确认409。重新预览确认black后3项同SKU候选/价格100/专属引用，再确认blue后19候选，旧black历史计划与引用完全保留、读取无检索。
- SQL用户消息快照依次UNSET/UNSET/black/blue，确认不占轮次，最终round4；流式重放零额外模型调用。增强既有GuideShoppingJourneyHttpIT最终1/1通过，114应用HTTP（原86＋新增28），25合成商品/4知识文档/2引用，27Embedding/13Chat均本地合成，Chat含4次抽取；原5轮/回退/故障/reset/引用回滚均继续通过。
- 首轮模拟模型误以完整system文本匹配受审模板而错回追问输出，失败保留；只修测试路由/快照SQL，无生产代码或迁移改动。上轮673单测/其余集成不重跑，重复购物链不累计为新增JUnit用例。并行媒体新增源码仅快照，不归因本轮。
- 契约guide-incremental-shopping-journey-contract.md，证据guide-incremental-shopping-{http,summary,manifest,integrity}-20261026.json；1130声明输入/2证据HASHES_MATCH，仅当前声明快照完整性，不代表系统Gate或全量均在此快照执行。
- **Day54/G4/P0仍部分完成**：下一项综合适配/比较理由的证据约束及质量契约，再补UI、正式provider/数据/容量/全角色验收。V1自然语言删除/清空/库存切换仍未实现，当前整链不替代中文开放语义验收。

### 2026-10-26 BE-Day 57 真实媒体类型与签名HTTP（11:44验证）

- 新增ProductMediaFormatsHttpIT与SyntheticProductMediaFormats，真实JPEG（jpg/大写JPEG与带参数MIME）、WebP、PDF、MP4上传接受，HTTP/SQL/存储MIME、长度、SHA与全部字节一致。每独特类型的坏头/错声明MIME/另一有效格式内容共12请求均422/ERR-007，逐次查无新增记录/对象；最终5ACTIVE/5对象、商品/消息/索引任务0。生产代码/配置无改动。
- 首轮5模块检查/新1IT通过，18应用HTTP＋5直接存储GET分列，显式stat5/list14属内部验证。JPEG/PDF在Java创建重解码；WebP/MP4由本地编码器生成并独立识别解码后嵌Java常量，Maven不依赖CLI/外部样本或联网。未重复旧PNG边界/角色/发布专项。
- 896普通输入独立快照，895声明源码/3证据一次HASHES_MATCH，两个自有新增测试/helper与默认YAML匹配；不是全量或持续根构建/系统验收。证据product-media-formats-*20261026.json、契约product-media-formats-contract.md、当日Day57真实媒体类型与签名HTTP验证报告。
- 签名一致不等于完整结构/恶意内容安全；未逐类型绑定发布/预览，也非容量/并发。下一项可查实际激活失败后的新对象补偿边界（旧仅mock），先审副作用与并行范围，具体审批隔离故障夹具、新对象删除及测试清理；正式provider/数据/UI/全角色Gate仍待，不接手另一聊天增量确认→聊天→历史整链。

### 2026-10-26 BE-Day 57 真实 multipart 大小边界与错误响应（11:14验证）

- 新增ProductMultipartBoundaryHttpIT，生产默认文件10MiB/整请求11MiB不改；实际发现整请求11MiB＋1字节时客户端错误响应被截断。只在默认配置增加Tomcat有界max-swallow-size=12MB，实际connector值已核验，不改并行安全/导购/知识/审计或上传逻辑；原有未提交配置保留。
- 首轮7/7相关检查通过；首次新IT非递归对象列表断言失败、第二轮实际chunked/Broken pipe失败均保存。修复后仅重跑新1IT，最终8应用HTTP＋3直接存储GET分列通过。文件上限−1/恰好、整请求恰好均接受；空文件/文件＋1/请求＋1/同时超限均422/ERR-007，三ACTIVE记录/对象的字节/长度/hash一致，四拒绝无新增记录/对象。
- 896普通输入独立快照，895声明源码/3证据一次HASHES_MATCH，自有测试与YAML两份匹配；未用共享target，不冒充全量/持续根或系统验收。契约product-multipart-boundary-contract.md、证据product-multipart-boundary-*20261026.json、当日Day57真实上传大小边界与错误响应报告。
- 12MiB仅有界吞读，不提高接收限制、不保证任意大/慢/chunked/代理请求的错误传输。现有共享错误文本对请求超限仍沿用10MiB文件提示。下一项查真实其他类型/签名的接受拒绝覆盖，再选独立补证；容量/并发/多进程清理、正式provider/数据及UI/系统验收仍待。另一聊天普通搜索回退已完成、正做增量确认，避开其文件，不重复旧切片。

### 2026-10-26 BE-Day 54 自然语言增量提案与明确确认（10:21补证）

- guide-proposals新增严格updateMode=MERGE，缺省/null继续REPLACE。服务端短事务取得当前owner/revision完整槽位，事务外仅抽取本消息，复用确认分类映射新规格；未提及字段保留，预算上下界分别更新，规格按code更新，排除品牌去重追加，onlyInStock保留。完整结果需明确布尔确认，预览不推进轮次或写消息/trace。
- 合并上下界冲突、继承规格在新分类无效、取消/模糊语义及无变化均无可确认token；读取/无变化不续TTL。模型后再校验owner/revision，确认复核完整目录；并发显式编辑不受模型调用锁阻塞，也不会被旧基线覆盖。V1不推断自然语言删除/清空/库存切换，保留完整显式编辑入口。
- 10月25日673/673单测（新增14）、目录1/抽取1/购物链1/状态1通过；确认HTTP首轮误传未知proposedSlots且期待200失败，实际严格拒绝400。10月26日只修测试，补空状态首次合并/模型仅当前消息后，确认1IT、98应用HTTP、24合成Chat与预算一致通过。最终5集成分两轮组成，失败/重跑不累计，生产代码在两轮间未改。
- 契约guide-incremental-confirmation-contract.md及API7.13，证据guide-incremental-{http,summary,manifest,integrity}-20261026.json；1128声明Java/构建/迁移输入与2证据HASHES_MATCH，包含并行新增测试源码的快照，不据此声称运行该并行测试。未改并行商品上传源码，无迁移/正式provider/推送部署。
- **Day54/G4/P0仍部分完成**：下一项贯通自然语言增量确认→公开导购聊天→历史的真实HTTP整链，再补综合适配/比较理由和UI；当前已有分层证据不冒充此整链或中文开放语义、正式数据/容量/全角色验收。

### 2026-10-25 BE-Day 54 实际普通搜索回退（22:35–22:37验证）

- SEARCH_FALLBACK接入实际BM25前100召回及MySQL同SKU复核，保留已确认预算、全部规格、排除品牌和库存条件，最多展示10项，不调用新Embedding/Chat；不依赖索引最低价/库存先过滤，避免漏掉符合预算的另一个SKU。场景仍为软偏好，不做新语义排序。
- 新增ordinarySearch三态：EXECUTED为实际完成、NOT_EXECUTED为不支持的长度/请求范围、UNAVAILABLE为依赖失败；后者不伪装成无商品。计数为REVALIDATED_BM25_TOP_100_WINDOW，filtered仅表示条件复核移除，不冒充索引陈旧/全目录总数。回退仍done.DEGRADED，沿用owner/revision/轮次/幂等资格。
- 严格历史投影兼容旧动作型回退；新字段、父分支、原因、数量、两位金额均校验。最终659/659单测（新增15）、导购1/历史1/接收4/提交账本6/SSE12共24集成首轮通过；86导购HTTP、25商品/4知识文档/1引用、17Embedding/7Chat均本地合成。实际回退3匹配SKU、无模板25结果仅展示10、ES不可用/恢复、长查询/未确认scope不执行、历史不重搜及既有引用回滚均验证。
- 未新增迁移、未用正式provider或改并行B01源码。契约guide-ordinary-search-fallback-contract.md，证据guide-fallback-{http,summary,manifest,integrity}-20261025.json；1125声明输入/2证据HASHES_MATCH，仅证明声明hash一致，旧轮结果保留不累计。
- **Day54/G4/P0仍部分完成**：下一项自然语言增量提案/明确确认，再接UI与综合适配/比较理由。普通回退仍受关键词/索引分类状态/前100窗口限制，没有深分页或全目录无匹配证明；正式provider/数据、容量与全角色验收待。

### 2026-10-25 BE-Day 57 真实创建商品到ES公开搜索（22:22验证）

- 新增ProductCreationSearchHttpIT：HTTP创建商品/PNG上传/绑定/SKU/状态后，实际Outbox/生产worker/assembler→本机合成二维Embedding→ES/IK读回→显式测试alias→公开BM25搜索/真实图片字节，关闭此前初始商品/媒体为fixture的本段衔接缺口；生产main无改动。
- 13/13相关检查（assembler3/worker5/模块5），最终新1IT通过，19应用HTTP＋1签名存储GET＋1合成Embedding HTTP分列。内部投影3次、alias1次不计HTTP。版本3墓碑/4完整文档/5墓碑与search_version一致，PUBLISHED Outbox3/SUCCEEDED任务3，Embedding预算1/Chat0；下架ES尚未更新时已由当前目录过滤。
- 首轮误期待零库存卡片有默认SKU，核对实际SQL后只修测试，保持默认SKU空/stockAvailable=false，并在ES与公开详情核验真实SKU；失败保留，仅重跑新IT，13检查未重复。alias显式步骤不冒充调度，BM25/二维合成向量不代表正式排名质量。
- 894输入独立快照，新IT1匹配；893声明一次SOURCE_CHANGED仅并行GuideConversationOrchestrationService变化，证据匹配。另一聊天已补历史投影及专属摘录引用，结果不并入本轮；未改其文件。契约product-creation-search-contract.md，证据product-creation-search-*20261025.json及当日Day57真实创建商品到ES搜索整链报告。
- 下一项核实真实multipart 10MiB边界/超限错误与无副作用等独立缺口，先查已有证据；避开并行普通搜索回退，完整类型/容量/并发/调度/正式provider与数据及UI、Day57/G4/P0仍待。

### 2026-10-25 BE-Day 54 商品专属摘录引用（22:20–22:23最终验证）

- CANDIDATES 的最多3项商品增加 recommendation：只摘取精确归属当前商品的已发布知识原文；通用/其他商品资料不作该商品理由。无证据、无效或依赖失败有明确不可用原因，不生成个性化适配/优劣结论，不改变向量顺序。新增 MySQL source.product_id 与 ES 商品归属一致性复核。
- 回答、计划、trace/hits/citations 在当前 owner/revision 栅栏内同事务落库，再沿用 token→citation→done。摘录 hit 明确 selected_for_prompt=false，使用受控 EXTRACTIVE_GUIDE 用途资格。历史摘录须匹配本消息已落库引用的商品、序号/原文；不一致仅计划UNAVAILABLE；旧版无理由卡片兼容。
- 最终644/644全量单测（本切片新增11）、导购1/历史1/会话库10/游客反馈7/知识发布1/SSE12共32集成通过。73导购HTTP、25商品、4知识文档、1持久化引用，16次Embedding/5次Chat均本地合成；通用/伪造归属拒绝、停用后历史快照、引用写入失败完整回滚及恢复均通过。未新增迁移/正式provider调用或并行B01源码改动。
- 前轮测试越层依赖、citation先于token导致传输失败均已修正并留档，不累计失败轮次数。契约guide-recommendation-evidence-contract.md，证据guide-evidence-{http,attempts,summary,manifest,integrity}-20261025.json，1121份声明输入及3份证据HASHES_MATCH，只表示声明hash一致。
- **Day54/G4/P0仍部分完成**：资料摘录依据不等于场景适配/综合推荐质量；下一项实际普通搜索回退，再贯通自然语言增量确认/UI。知识在检索时校验，不宣称跨网络发布锁；正式数据、provider、容量及全角色验收仍待。

### 2026-10-25 BE-Day 54 导购计划历史投影（21:44–21:51验证）

- 既有GET会话messages增加guidePlanState及有界历史guidePlan/guidePlanHistorical。SQL只选完成助手的计划和轮次，超16000字符只传拒绝标记；严格JSON/值模型白名单，合法AVAILABLE、无计划NONE、损坏/未知/不一致UNAVAILABLE，不返回raw metadata、槽位或额外Prompt/认证字段。普通消息和引用保留，no-store。
- 沿用消息接口owner规则：缺owner401，非owner/管理员/无效会话200空页，不误记为404。认领后新owner可读历史、旧游客不可读；历史不初始化当前状态。卡片不随当前下架/改价重写，历史标志明确，金额BigDecimal统一两位小数且不舍入。
- 最终633/633单测（本切片新增8）、历史1/会话库10/游客反馈7/生成整链1共19集成通过；新历史22HTTP覆盖3可用/4不可用/6无计划、2引用、回放过期、Redis暂停、DB满池503/恢复及归属。实际5轮生成→历史新增断言后仅定向重跑整链1项，66HTTP、5助手计划可读，模型调用和当前轮次不变，不重复累计。
- 初次旧夹具构造参数编译错误、JSON树小数位和MySQL JSON金额格式断言失败已修复并留档；当前根完整编译/必要验证通过。契约guide-plan-history-contract.md，证据guide-plan-history-{http,generated,summary,manifest}-20261025.json。未新增迁移、未改并行B01源码或真实业务库。
- **Day54/G4/P0仍部分完成**：下一项继续可追溯候选理由/引用及实际普通搜索回退，再贯通自然语言增量确认/UI。历史仍为有界首段，没有cursor/保留期任务；读取接口可用不等于前端恢复、容量或正式质量通过。

### 2026-10-25 BE-Day 57 商品创建与媒体HTTP整链（21:20验证）

- 新增ProductMediaJourneyHttpIT：身份/叶分类/空桶外，商品、PNG文件、主图、SKU、PENDING_REVIEW/ON_SALE/OFF_SALE均由真实HTTP生成，关闭旧发布链初始商品/媒体为fixture的本段缺口；生产main无修改。
- 7/7定向单测/架构（上传2/模块5）及新1IT首轮通过，36应用HTTP＋3本地签名存储GET分列。实际MIME/签名/权限/版本冲突、MinIO暂停503→恢复ACTIVE、真实字节/SHA、公开详情与文件链接、下架新入口404通过。最终产品1/主图1/SKU1/ACTIVE1/FAILED1/对象1/Outbox3，索引任务与消息0。
- 已签URL在下架后有效期内仍可读，当前5分钟；不是即时撤销或等待过期验收。真实HTTP未触发激活失败补偿删除，相关2单测mock不冒充实际存储清理；暂存/必要补偿及容器清理按运行时范围批准。
- 当前892普通输入独立构建，891声明一次HASHES_MATCH，新IT匹配；未改并行安全/导购/知识/审计或前端，无共享target。契约product-media-journey-contract.md，证据product-media-journey-*20261025.json，报告为当日Day57商品创建与媒体HTTP整链。
- 下一项核实真实创建数据衔接Outbox/合成Embedding/ES alias/公开搜索的缺口，先查并行范围与既有覆盖，不把历史fixture发布与本段自动拼成完整系统验收。类型/容量/并发/正式provider/索引数据及UI、Day57/G4/P0仍待。

### 2026-10-25 BE-Day 56 B01 查询参数闭环（20:30/20:38验证）

- 实际修复前32次HTTP诊断发现19个非法参数中15个被默认计数/健康接受200；未复现歧义500。只收紧两自有控制器：计数无参数，健康仅单个view=health；未知、重复、混合、编码键和客户端范围均拒绝400，保留其他视图/权限/响应。
- 当前源码捕获快照19/19定向检查，新1IT/32HTTP及受影响原计数1IT/22HTTP通过，后者范围参数预期同步200→400，角色/同JWT调仓/降级恢复保留。修复前诊断不是契约通过，不重复计数或重复已通过测试。
- 另一聊天已恢复active并修正此前GuidePlanSnapshot/RagMessageView两处错误；20:28捕获当前应用main及修复后快照编译通过，不再沿用旧编译阻塞。最终906输入/905声明一次HASHES_MATCH、4份自有文件匹配；并行工作区不锁定，不是全量或系统Gate。
- 契约dashboard-query-contract.md，初份dashboard-query-contract-*及追加dashboard-query-closeout-*20261025.json证据均保留，报告为当日Day56工作台查询参数闭环。下一轮只读核对导购投影最终证据，按依赖影响补当前业务集成，或核实商品创建/媒体上传独立HTTP缺口；前端/正式provider/数据与B01/G4/P0仍待。

### 2026-10-25 BE-Day 56 B01 启用ES/MinIO健康补证（06:37验证）

- 新增DashboardEnabledDependenciesHttpIT，用实际MySQL/Redis/ES/MinIO及生产Actuator验证既有健康视图。MinIO缺桶DOWN→空桶UP；ES red映射OUT_OF_SERVICE→green恢复UP，ES/MinIO分别暂停DOWN→恢复UP。只投影固定状态，模型仍NOT_CONFIGURED/NOT_PROBED，基础设施UP不等于模型可用。
- 15/15定向单测/架构（健康6/适配器4/模块5）首轮通过，最终新1IT/16次应用HTTP及6次ES夹具请求单列。初轮误期望red=DOWN，核对本地Spring 3.4.5字节码后仅修正测试预期，失败保留；只重跑IT，不重复通过检查。对象/文档/模型预算/消息均0，无生产main改动。
- 901份输入来自保留的05:40兼容性依赖基线，2份测试输入匹配（新增IT1）；900份声明一次SOURCE_CHANGED为3份导购历史文件，证据均匹配。导购编译阻塞未变，没有重复失败构建或改其文件，本结果不是当前根/全量或系统验收。
- 契约dashboard-enabled-health-contract.md，证据dashboard-enabled-health-{http,summary,build-inputs,manifest,freshness}-20261025.json，报告为当日Day56启用ES与MinIO健康探测。启用依赖健康缺口已补；下一项可核验工作台视图严格参数及重复view路由契约，未验证前不记缺陷。根重集成/前端/容量/正式provider及B01/G4/P0仍待。

### 2026-10-25 BE-Day 56 B01 履约仓库待办明细（05:40基线兼容性验证）

- GET admin/dashboard?view=tasks新增FULFILLMENT_WAITING，数据库FULFILLMENT_OPERATOR及fulfillment:manage门禁；普通员工当前sys_user_warehouse范围，明确兼任管理员/履约才全局。单一管理员、JWT高角色及客户端选仓不能扩权，同JWT调仓不清缓存即可生效。
- 与计数共用订单/仓库剩余预占组、PAID/PICKING及paid_at、ENABLED仓库/地址存在/无shipment筛选。FIFO稳定有界分页，total/页同一只读REPEATABLE_READ，no-store/故障503。只投影复合组ID、订单/仓库ID、状态/付款时间和固定入口，不选地址/PII或授予领取/发货。
- 899输入兼容性基线首轮35/35定向单测/架构（新增7），新履约1IT/52HTTP；商品/平台/客服回归各1IT/46、40、42HTTP分列。A2/B2/全局4、同JWT调仓、无仓、跨仓/高声明拒绝、排除夹具、shipment夹具后A1/全局3/B仍2、暖冷数据库503/恢复均通过，动作夹具不冒充业务API。
- 并行导购编译阻塞仍未变，没有重复失败构建或改其文件；本轮不是当前根/全量通过。10份本轮文件匹配，898份声明一次SOURCE_CHANGED为3份导购历史文件，证据匹配；声明外新文件仍不据hash推断完整。
- 契约dashboard-fulfillment-tasks-contract.md，证据dashboard-fulfillment-tasks-{http,regressions,summary,build-inputs,manifest,freshness}-20261025.json，报告为当日Day56履约仓库待办明细。B01六类明细已有后端分层实现；当前根重集成、启用ES/MinIO健康探测补证及前端仍待，不关闭B01/G4/P0。下一轮无导购修复则选独立未验证健康项等明确缺口，不重复已通过列表。

### 2026-10-25 BE-Day 56 B01 客服活跃咨询待办明细（04:39基线兼容性验证）

- GET admin/dashboard?view=tasks新增metric=SUPPORT_ACTIVE，数据库CUSTOMER_SERVICE及cs-conversation:read门禁，明确兼任才可读。沿用CS-01员工跨用户/游客的全局元数据工作区，不读取原文/身份，不套用消费者owner访问，不授予接管。
- 与计数共用ACTIVE/未软删/未过期筛选，单次明细事务固定数据库asOf用于total/页，防止查询间过期漂移。last_message_at/id稳定降序，默认1/10及上限200/50、严格参数、no-store与故障503。只返回ID/类型/状态/最近消息时间和/cs/inbox，不等同P1工单。
- 897输入兼容性快照首轮28/28定向单测/架构（新增6），新客服1IT/42HTTP；商品及平台回归各1IT/46与40HTTP分列。真实JDBC注入计数后2秒等待，过期边界同事务4/4、下一HTTP3通过；内部边界不计HTTP样本。消息仍1、工单0。
- 并行导购历史投影编译阻塞未变，未重复失败构建或改其文件。本轮不是当前根编译/全量通过；9份本轮文件匹配，896份声明对根一次SOURCE_CHANGED（3份导购历史文件），证据匹配；未列路径不由hash核验推断完整。
- 契约dashboard-support-tasks-contract.md，证据dashboard-support-tasks-{http,regressions,summary,build-inputs,manifest,freshness}-20261025.json，报告为当日Day56客服活跃咨询待办明细。下一项履约有界明细，明确当前仓库/同JWT调仓及跨仓边界；导购修复后补当前集成。前端、正式数据及B01/G4/P0未关闭。

### 2026-10-25 BE-Day 56 B01 平台告警待办明细（03:40基线兼容性验证）

- GET admin/dashboard?view=tasks新增metric=PLATFORM_ALERTS，数据库PLATFORM_ADMIN及health:read/alert:manage双权限门禁；额外保留既有告警API读取权限，计数可见不保证明细可见。计数/明细共享OPEN/ACKNOWLEDGED筛选，CLOSED排除，固定元数据与站内入口，不读取summary/trace/操作者，不授予告警动作。
- 沿用单值参数白名单、分页默认1/10及上限200/50、updated_at/id降序、同一只读REPEATABLE_READ查询total/页、no-store，依赖故障503而非空成功。平台全局告警口径不外推到客服owner或履约仓库。
- 02:42兼容性依赖基线叠加本轮变更，895份输入；22/22定向单测/架构（新增6）首轮通过，最终告警1IT/40HTTP通过，另商品待办回归1IT/46HTTP通过且不重复累计。首轮告警测试误把错误信封traceId当业务字段而失败，修正断言后仅重跑该专项，失败保留不计通过。
- 当前并行导购历史投影编译阻塞未变化，未重复构建失败快照或改其文件；本结果不是根工作区编译/全量通过。7份本轮源码/测试匹配，894份声明依赖一次核对SOURCE_CHANGED（3份导购历史文件），证据均匹配；旧hash保留。
- 契约dashboard-platform-tasks-contract.md，证据dashboard-platform-tasks-{http,product-regression,summary,build-inputs,manifest,freshness}-20261025.json，报告为当日Day56平台告警待办明细。下一项为客服或履约有界明细，并在导购修复后补当前集成；前端、正式数据及完整B01/G4/P0未关闭。

### 2026-10-25 BE-Day 56 B01 商品运营待办明细（02:42基线兼容性验证）

- 新增GET admin/dashboard?view=tasks&metric=CATALOG_REVIEW/PRODUCT_INDEX_FAILURES/KNOWLEDGE_INDEX_FAILURES，数据库商品运营角色及逐项权限双门禁，no-store。与既有计数共享SQL筛选；分页默认1/10、上限200/50，updated_at/id稳定降序，total/当前页同一只读REPEATABLE_READ事务，数据库失败503而非空成功。
- 只返回任务/资源ID、类型、状态、时间、白名单错误码和固定路由；不读取标题/知识正文/上游error_message。未知error_code统一INDEX_JOB_FAILED，不授予审核/重试等动作，不接受客户端user/warehouse/status或重复/注入式参数。
- **当前共享工作区编译仍受阻**：另一聊天未完成的GuidePlanSnapshot.Card方法解析及RagMessageView构造参数不一致导致初次当前895份快照编译失败，无测试通过。未修改其导购文件；另用23:36已通过依赖快照叠加本轮源码，893份输入完成兼容性验证，不能冒充当前根构建通过。
- 基线28/28定向单测/架构（新增7）、最终DashboardProductTasksHttpIT 1/1、46次真实HTTP通过：审核3/商品失败2/知识失败2与计数一致、稳定分页、未知错误码脱敏、逐项权限夹具变化后同JWT差异、暖/冷查库满池503及恢复。不是全量单测或生产即时撤权验收。
- 契约dashboard-product-tasks-contract.md，证据dashboard-product-tasks-{http,summary,build-inputs,manifest,freshness}-20261025.json，报告为当日Day56商品运营待办明细。9份本轮源码/测试匹配测试基线；基线892份声明对当前为SOURCE_CHANGED，原失败和新兼容性结果均保留。
- 下一轮先核验并行导购编译是否修复，并在修复后按影响范围补当前集成证据；分工未变时继续不涉及其文件的B01客服/履约/平台明细。商品运营列表不能替代其他角色/仓库/owner边界；前端及完整B01/P0仍未完成。

### 2026-10-24 BE-Day 56 B01 授权快捷入口（23:36验证）

- 新增GET admin/dashboard?view=shortcuts，以数据库工作角色及逐项权限返回code/title/固定站内route，no-store。多角色稳定并集最多11项；单一管理员不借其他权限取得其他工作角色入口。只接受一个view参数，客户端role/userId/warehouseId或重复view均400，无授权入口403。
- 商品4/客服2/履约2/平台3项，每个目标仍须业务API独立鉴权及当前仓库范围；不提供P1接管/质量/黄金集/MCP执行，不把入口当作任务明细或UI验收。11条路径仅只读核对前端路由声明，未修改前端。
- 独立临时源码快照21/21定向单测/架构（新增6项）、最终DashboardShortcutsHttpIT 1/1、28次实际HTTP首轮通过。真实角色API撤权/恢复后同一JWT入口变化、伪高JWT声明、冷鉴权满池503/恢复、计数/健康视图不受影响通过；合成用户及缓存清理按运行时范围批准。
- 全部Maven输出/private/tmp/backend-dashboard-shortcuts-20261024；885份构建输入、884份声明Java/迁移/POM一次核对HASHES_MATCH，4份新文件匹配快照。这是定向验证，不是共享工作区全量或P0通过。
- 契约backend/docs/day65/dashboard-shortcuts-contract.md，证据dashboard-shortcuts-{http,summary,build-inputs,manifest,freshness,routes}-20261024.json，报告为当日Day56授权快捷入口。没有覆盖另一活跃导购聊天的源码、共享安全链或target，也没有发跨聊天消息。
- B01计数/健康/授权入口已有分层证据；下一项为边界明确的授权业务明细（优先有界分页、状态/仓库范围与失败语义）及独立前端接入。另一聊天的导购候选/追问及最新结果以其实际报告为准，不重复旧轮次/快照测试。P0 Gate仍未关闭。

### 2026-10-24 BE-Day 54 槽位候选与模型选题式有限追问（23:08–23:10验证）

- 可选guideTurn购物请求/简短偏好续答已调用真实候选服务，完整保留预算、同SKU规格、排除品牌和库存条件并重查当前目录。缺品类不查询；缺项/>20项/满窗口允许模型选1–2个主题、服务端渲染固定问题；达到上限不再问，充分时返回向量顺序前3卡片，不生成无依据理由。
- 独立GUIDE_FOLLOW_UP Prompt须ENABLED/唯一ACTIVE/hash正确，坏输出或Prompt不可用明确回退；目录失效与依赖错误不当作空集合。计划metadata与答案/SEARCH trace在持锁事务复核后提交，再发token/done。修复SSE携带Java DTO导致token后无done，以及金额回放Double格式/精度问题，保留严格冻结校验与完整事件一致性。
- 最终593/593单测（本切片新增14，另含并行健康切片6），新导购1/接收4/SSE12共17定向集成通过；新导购64HTTP、25商品逐步收敛3匹配SKU，6次Embedding/5次Chat均本地合成；第5轮停止问题、第6轮409、ES故障/恢复、Prompt门禁、reset取消均有证据。前轮失败保留且不重复累加。
- 契约backend/docs/day65/guide-shopping-orchestration-contract.md，证据guide-shopping-{http,admission-regression,sse-timing,summary,manifest}-20261024.json。未新增迁移、未调用正式provider或改现有业务库；并行B01健康改动保留，当前源码以新manifest绑定，旧证据不重写。
- **Day54/G4/P0仍部分完成**：下一项补owner限定的guidePlan历史投影，再接有证据候选理由、实际普通搜索回退及自然语言增量确认/UI。当前回退只有动作、卡片无RAG理由、候选数不是全目录总数；较新revision取代旧在途提交资格，不是会话串行队列/真实多实例崩溃验收。

### 2026-10-24 BE-Day 56 B01 工作台健康摘要（22:36验证）

- 新增GET /api/v1/admin/dashboard?view=health，复用已认证工作台入口；数据库PLATFORM_ADMIN与health:read双门禁，no-store，不带view时仍返回原计数。未改并行聊天的共享安全链、导购/知识/审计源码。
- 固定输出database/redis/search/objectStorage与应用整体状态，未知/停用探测项UNKNOWN，端口失败UNAVAILABLE/ERR-009，不补UP。模型仅配置状态加NOT_PROBED，不输出模型名称/维度/URL或任务明细，不调用正式provider。
- 独立临时源码快照验证：19/19定向单测/架构回归（新增6项），最终DashboardHealthHttpIT 1/1、15次实际HTTP符合预期。真实MySQL/Redis基线UP、暂停Redis及满池DOWN、恢复UP；ES/MinIO禁用UNKNOWN，模型预算使用均0。最初Mockito重设桩错误与被默认拒绝的拟用子路由失败保留、不计通过；中间通过不重复累加。
- 全部Maven输出位于/private/tmp/backend-dashboard-health-20261024，不争用共享target。4份新源码/测试匹配实际快照；875份声明源码一次比较因另一活跃聊天的4份导购源码变化为SOURCE_CHANGED，未重写旧hash，不能把此专项当作当前并行工作区全量通过。
- 契约backend/docs/day65/dashboard-health-contract.md，证据dashboard-health-{http,summary,build-inputs,manifest,freshness}-20261024.json；完整报告为当日Day56工作台健康摘要。公共API大文档当前由导购聊天更新，本轮用独立契约与本计划链接供查阅，未并行覆盖。
- B01健康摘要切片完成，快捷入口/授权任务明细及前端仍待补；真实ES/MinIO、模型可用性及容量不在本轮范围，P0 Gate未关闭。下一轮优先独立B01剩余项，先只读核对另一聊天当前导购范围，避免重复轮次/快照工作或争用Maven。

### 2026-10-24 BE-Day 54 可选导购聊天幂等接收与唯一启动（22:15–22:17验证）

- 既有POST assistant/chat/stream新增可选guideTurn(requestId/expectedRevision)，使用已有owner及可信游客Origin；完整message/revision/productId/constraints绑定幂等输入。接收消息/快照和Redis投影后，以SQL助手PENDING→STREAMING领取唯一逻辑启动权，再保存accepted、取得permit和排队；重复只回放有限窗口，不调用模型。无事件409并返回消息/trace标识，不自动重领。
- worker/provider前及答案完成事务持锁期间复核当前owner、状态、期限及消息；reset/认领后的旧回答不写成功trace/引用或citation/done，已传token不可撤回。领取后未启动的未知状态不自动生成，既有stale恢复收敛FAILED；不是provider HTTP恰好一次或真实多进程崩溃验收。
- 最终573/573单测、聊天接收4/内部提交6/原SSE12共22项定向集成通过；新聊天72次真实HTTP按预期。修复完成后重复要求STREAMING导致自回滚及空回放200，前轮失败不计通过；旧SSE客户端接收间隔断言改为顺序，保留服务端注入延迟验证，35次耗时观测0错误。
- 契约`backend/docs/day65/guide-chat-admission-contract.md`，证据`evidence/guide-chat-admission-{http,ledger-regression,sse-timing,summary,manifest}-20261024.json`。不新增迁移，V16沿用；检索为已登记知识fixture，Chat为本地合成HTTP，无正式provider或现有业务库操作。旧manifest保留历史，新源码本轮绑定。
- **Day54/G4/P0保持部分完成**：下一项明确同会话在途策略并接有限追问/候选，让已确认槽位实际影响导购结果，再接Top-3理由、普通搜索回退和UI；本轮只有可靠接收与既有RAG传输，不能冒充完整多轮导购。

### 2026-10-24 BE-Day 54 内部导购轮次提交与消息快照（21:38–21:41验证）

- 新增内部GuideTurnCommitService及V16增量表：当前owner/revision锁下，把用户消息、PENDING助手消息和guideSlots/guideRound/guideTurnId/guideRevision快照与待投影记录在同一MySQL事务提交，再独立投影Redis。相同request UUID/原始输入幂等，不同输入409；最多5个已接收用户轮次，包含后续失败/取消。
- Redis仅从base revision写固定目标；已是目标只确认、不再加一或续TTL。SQL失败不推进新记录，Redis已写而SQL确认失败可协调；重置/变化/过期不从历史恢复。既有状态/提案操作先协调当前owner已提交记录，认领不转移游客状态或pending记录。助手状态流转及恢复SQL保留快照。
- 最终全量单测569/569；新提交6项、迁移1项及受影响SSE12/确认1/状态1项，共21项定向集成通过；其中确认58次、状态45次HTTP。前两轮初始化/测试MySQL触发器夹具失败不计通过。V15旧消息升级V16与重复迁移通过，未升级开发或共享数据库。
- 契约`backend/docs/day65/guide-turn-commit-contract.md`；证据`evidence/guide-turn-commit-{observations,http-regression,summary,manifest}-20261024.json`。按实际运行类名统计单测，排除target陈旧XML。旧manifest保留为历史，新源码以本轮hash绑定。
- **尚无公开导购聊天接线，不关闭Day54/G4/P0**。下一项是幂等聊天接收、唯一生成启动与当前owner/revision/终态复核；历史APPLIED不等于当前状态或再次模型调用授权。之后接有限追问、候选/Top-3理由和普通搜索回退；后台投影、Redis故障转移和正式质量另验。

### 2026-10-24 BE-Day 54 导购预览与明确确认（09:33验证，21:22接续闭环）

- 新增会话下POST guide-proposals及同路径/confirm，将模型映射预览接到当前owner/revision约束的明确确认。模型前后重查归属，调用期间不持有会话锁；游客需可信Origin，非owner管理员同样404。客户端只提交令牌/revision/布尔true，不能提交槽位或轮次。
- 首次成功预览只建立空revision屏障；服务器保存规范槽位及目录指纹，最长3分钟且受当前状态/会话寿命限制。确认重新核验目录，以standalone Redis双key Lua应用槽位并记录已应用快照；同令牌并发/重复得同revision，重置/编辑/过期后不恢复旧状态。保留guideRound，不写聊天消息。
- 09:33实际全量单测 **567/567**（新增13项）、最终GuideProposalHttpIT **1/1**、**58次真实HTTP**通过，11次本地合成Chat HTTP与预算一致；模型期间认领/重置、目录变化、坏缓存及Redis/MySQL故障恢复均覆盖。首轮两处测试断言编译错误已修复，失败不计通过。
- 21:22接续未重跑测试；1065份声明源码/构建/迁移与归档证据一致，现存JUnit摘录匹配。两份/private/tmp原日志已不在磁盘，原摘要hash不代表原日志现存；如实记录于guide-confirmation-closeout-20261024.json，不重写旧证据。
- 契约backend/docs/day65/guide-confirmation-contract.md，证据guide-confirmation-manifest-20261024.json，报告为当日Day54导购预览与明确确认。另一后端聊天已恢复检查知识发布；每轮重新只读核对文件范围，避免Maven输出争用，不擅自发送消息。
- 下一项为有限轮次聊天提交与guideSlots/guideRound消息metadata，先明确SQL消息与Redis推进的失败/重试边界，再接候选/追问。确认状态不等于聊天完成，Day54、G4/P0未关闭；正式provider/索引数据与全角色验收仍待补。

### 2026-10-24 BE-Day 52 受控目录映射与确认预览

- 新增内部 `GuideSlotMappingService`，串接当前消息提案、保守否定/冲突阻断和catalog只读映射；分类需祖先均启用且未删的有效叶类，规格需该分类有效SKU属性的OPTION精确值，品牌需启用未删且名称唯一。名称/code二进制精确比较，最多2行检测歧义；未知、歧义、选项变更或同轴重复整份拒绝，不猜测ID或静默覆盖。
- 排除品牌需窄形式明确引文，剩余全文可识别否定/转折/替换/选择/预算方向标记转澄清。该词法规则不证明语义完整，全部成功仍为 `REVIEW_REQUIRED`、`requiresConfirmation=true`；无自动状态应用、确认HTTP或消息写入。TEXT/NUMBER/BOOLEAN轴规范化及真正搜索回退仍未实现。
- 全量单测 **554/554**（新增13项）、`GuideSlotCatalogMappingIT` **1/1**，首轮通过。18项观测、17次本地合成Chat HTTP与Redis预算17一致；动态目录停用/软删/歧义/选项移除/非SKU/同轴冲突/恢复及禁用Prompt门禁通过。消息/trace/guide-state key均0，无导购业务HTTP。
- 契约 `backend/docs/day65/guide-slot-mapping-contract.md`，证据 `backend/docs/day65/evidence/guide-slot-mapping-manifest-20261024.json`，报告为当日Day52受控目录映射与确认预览；无迁移/前端修改。
- 下一项优先接显式确认后的owner/revision核验、有限轮次聊天提交与guideSlots/guideRound消息metadata，再串候选与追问；预览不等于已应用状态。正式provider/索引数据、语义黄金集及系统全角色验收仍待补，Day52/54、G4/P0未关闭。

### 2026-10-24 BE-Day 52 模型槽位提案契约

- 新增内部 `GuideSlotExtractionService`：仅输入当前消息，在启用模板的ACTIVE版本与内容hash门禁后调用生产ChatClient。固定结构约束在system消息，当前消息以独立user JSON数据传入；无历史/身份/长期偏好读取，无状态或聊天写入，无工具调用或额外重试。
- 提案只含分类/场景标签、预算、原文规格名值及排除品牌，每项附当前消息逐字引文；不生成categoryId或SKU规格编码。严格拒绝重复键、未知/缺失字段、尾随内容、代码围栏、错误类型、超限、不完整输出、未引用标签和虚构预算边界；金额须有明确元/人民币/CNY上下文，不转换币种。
- 内部SEARCH_FALLBACK仅表示调用方应转普通搜索，不代表已执行搜索或完成HTTP入口；Prompt/模型/结构失败均丢弃整份提案，每日调用门禁保留RateLimitException/Retry-After。字面引文验证不能证明否定、转折或语义蕴含，业务映射及应用前冲突规则仍待实现，不能自动套用为硬条件。
- 全量单测 **541/541**（新增12项），`GuideSlotExtractionProviderIT` **1/1**，首轮通过。17项观测、12次实际本地合成Chat HTTP及Redis预算12次一致，第13次被每日门禁阻断且没有新增HTTP；缺/DRAFT/禁用/坏hash Prompt不发请求，ACTIVE v1→v2版本映射、坏JSON/重复/尾随/虚构数值/截断/空提案、provider429/503/超时均验证。
- 消息/trace/导购状态key均0；无业务导购HTTP、语义质量或正式provider验收。无迁移或生产模板初始化。契约 `backend/docs/day65/guide-slot-extraction-contract.md`，证据 `backend/docs/day65/evidence/guide-slot-extraction-manifest-20261024.json`。
- 下一项继续提案的受控分类/规格映射及否定/冲突验证，或Day54有限追问/候选编排与guideSlots/guideRound消息metadata；先核对并行聊天。Day52/54、G4与P0仍未完成，不能把回退决策或提案DTO当作完整导购接线。

### 2026-10-24 BE-Day 54 显式短期槽位与重置接口

- 新增会话下 `GET/PUT .../guide-state` 与 `POST .../guide-state/reset`，沿用登录JWT/已有游客cookie，每次以MySQL当前ACTIVE、未删、未过期会话归属为准。跨用户/游客及非owner管理员404；游客写操作要求可信Origin，成功no-store，不签发新的游客证明。
- Redis按会话ID与owner域指纹隔离，Lua按随机revision原子CAS并设置TTL；默认30分钟（可配10秒至1小时），写入截短至会话剩余寿命，读取不续期。完整替换显式槽位保留guideRound，reset写新修订号的空记录作为屏障，过期/缓存缺失返回明确空状态，不从消息/长期偏好回填；认领后不自动导入游客槽位。
- 内部advance原子提交槽位与轮次，默认上限5（可配1–5），上限后409；客户端传guideRound被既有严格JSON契约400拒绝。尚未生成追问，也未把这些状态快照写入聊天消息metadata。
- 全量单测 **529/529**（新增8项），最终 `GuideStateHttpIT` **1/1**、**45次实际HTTP** 按预期通过。真实登录/游客cookie、并发一胜一409、迟到修订号/重置隔离、轮次上限、Redis真实过期与格式损坏、Redis暂停/恢复、MySQL满池/恢复、非空游客槽位认领隔离均验证；5次advance是内部应用调用，消息行数仍0。
- 首轮测试var复合声明编译错误、随后将未知guideRound误期望为200的断言均已修正并保留失败记录；业务源码未因该断言修改。首次专项通过后补强认领前非空夹具，最终定向通过，不重复累计为多项验收或重跑529项。
- 契约 `backend/docs/day65/guide-state-contract.md`，证据 `backend/docs/day65/evidence/guide-state-manifest-20261024.json`。无迁移、前端、真实provider调用。MySQL/Redis无分布式事务，响应/提交错误后的缓存写入可能结果未知，应GET新revision再重试。
- **Day54仍部分完成，G4/P0未关闭**：下一项接有限追问/候选编排与guideSlots/guideRound消息metadata，模型槽位抽取、导购聊天整体限流/解释、正式provider/索引数据和B01健康/前端仍独立待验；先复核并行聊天文件范围。

### 2026-10-24 BE-Day 53 导购向量候选应用边界

- 新增 `GuideCandidateService` 与有界显式条件Schema，执行生产Embedding客户端→已发布商品alias的kNN→catalog应用层当前事实复核。支持精确叶分类、预算、SKU规格、排除品牌及可选库存；场景只参与语义向量，不伪装成硬条件。读取不创建索引/切alias，不调用关键词或MySQL全目录搜索。
- 预算与全部规格在ES的同一个nested SKU条件内预过滤；MySQL只查询ES选中的最多100个ID，并重新要求同一有效SKU满足预算/规格/库存。返回匹配价格与SKU属于同一SKU，过滤下架/改价/改规格/排除品牌/禁用SKU与仓库/软删等滞后事实，保持向量排名。
- `candidateCount`是前100候选窗口的当前有效数量，不能作为全目录精确总数；窗口满另标记，超过20提示需收窄。依赖失败抛安全不可用异常，不作为成功空结果，也不切换未批准provider。Embedding+ES阶段沿用有界执行器和4秒默认上限。
- 全量单测 **521/521**（新增6项，含超时取消、Schema边界、排名/窗口和依赖失败），最终 `GuideVectorCandidatesIT` **1/1** 通过。12个合成商品、9项阶段观测、10次本地合成Embedding HTTP，当前候选2→下架后1→排除品牌后0→依赖恢复后2；ES缺alias/暂停、Embedding503/维度错误均明确失败。未将内部应用专项描述为导购HTTP验收。
- 首轮测试编译同名导入错误、Mockito重设异常桩错误及初次IT索引准备传输失败均保留且不计通过。最终仅把测试socket从1秒调为5秒，避开writer的wait_for刷新等待；业务上限未改，定向IT通过，全量单测不重复计数。
- 契约 `backend/docs/day65/guide-candidate-contract.md`，证据 `backend/docs/day65/evidence/guide-candidates-manifest-20261024.json`。无迁移、前端或真实provider调用。自然语言槽位抽取、导购HTTP/权限限流、会话归属、Redis短期槽位/reset、guideSlots/guideRound消息快照、Top-3/RAG理由仍待接；**G4及P0 Gate未关闭**。
- 下一项优先Day54按会话归属隔离短期槽位与reset，再接候选编排/消息快照；每轮先核对并行聊天与当前计划。B01实时健康/界面及正式provider/索引数据仍独立待办。

### 2026-10-24 BE-Day 56 B01 角色化待办计数切片

- 新增 `GET /api/v1/admin/dashboard`，按数据库工作角色与各项权限的交集返回授权计数，多工作角色取并集；商品待审核、商品/知识失败索引任务、有效活跃会话、待履约订单仓库组及未关闭告警均有明确口径。单一管理员只取告警卡片；显式兼任履约角色时才取得对应全局仓库计数。
- 履约人员每次按当前 `sys_user_warehouse` 授权计数，忽略客户端角色/仓库参数，签名 JWT 的高权限角色声明不能覆盖数据库角色；禁用仓库排除。只读单次 SQL，不读取会话原文、地址明文或执行健康探针。
- 查询故障返回 `degraded=true`，指标 `UNAVAILABLE/ERR-009` 且省略 `count`，不伪装为零；鉴权依赖不可用仍遵守既有拒绝契约。成功响应 `no-store`。
- 全量单测 **515/515**、最终 `DashboardRoleCountsHttpIT` **1/1**、**22 次真实 HTTP** 按预期通过，包含8账户登录、消费者/匿名拒绝、角色隔离、同一JWT调仓后计数变化、明确多角色全局范围、数据库满池降级与恢复。首次夹具缺必填创建人字段失败保留，不计通过；修复仅涉及合成夹具。
- 契约 `backend/docs/day65/dashboard-counts-contract.md`，证据 `backend/docs/day65/evidence/dashboard-counts-manifest-20261024.json`。无迁移或前端修改。B01计数切片完成，实时健康摘要、快捷入口/任务明细及前端接入仍未完成；合成计数夹具不替代业务创建整链、正式数据或系统P0验收。
- 下一项核对Day53–55向量导购、短期槽位/guideRound的实际缺口，或继续B01独立健康摘要；先复核并行聊天文件范围。**P0 Gate仍未关闭**。

### 2026-10-24 BE-Day 65 知识发布与真实 RAG 引用闭环

- 新增独立 `KnowledgePublicationJourneyHttpIT`，从真实 FAQ 创建/提交/审核进入 inline 知识任务，调用生产租约与索引 executor，经本地合成 Embedding HTTP、独立 ES/IK、发布 HTTP 和真实检索 RAG SSE，验证发布/停用/回滚可见性。未注入检索、身份或业务 mock。
- 整链首轮暴露生产缺陷：ES 文档 ID 为 `versionId:chunkNo`，检索适配器直接传给要求数据库分块 ID 的引用链，导致模型已输出 token 后 error。现按文档 ID 批量解析真实 `ai_knowledge_chunk.id`，要求 ACTIVE/ENABLED/INDEXED，并核对来源、版本、hash、页码，缺失/不符拒绝使用；无迁移或 ES ID 格式变更。
- 全量单测 **511/511**、最终整链 **1/1**、**27次真实HTTP** 按预期通过：索引成功仍不自动激活，发布前无证据且不调用 Chat；ES 验证不可用503无发布副作用；发布后真实引用落库；停用后即使 ES 文档仍在也不被调用，验证回滚后恢复。
- 最终1个chunk/ES文档、2次Chat和3次Embedding本地HTTP调用、2条持久化引用、3条知识生命周期审计、source版本3。证据 `backend/docs/day65/evidence/knowledge-publication-journey-manifest-20261024.json`，首轮失败另行保留且不计通过。
- **P0 Gate仍未关闭**：本轮为合成二维向量/固定回答，worker显式执行；不替代正式provider/索引数据、文件上传、周期调度、并发发布或检索质量验收。后续按角色矩阵复核剩余后端缺口及正式数据/provider授权范围。

### 2026-10-24 BE-Day 65 CS-01 客服只读咨询队列

- 新增 `GET /api/v1/admin/cs/conversations`，使用既有 `cs-conversation:read` 权限与数据库 RBAC；支持时间、意图、满意度、知识命中、工具失败、会话状态及有界分页，列表返回 `no-store`。
- 最近一次可见 assistant 消息决定 trace/反馈，不混用旧回答事实；已删/过期会话隐藏。摘要仅由限定状态类别拼接，SQL 不读取标题、正文、用户身份、游客凭据、反馈原文或工具参数；无工具调用证据保留未知，不伪装成 false。
- 全量单测 **510/510**、最终集成 **1/1**、**30 次真实 HTTP 请求**全部符合预期。包括4角色真实登录、权限拒绝、稳定分页、软删/过期、最新流式回答覆盖旧反馈、工具审计错误筛选，以及数据库池满时503和释放恢复。
- 证据 `backend/docs/day65/evidence/support-queue-manifest-20261024.json`，完整语义见 `backend/docs/day65/support-queue-contract.md`；无新增迁移，无工单创建/人工接管。前端 `/admin/cs/tickets` Mock 尚未接入本会话队列，不据此关闭 UI/Day59 或整体 P0 Gate。
- 下一项继续知识发布至真实检索可见（避开其他活跃聊天范围），并完成正式 provider/索引数据等独立验收；P1质量报表/接管不提前计完成。

### 2026-10-24 BE-Day 65 商品发布与搜索整链

- 新增真实商品状态 HTTP→MySQL Outbox→生产 worker→本地合成 Embedding HTTP→独立 ES/IK→公开搜索流程，19 次 HTTP 断言、模块边界 **5/5**、整链 **1/1** 通过，无业务代码/迁移修改；历史全量 507 单测未重跑。
- 上架详情可读，但 alias 未发布时搜索 503；worker 不自动切 alias，测试确认完整合成快照后显式执行部署发布操作。下架在 ES 投影同步前已过滤失效卡片，之后写 tombstone，非上架投影不调用 Embedding。
- 重新上架必须再经待审核，直接 OFF_SALE→ON_SALE 为 422；ES 暂停时 Outbox/任务 RETRY_WAIT、投影版本不假推进、搜索 503 而详情可用。恢复后真实重试成功，旧租约拒绝，MySQL/search/ES 版本均 5，5 条 Outbox 已发布。
- 证据 `backend/docs/day65/evidence/product-publication-manifest-20261024.json`，详情见当日商品发布报告；初始商品/SKU/主图元数据为 fixture，未将其当作商品创建/媒体上传全流程，也不替代正式模型/索引或调度验收。
- **P0 Gate 仍未关闭**：继续知识发布至检索可见、客服队列/质量及正式 provider/数据验收。

### 2026-10-24 BE-Day 65 审计导出恢复与文件回收

- 新增失败导出文件回收：只匹配任务、配置桶、固定 key、EXPORT 类型与创建人，先删对象再软删元数据；失败保留候选，后续扫描重试。每批 50，不影响正常 RUNNING/SUCCEEDED。
- 新增超龄 RUNNING 终止扫描，默认 900 秒，可配置 `smart-mall.admin.audit-export.max-running-age-seconds`；超龄转 FAILED/EXPORT_WORKER_TIMEOUT，旧 worker 不能发布，不自动重新申请或生成。该阈值在扫描时生效，不是心跳或实时中断策略。
- 全量单测 **507/507**、扩展审计整链 **1/1** 通过，验证存储不可用时保留候选、恢复后真实遗留对象清除、模拟停滞任务回收、迟到完成拒绝，以及桶/创建人/业务类型不匹配均不删。未新增迁移。
- 配置及边界见 `backend/docs/day65/audit-export-recovery.md`，证据 `backend/docs/day65/evidence/audit-recovery-manifest-20261024.json`。仅模拟领取后停滞并显式调用恢复，不将其描述为真实进程崩溃或调度计时验收；长期晚到写入与存储级对账仍独立待验。
- **P0 Gate 仍未关闭**：继续商品/知识发布、客服队列/质量及正式 provider/索引数据。

### 2026-10-24 BE-Day 65 审计查询与导出整链

- 真实 MySQL 审计列表复现 BIGINT UNSIGNED 操作者 ID 直接强转导致 500；改用 JDBC 显式 Long 读取，普通/空操作者及 keyset 分页均补证，无迁移或权限放宽。
- 新增真实 HTTP/JWT/RBAC/MySQL/Redis/MinIO 整链：查询脱敏、申请、自审拒绝、独立审批、CSV 生成及公式防护、两个并发下载恰好一个成功、一次下载审计、过期对象和元数据清理通过。
- 临时 MinIO 暂停时任务/文件均 FAILED、无可用结果文件，恢复后新申请成功而旧失败任务不误转成功。故障期间对象删除尝试会失败，未宣称所有失败对象已清除；调度存活/崩溃恢复与失败对象后续清理仍有独立验证边界。
- 全量单测 **505/505**、最终审计 HTTP 整链 **1/1** 通过。Worker 显式 poll/cleanup，周期调度延后；仅合成审计数据及临时容器，不计为生产调度/容量验收。证据 `backend/docs/day65/evidence/audit-export-manifest-20261024.json` 与当日审计整链报告。
- **P0 Gate 仍未关闭**：继续商品/知识发布、客服队列/质量、正式 provider/索引数据及导出任务恢复边界。

### 2026-10-24 BE-Day 65 证据完整性自动校验

- 新增 `backend/tools/p0-gate/verify_evidence.py`，兼容 Day64/Day65 三种现有 hash 清单格式，识别源码变化、证据损坏/缺失、仅源码快照和无效清单；拒绝越界、认证路径、符号链接及覆盖已有证据文件，不改写历史 hash。
- 工具专项 **12/12** 通过，覆盖缺失/篡改、重复 JSON 键、歧义格式、路径与符号链接拒绝、历史路径兼容、已有证据保护。盘点 10 份清单：6 份声明文件匹配、4 份源码变化，证据文件均匹配；后者包含历史改动前快照，不等于新业务回归失败。
- 快照见 `backend/docs/day65/evidence/evidence-freshness-final-20261024.json`；工具始终输出 `gate=NOT_EVALUATED`，文件匹配不能替代测试结果、依赖覆盖或全角色验收。P0 Gate 保持未关闭。
- 本轮审计导出测试与另一活跃后端聊天发生同路径并行修改，已停止重复编辑/执行；该次构建未形成审计通过证据。后续先识别活跃工作的文件范围，选择独立切片，避免共享源码及 Maven 输出目录竞争。
- 详情见 `今日完成报告-2026-10-24-后端-Day65证据完整性校验.md`；下一项继续未覆盖的商品/知识发布或独立验收缺口，审计导出以最终实际执行证据为准。

### 2026-10-24 BE-Day 65 完整购物真实 HTTP 流程

- 新增 `ShoppingJourneyHttpIT`，**32 次真实回环 HTTP 请求**串起注册/登录、商品详情、加购、地址、预览、建单及同键重放、模拟支付及重放、两仓领取/发货、签收及重放；订单/支付/预占未预置，四个参与账户均通过实际登录获得 token，无 mock 或测试身份注入。
- 验证游客订单 401、他人地址/订单/付款/签收 404、消费者后台入口与履约人员越权仓库 403；提前签收和重复发货 409。最终订单 COMPLETED，成功支付 1、预占流水 2、扣减流水 2，现货 7→4、预占归零、已发 3、ORDER Outbox 1、完成日志 1。
- 模块边界 **5/5**、整链集成 **1/1** 首次通过，无失败/错误/跳过。仅预置合成商品库存及员工角色范围，未改业务代码/迁移，未重跑历史全量 505 单测。
- 证据 `backend/docs/day65/evidence/shopping-manifest-20261024.json`，详情见当日完整购物 HTTP 流程报告。范围为后端真实 TCP/HTTP/SQL/Redis 和模拟支付，不涵盖浏览器、真实支付/物流、模型或生产容量。
- **P0 Gate 仍未关闭**。继续商品/知识发布、管理员审计查询/导出、客服队列/质量及正式 provider/索引数据独立验收。

### 2026-10-24 BE-Day 65 FAQ 审核与 RBAC 审计回滚

- FAQ 正常审核流程升级为真实签名 JWT/MySQL CUSTOMER_SERVICE 角色与 Redis；作者自审拒绝、审核入 inline 知识/PENDING 任务、解析和审计不含问答原文均通过。未将入队等同 ACTIVE 发布或真实 ES/Embedding 验收。
- 新增真实连接中断：FAQ 已创建知识与任务、写审计前断连，版本/审批引用及知识/任务/审计全部回滚；原乐观版本重试成功且不重复入队。RBAC 已替换角色并撤销会话、审计前断连，角色/会话/审计与缓存可见权限均恢复原状，重试只提交一次。
- 模块边界 **5/5**、FAQ **3/3**、管理员角色管理 **9/9** 通过；真实连接故障 503，审计触发器业务失败 500，未新增业务代码/迁移。本轮未重跑历史全量 505 项单测。
- 证据见 `backend/docs/day65/evidence/faq-rbac-manifest-20261024.json` 和当日 FAQ/RBAC 审计回滚报告。当前源码/用例与旧夹具证据分别保存。
- **P0 Gate 仍未关闭**。下一项补完整注册/购物车/预览建单至签收、商品/知识发布和管理员审计查询/导出；客服队列、质量业务以及正式 provider/索引数据仍需独立验收。

### 2026-10-24 BE-Day 65 事务断连回滚与恢复

- 支付与发货在执行部分事务写入后真实终止当前 MySQL 连接，复现回滚异常将连接故障包装为 `TransactionSystemException`，原 API 错误返回 500。新增窄范围识别连接资源异常及 SQLState 08，返回脱敏 503 `ERR-009`、`Retry-After: 1`、`no-store`；非连接事务错误仍保持 500。
- 支付半写入、订单 PAID/金额/版本全部回滚，同键重试与重放只留 1 笔支付；发货已扣库存与版本恢复、订单项/流水/物流事件无半写入，恢复发货与重复拒绝不重复扣减。仅终止独立合成 `_it` 库中测试自身事务连接，未操作开发数据库。
- 全量单测 **505/505**、支付 **6/6**、履约 **21/21** 通过；公共测试夹具修正上一轮履约用例对 auth.domain 的直接依赖，模块边界规则保持原样。未新增迁移或自动重放。
- 503 不表示提交一定未发生；本次故障在 COMMIT 前注入，提交阶段未知结果应查询事实或沿用原幂等键，契约已注明。证据见 `backend/docs/day65/evidence/transaction-disconnect-manifest-20261024.json` 与当日事务断连报告。
- **P0 Gate 仍未关闭**：继续 FAQ 审核入知识、管理员 RBAC/审计及业务故障回滚；完整购物起点和正式 provider/索引数据独立待验。

### 2026-10-23 BE-Day 65 交易履约与仓库边界复验

- 当前源码支付 **5**、订单状态机 **7**、履约 **20**、库存调整 **6**，共 **38 项集成通过**；绑定测试用例及交易/履约/授权/迁移源码 hash，未重跑历史 499 项单测。
- 新增同一订单模拟支付→两仓领取/发货→签收与重放，用真实签名 JWT、MySQL RBAC、Redis、SQL 事务验证，未注入测试身份；覆盖他人付款/签收、消费者领取、越权仓库、提前签收。最终支付 1 条、完成日志 1 条、发货扣减流水 2 条，现货和其他订单预占一致。
- 起点是合成待支付订单和预占事实，请求经 MockMvc；不声称覆盖注册/加购/预览建单或真实 TCP 的完整购物链路。四套测试关闭后台 worker 和上下文，避免触碰开发 Redis 或容器退出后的后台重连。
- 首轮新测试将仓库越权误断言为 404，已按现有 403 契约修正并完整复测履约 20 项；生产响应未改。详情与证据见 `今日完成报告-2026-10-23-后端-Day65交易履约与仓库边界复验.md`、`backend/docs/day65/evidence/trade-manifest-20261023.json`。
- **P0 Gate 保持未关闭**。下一项补交易/履约写入中依赖失败的回滚/恢复，并继续 FAQ 审核入知识、RBAC/审计及完整购物起点；正式 provider/索引数据仍须独立验收。

### 2026-10-23 BE-Day 65 全角色 HTTP 入口门禁与验收矩阵

- 新增 `RoleAccessGateIT`，真实 HTTP、签名 JWT、MySQL RBAC 与 Redis，未注入测试身份或 mock 业务服务；**13/13** 通过，28 次 HTTP 断言。
- 五种单一数据库角色正常入口均 200；token 故意声明更高/不同角色时，授权仍遵守数据库事实，越权入口 403。单一平台管理员不能仅凭 token 中 CUSTOMER 声明进入购物车。
- 每角色冷 RBAC 回源遇到满连接池均返回脱敏 503 `ERR-009`、`Retry-After: 1`、`no-store`，释放后恢复 200；另覆盖游客受限、客户地址 owner 隔离及禁用账户清缓存后旧 JWT 被拒绝。
- 矩阵见 `backend/docs/day65/role-acceptance-matrix.md`，区分本轮角色入口、历史模块报告与缺失的整链/业务依赖演练。历史 JUnit 报告未绑定当前源码，不重计为当前 Gate 通过；既有 RAG 6 个源码和 2 个证据 hash 复核一致。
- 本轮没有业务代码或迁移变更，未重跑历史 499 项单测；新集成测试已编译执行。**P0 Gate 仍未关闭**。下一项为消费者支付/订单/履约和仓库权限专项的当前源码重放，再补运营/管理员业务故障与正式 provider/索引数据验收。

### 2026-10-23 BE-Day 65 RAG HTTP/SSE 延迟补证

- Docker socket 已恢复；按运行时审批执行隔离 MySQL/Redis 与本地合成 provider 的 `RagHttpStreamIT`，**12/12** 通过，无失败、错误或跳过，包含回放归属、取消/超时、配额、依赖故障与事务回滚。
- 已补齐此前阻塞的真实应用 HTTP/SSE 延迟观测：预热 5 次、正式 30 次，无错误；客户端首内容 token p50/p95 **107.218/115.658ms**，done **203.059/222.755ms**；逐次核验 `ai_trace` 首 token/生成/总耗时、消息完成状态及引用落库。
- 证据及源码 SHA-256 归档为 `backend/docs/day64/evidence/rag-sse-*20261023.json`。检索为合成 fixture，provider 人为等待 80ms+80ms；不代表真实模型、ES/Embedding 延迟或生产 SLA。本轮未改业务代码或迁移，未重跑历史 499 项单测。
- Day 65 P0 Gate **仍未关闭**；下一项按角色/核心流程建立当前验收证据矩阵并补齐缺口。正式 provider、正式索引/数据和全角色系统验收仍须独立完成，不能用本轮传输验证替代。
- 详情见 `docs/05-评审与报告/今日完成报告-2026-10-23-后端-Day65-RAG流式延迟补证.md`。

### 2026-10-22 BE-Day 65 P0 Gate 复核进度

- 后端单元测试从 Day 64 的 496 项扩至 **498/498**，全部通过；RAG 首 token/生成/总耗时计时单测 2/2 通过。
- 运行 `RagHttpStreamIT` 以补 AI SSE 首 token/完成延迟基线时，沙盒内回环监听受限；经授权的沙盒外重试随后确认当前环境没有 Docker socket（`/var/run/docker.sock`），Testcontainers 无法启动 MySQL/Redis。没有生成可用的真实 HTTP/SSE 基线，也没有修改测试规避依赖。
- 新增 `/api/v1` Controller 路径契约门禁扫描应用包内 class，并按 Spring 注解元数据发现直接/组合 `@RestController`，校验类级与方法级映射组合；避免只按 `*Controller` 文件名发现类。门禁定向测试 1/1、全量单测 499/499 通过。
- Day 65 P0 Gate **仍未关闭**：499/499 单测及无容器 `ModelProviderHttpIT` 11/11 通过；正式 provider 与正式索引/数据未验收，AI 延迟 HTTP 证据受 Docker 环境阻塞；不把模块验证等同于系统级 Gate。恢复 Docker 后重跑 `RagHttpStreamIT` 并继续按矩阵复核剩余 P0 端到端证据。
- 详情见 `docs/05-评审与报告/今日完成报告-2026-10-22-后端-Day65-P0Gate复核.md`。

### 2026-10-22 BE-Day 64 结算下单批量读取与真实 HTTP 写基线

- 实测 20/100 条明细建单逐条查询 SKU 事实；改为每批最多 500 个去重 ID，1/20/100 条明细均只读 1 批，仍逐条校验价格、可售状态和归属，库存加锁及订单/库存/Outbox 事务不变，无新迁移。
- 本机真实 HTTP 建单 p50/p95：20 条由 43.932/78.800ms 到 27.482/34.495ms，100 条由 131.587/299.798ms 到 75.647/99.163ms；单条由 12.485/19.746ms 到 15.471/42.082ms，未观察到所有场景统一变快，不宣称生产 SLA 或吞吐容量。
- 每轮 278 个测量 HTTP 请求通过；8 个同键并发只创建 1 张订单、7 次重放。合计 106 张订单、4,335 条订单项/库存流水和件数预占、106 条 ORDER Outbox 一致，无超卖、购物车清空。
- 增加批次边界与 6 类事实变化后拒单验证；全量单测 **496/496**、最终结算集成 **23/23** 和写基线 **1/1**。结算测试显式关闭上下文，避免临时容器退出后的旧连接池重连影响后续测量。
- 证据与源码 hash：`backend/docs/day64/evidence/order-write-manifest-20261022.json`；详情见 `今日完成报告-2026-10-22-后端-Day64结算下单批量读取.md`。Day 64 继续 AI 首 token 与延迟观测，正式 provider 和全链路 P0 Gate 尚未关闭。

### 2026-10-22 BE-Day 64 HTTP 读取基线与缓存连接池隔离

- 真实回环 HTTP 复现并修复 RBAC/字典缓存命中仍申请数据库事务的问题：事务收缩至数据库 Repository，缓存命中不借连接；满池时字典与纯 Redis 预算路径继续 200。
- 修复 JWT 已校验、RBAC 回源遇到连接池耗尽时被错误页转成 401 的问题：过滤器依赖异常返回固定脱敏 503 `ERR-009`、`Retry-After: 1`、`no-store`；非法 token 保持 401，提交撤权后的同一 JWT 保持 403。
- `HttpResourceBoundariesIT` 7/7：3 连接测试池饱和后数据库读请求约 3 秒返回 503、释放后恢复；字典 TTL/损坏缓存回源与有限 TTL、角色提交失效、20 并发 HTTP 搜索恰好 5 放行/15 限流（伪造转发头无效）均通过。
- `CoreHttpBaselineIT` 复用 1 万商品合成数据：6 接口 180 次顺序样本、8 客户端 160 次混合样本无错误；目录 p50/p95 49.563/70.646ms，购物车 5.986/7.338ms，订单列表 4.390/5.470ms；连接池峰值 8，结束活动/等待连接归零。仅本机暖缓存有限闭环观测，不宣称生产 SLA。
- 全量单测 **496/496**；角色/字典既有回归 12/12、资源 HTTP 7/7、HTTP/JDBC 基线各 1 项通过。证据见 `backend/docs/day64/evidence/http-resource-manifest-20261022.json`。
- Day 64 继续结算/下单写链路及 AI 首 token/延迟基线；当前 HTTP 证据为核心读取，未计为全链路 P0 Gate 完成。

### 2026-10-22 BE-Day 64 核心读取 SQL 与基线首轮

- 新增独立 MySQL 合成性能数据与可复现基线：1 万商品/文件/媒体、3 万 SKU/库存/规格、100 条购物车行、1000 订单/3000 订单行；每路径预热 5 次、测量 30 次，记录原始延迟、p50/p95、错误率、SQL 次数、JSON EXPLAIN 与实际 EXPLAIN ANALYZE。
- 发现并修复目录第一页的展示子查询在全部 1 万匹配商品上执行的问题：先筛选排序得到有限页面 ID，再读取封面/默认 SKU；价格条件和排序仍使用完整匹配集最低有效 SKU 价格。展示子查询由各 10000 次降至各 20 次。
- 发现订单图片快照按 object_key 查文件无法利用以 bucket 开头的唯一索引；新增 V15 `(object_key,deleted_at,id)` 索引，保留原有跨桶最小未删除文件 ID 语义，不修改旧迁移。
- 最新本地 JDBC 观测：目录 20 条 p50/p95 为 41.150/92.169ms（修改前 110.779/177.482ms），订单 20 条为 1.622/2.255ms（修改前 24.836/28.881ms）；5 个路径 SQL 次数为 2/1/5/2/3，150 个测量样本均无错误。它不包含 HTTP 或并发容量，不能当作生产 SLA。
- 全量单测 492/492；目录 API 7、Outbox 兼容 15、Flyway 1、基线 1 共 24 项集成通过；另补已有 1 万文件行的 V14→V15 在线索引升级及基线 1/1 通过，文件行数不变。原始证据和最终源文件 hash 归档于 `backend/docs/day64/evidence/`。
- 后续连接池饱和、缓存失效、限流与真实 HTTP 读取基线已补证（见上条）；Day 64 仍继续结算/下单等写链路和 AI 延迟基线，未对既有开发数据库执行迁移。

### 2026-10-22 BE-Day 63 ES 与模型故障业务隔离

- ES 整应用失联/恢复场景通过：已有 MySQL 商品存在时，搜索仍返回 503 `ERR-009`、`Retry-After: 5`、`no-store` 与分类浏览提示，不把数据库商品伪装成搜索结果；商品详情、结算和幂等订单继续可用；同一 ES 进程恢复后重新搜索成功。
- 合成本地 Chat/Embedding HTTP 同时返回 503 时，混合搜索保留真实 BM25 结果，明确 `BM25_FALLBACK/EMBEDDING_UNAVAILABLE`；Chat provider 返回脱敏的不可用异常。下单与同键重放不新增任何模型调用。合成服务恢复后 Chat completion 与混合搜索均恢复。
- 当前 `CheckoutPreviewIT` **17/17** 通过；与已通过且生产代码未再变化的知识完成/重试 13 项、模型 HTTP 11 项合计 **41 项**。全量单测最新结果仍为 **492/492**。证据见 `今日完成报告-2026-10-22-后端-Day63ES与模型业务隔离.md`。
- 验证边界：HTTP API 经整应用 MockMvc；Chat 在真实 provider 适配器边界注入，本轮不重报为完整 AI SSE 验收；SSE 故障行为沿用首轮专项证据。真实 provider、正式索引/数据验收与 MCP P1 执行器仍独立待办，不据此关闭整个 P0 Gate。

### 2026-10-21 BE-Day 63 MinIO 业务隔离与知识依赖重试

- MinIO 客户端增加可配置有限超时：连接 2 秒、写入/读取 5 秒；YAML、Compose 和示例变量同步，原有五参数构造保持兼容。
- 整应用验证 MinIO 失联期间上传返回脱敏 503 且文件为 `FAILED`，结算与幂等下单继续可用；同一 MinIO 进程恢复后上传成功，失败记录不会被误激活。
- 知识解析读取 MinIO 失联、Embedding 请求级瞬时故障耗尽后，任务按租约与次数门禁原子进入 `RETRY_WAIT`；沿用 30 秒指数退避与 `max_retry`，超限变为 `FAILED`，不会自动发布或无限重试。额度耗尽、调用上限、维度错误和损坏文档继续走原有失败路径。
- 实测 MinIO 读取故障后任务重试等待，恢复后重新领取并解析至 `SPLIT/INDEXING`；未到期不能领取，过期/转交租约不能重试或写失败，次数耗尽不能继续增长。
- 验证：后端全量单测 **492/492**；本轮集成 **39/39**（结算/MinIO 15、知识完成与重试 13、本地模型 HTTP 11），均无失败、错误、跳过；Flyway V1→V14 通过，无新增迁移。
- 后续状态：ES 整应用搜索停机/恢复、Chat/Embedding 故障下交易独立性已于 2026-10-22 补证（见上条）；MCP 执行器仍属未实现 P1，不将其注册表查询计为执行故障通过，正式 provider/索引数据与 P0 Gate 独立待办。

### 2026-10-21 BE-Day 63 订单断连与恢复重试

- 补齐查询中断连产生的 `RecoverableDataAccessException`：返回 503 `ERR-009`、固定脱敏提示、`Retry-After: 1` 和 `Cache-Control: no-store`；依赖型 `ApiException` 同样附重试与禁止缓存响应头。
- `CheckoutPreviewIT` 将 Redis/MySQL 故障拆为独立场景，恢复后核验订单、订单项、库存预占、库存流水和 ORDER Outbox 均无半写入；沿用同一预览与幂等键重试成功，再次重放只得到同一订单、库存仅预占一次。
- 验证：异常处理器单测 6/6、结算整应用集成 13/13 通过，Flyway V1→V14 在临时 MySQL 8.0.36 容器成功；未访问真实模型服务或开发数据库。
- Day 63 继续推进 MinIO 文件任务状态与交易独立性；MCP 执行仍属于未实现的 P1 边界。

### 2026-10-21 BE-Day 63 依赖故障注入首轮

- 修复数据库资源连接失败的 HTTP 映射：`DataAccessResourceFailureException` 返回 503 `DEPENDENCY_UNAVAILABLE`，仅记录异常类型，不向客户端泄露 JDBC 主机/凭据，并附 `Retry-After: 1` 与 `Cache-Control: no-store`。
- `GlobalExceptionHandlerTests` 定向 3/3 通过；后端离线单测 484/484 通过，0 失败、0 错误、0 跳过。
- 容器集成 29/29 通过：`RagHttpStreamIT`、`ModelDailyCallBudgetIT`、`PublicSearchRateLimiterIT` 共 20 项；`ProductSearchStoreIT`、`KnowledgeSearchStoreIT` 共 9 项。覆盖真实本地 HTTP/SSE 与合成 provider 的超时/配额/断连/取消、Redis 调用预算拒绝与限流、ES 搜索 alias 缺失 fail-closed；不调用真实模型服务。
- 新增 MinIO 进程停机/恢复 IT 1/1、ES 进程不可达 fail-closed IT 1/1、模型 provider 本地 HTTP IT 10/10 通过；MinIO 恢复后对象读写成功，ES 不可达时映射统一搜索不可用异常。
- 新增 Redis 进程停机/恢复 IT 1/1：RBAC 缓存故障回源、登录限流与结算预览读写 fail-closed；Redis 重建后结算预览读写恢复。
- 新增 MySQL 进程停机 HTTP IT 1/1，发现连接失败可在事务创建时包装为 `CannotCreateTransactionException`；全局异常映射已补齐该类型。异常处理器测试 4/4、MySQL HTTP 测试 1/1 通过，响应为 503 `ERR-009`，含 `Retry-After: 1`、`no-store` 且不泄露数据源信息。
- 新增 MySQL 停机写入演练：注册 API 在 MySQL 暂停时返回 503；恢复后查询确认没有 `outage_user` 半写入记录。`MySqlHttpOutageIT` 1/1 通过。
- 新增整应用 Redis 故障 API 验证：`LoginIT` 登录限流停机 1/1 通过，`CheckoutPreviewIT` 结算预览停机 1/1 通过，后者确认没有订单写入。Redis 适配器停机/恢复 IT 仍为 1/1 通过。
- **后续已补证**：MySQL/Redis 订单断连及恢复后的无半写入、MinIO 失联的文件/任务状态与交易独立性、ES 整应用搜索停机/恢复均已通过；模型故障下交易隔离也已通过。MCP 工具执行器尚未实现，timeout/unavailable/SSE degraded 仍是 P1 实现缺口。不可把适配器级验证等同于整应用故障演练。

### 2026-10-21 BE-Day 62 治理接口授权链补漏

- 补齐模型预算、MCP 工具、搜索分析、审计日志与告警 API 的 Spring Security URL 匹配；路由层要求 JWT 登录，具体权限继续由各 Controller 的 `@PreAuthorize` 执行。审计日志和告警的读写方法均由既有控制器注解分别保护。
- `SmartMallApplicationTests` 覆盖模型预算、MCP 工具、搜索分析列表及趋势的匿名 401、无权限 403、有权限 200；审计接口覆盖读取权限和导出申请，告警接口覆盖 `alert:manage`。
- `smart-mall-app` 离线全量单元测试 477/477 通过，失败、错误、跳过均为 0；最终 `git diff --check` 通过。
- 本项解决此前新增治理 Controller 有方法级权限、但 URL 过滤链缺少对应路径、被 `denyAll` 提前拒绝的问题；没有放宽到匿名或一般登录即可访问。Day 62 剩余文件/日志脱敏复核继续推进。

### 2026-10-21 BE-Day 62 异常日志脱敏补漏

- 全局未处理异常、审计导出、商品/知识文件补偿、Redis 缓存及订单补偿失败日志不再输出异常对象/堆栈；改为记录异常类型和已有内部 ID，避免第三方错误消息把请求数据、对象存储地址或凭据写入日志。
- 增加全局异常响应脱敏回归，断言内部异常消息不进入 500 响应。审计日志 JSON 的递归敏感字段脱敏与 CSV 公式注入防护已由 JDBC 查询映射和导出 worker 复用；本轮将继续补齐对应验证。
- 新增 `AuditLogRedactorTests` 覆盖嵌套对象/数组中的 email、token、证件、收件人字段以及损坏 JSON fail-closed；`GlobalExceptionHandlerTests` 覆盖 500 响应不泄漏内部异常文本。
- 审计导出 CSV 下载显式添加 `Cache-Control: no-store`，避免含审计数据的短期下载被浏览器或共享缓存保存；Controller 契约测试锁定该响应头。
- 文件对象删除遇到并发状态变化时不再静默成功，返回状态冲突；过期审计导出先清理对象及文件元数据、再将任务标记为过期，避免元数据删除失败后任务已离开待清理扫描而留下可签名的孤立对象。增加状态迁移及清理顺序测试。
- 新增文件生命周期状态迁移与审计导出过期清理顺序回归；定向测试 12/12 通过。
- `smart-mall-app` 离线全量单元测试 483/483 通过，0 失败、0 错误、0 跳过；最终 `git diff --check` 通过。Testcontainers 文件访问集成测试本轮未运行。
- Day 62 文件访问真实集成验收：首次回放发现 V12 的 `MODIFY file_id` 与 CHECK 约束 DDL 指定了 MySQL 8.0.36 不支持的 `ALGORITHM=INPLACE`；因 V12 尚未发布且登记为 `PENDING_TESTCONTAINERS`，修正迁移定义并删除陈旧构建输出后，隔离 MySQL 8.0.36/MinIO 测试全新回放 V1→V14 成功。`AdminProductFileIT`、`PublicFileIT`、`AdminProductMediaUploadIT` 共 **10/10 通过**，0 失败、0 错误、0 跳过；Day 62 安全补漏验收关闭。迁移不再承诺 INPLACE/LOCK=NONE，正式发布前仍需评估 DDL 的表重建与锁表影响。

### 2026-10-21 FE 双端联调与治理运维真实接口落地

- **C 端 (`mall-web`)**：全域 AI 问答（`AssistantPage.vue` 完整页与 `AssistantDrawer.vue` 抽屉）上线流式终态 👍 好评 / 👎 点踩评价体系，支持 6 种预设原因标签、200 字补充留言与本地会话快照同步；`useAssistantChat` 接入 `submitAssistantFeedback` 与异常乐观回滚。新增单元测试 `use-assistant-feedback.spec.ts`，全量 26 个测试文件、82/82 项单测及 2 项 Playwright 冒烟全数 PASS。
- **管理端 (`admin-web`)**：完成 2026-10-20 后端交付 API 的全量前端打通，5 大页面由占位骨架升级为真实数据驱动控制台：
  - **B24 健康与告警**：`HealthSkeleton.vue` 接通 `/admin/platform/health` 与 `/admin/platform/alerts`，展示中间件、模型快照、队列积压、近期失败任务及告警一键受理/归档关闭；
  - **B25 平台审计**：`AuditSkeleton.vue` 接通 `/admin/platform/audit-logs` 与 `/admin/platform/audit-logs/export-requests`，支持 keyset 游标检索、多维度过滤、before/after 脱敏 JSON 弹窗及 `EXPORT AUDIT LOGS` 高风险导出申请；
  - **B23 MCP 工具策略**：`McpSkeleton.vue` 接通 `/admin/mcp/tools`，读取数据库中 ENABLED 状态与 ACTIVE 版本注册表、超时/重试/并发策略、授权角色及契约 Schema 弹窗；
  - **B26 搜索分析**：`AnalyticsSkeleton.vue` 接通 `/admin/catalog/search-analytics` 与 `/admin/catalog/search-analytics/trends`，展示周期搜索总量、零结果率、平均检索耗时、每日趋势表及基于 HMAC-SHA256 查询指纹的脱敏遥测流水；
  - **B20/B21 模型调用预算**：`SettingsSkeleton.vue` 接通 `/admin/platform/model-budget`，实时监测每日 Chat/Embedding 已用与配额上限进度条。
- 集中契约 `endpoints.ts` 补齐对应路径与 TS 接口，新增 5 大领域 API 模块与单测 `admin-governance-endpoints.spec.ts`；`admin-web` 15 个测试文件、166/166 项单测全数 PASS，`npm run check`（`vue-tsc` + tests + build）0 错误通过。

### 2026-10-20 BE-B24 DEAD Outbox 失败详情映射

- 健康快照失败任务查询新增 `ops_outbox_event.status='DEAD'` 分支，映射 Outbox ID、`OUTBOX_<event_type>`、`<aggregate_type>:<aggregate_id>`、重试次数及 `processed_at`；数据库中的 `last_error` 仅作为受控错误码映射，不向 API 透传原文。
- schema 核对确认 `ops_outbox_event` 没有 `finished_at`，终态时间为 `processed_at`；未改 Flyway。新增隔离契约覆盖 DEAD 记录 DTO 映射，并断言查询包含对应表、状态与终态时间字段。
- 定向测试 4/4、`smart-mall-app` 全量单元测试 471/471 通过，0 失败、0 错误、0 跳过；`git diff --check` 在本轮文档更新后待最终复核。真实 MySQL UNION/排序 SQL 尚未经 Testcontainers 验证。
- 证据见 `今日完成报告-2026-10-20-后端-B24-DEAD-Outbox失败详情映射.md`。下一项：继续核对 B24 健康与任务展示剩余 API/UI 契约，并在 Docker/Testcontainers 可用时验证失败任务 UNION SQL、真实 Flyway 和管理端 HTTP 权限。

### 2026-10-20 BE-B24 健康快照适配器单元契约

- 新增 `ActuatorAdminHealthSnapshotAdapterTests`，隔离验证复合 Actuator 状态及 Chat/Embedding 非敏感配置摘要、队列行映射、失败任务字段和未知错误码脱敏，以及空健康组件降级为 `UNKNOWN`。
- 定向测试 3/3、`smart-mall-app` 全量单元测试 470/470、`git diff --check` 通过。未触碰前端或 Flyway；测试没有访问真实数据库。
- 证据见 `今日完成报告-2026-10-20-后端-B24-健康快照适配器单元契约.md`。真实 MySQL/Flyway、MinIO、provider 和 Actuator 依赖联通仍待 Docker/Testcontainers 可用时验证。
- 下一项已由后续切片完成：`DEAD` outbox 失败详情映射与隔离测试见本节最新记录。

### 2026-10-20 BE-B24 健康快照 Controller 契约测试

- 扩展 `AdminHealthControllerTests`，覆盖队列积压和失败任务快照到响应 DTO 的映射、失败时间与 UTC `checkedAt`、缺失任务快照时返回空集合，以及 `health:read` 方法级权限注解。
- 定向测试 5/5、`smart-mall-app` 全量单元测试 467/467、`git diff --check` 通过；本轮只修改后端测试和实施文档，未修改前端、Flyway、Docker 数据或秘密。
- 证据见 `今日完成报告-2026-10-20-后端-B24-健康快照Controller契约测试.md`。Docker/Testcontainers、真实 MySQL/Flyway、MinIO、外部 provider 和 HTTP 鉴权联调仍未验证。
- 下一项：为 `ActuatorAdminHealthSnapshotAdapter` 补充隔离单元契约，验证 Actuator 状态及模型配置摘要映射、队列快照与失败错误脱敏；真实 SQL/Flyway 结果仍需 Docker 可用后的集成验证。

### 2026-10-20 BE-B25 审计日志 Controller 契约测试

- 新增 `AdminAuditControllerTests`，覆盖 10 个审计查询参数透传、条目/分页映射、无符号 ID、导出申请的当前主体与筛选参数透传及 `202 ACCEPTED`、导出任务 ID 映射、审批人主体透传，以及下载内容类型/长度/附件名响应头。
- 通过反射锁定列表、申请、任务读取端点要求 `audit:read`，审批和下载端点要求 `audit:export`。
- 定向 Controller/Service 测试 11/11、`smart-mall-app` 全量单元测试 464/464、`git diff --check` 通过；未修改前端或 Flyway。
- 证据见 `今日完成报告-2026-10-20-后端-B25-Controller契约测试.md`。真实 MySQL/Flyway 回放、MinIO 联通、导出速率限制和 HTTP 鉴权联调仍未验证。
- 下一项优先完成 B24 健康快照 Controller 的查询映射与角色权限契约测试；继续保留 Docker/MinIO 环境相关验证为未完成项。

### 2026-10-20 BE-B26 搜索分析 Controller 契约测试

- 补齐 `AdminSearchAnalyticsController` 的直接契约测试：明细查询的 7 个筛选/分页参数按原值传给服务，响应页及无符号 ID 映射保持稳定；按日趋势的日期参数和趋势点列表保持稳定。
- 通过反射锁定明细与趋势端点均声明 `@PreAuthorize("hasAuthority('catalog:manage')")`，避免管理端 API 在后续改动中失去权限边界。
- 定向搜索分析测试 7/7、`smart-mall-app` 全量单元测试 458/458、`git diff --check` 通过；未修改前端、Flyway、Docker 数据或秘密。
- 证据见 `今日完成报告-2026-10-20-后端-B26-Controller契约测试.md`。每日模型调用/费用预算、搜索数据保留期限、正式索引 alias 发布及真实 MySQL/HTTP 联调仍保持独立待办。
- 下一项继续从 B26 未完成清单选择一个有明确业务口径的后端切片；在没有保留期限或预算策略确认前，不擅自删除搜索日志或定义费用阈值。

### 2026-10-20 BE-B24 告警生命周期 API

- 新增 `alert:manage` 保护的告警筛选、确认和关闭 API；状态仅允许 `OPEN → ACKNOWLEDGED → CLOSED`，条件更新防止并发重复迁移，状态变化与审计日志处于同一事务。
- 定向测试 20/20、主模块全量单测 442/442 通过。B24 健康接口已补充队列积压与失败任务聚合（`ops_index_job`、`ops_outbox_event`、`ops_maintenance_job`），错误文案受控脱敏；B24 页面真实 API 接线与失败任务重试聚合仍待联调，真实 MySQL SQL 验证待 Testcontainers 环境。
- 证据见 `今日完成报告-2026-10-20-后端-B24告警生命周期API.md`。

### 2026-10-20 BE-B25 审计日志查询与导出申请

- 新增受 `audit:read` 保护的 `/api/v1/admin/platform/audit-logs`，支持操作者、动作、目标、结果、trace 与时间范围筛选，按 `created_at,id` 倒序使用游标分页；最大页长 100。
- before/after JSON 在返回前递归遮蔽敏感键；导出申请要求 20–500 字理由及精确确认文本 `EXPORT AUDIT LOGS`，在同一事务内写入 `ops_maintenance_job` 和 `sys_audit_log`，并提供任务状态读取。V13 扩展任务类型约束，V14 增加审批、worker 租约、过期和一次性下载字段及 `audit:export` 权限。
- 已实现平台管理员审批（申请人不能自审）、定时 worker 生成最多 100,000 行 CSV 并存入 MinIO、一次性下载、24 小时过期清理和文件元数据状态迁移；CSV 对公式前缀做了注入保护，下载事务不持有数据库事务。定向测试与编译通过；Testcontainers 因 Docker daemon 不可用未执行。
- 证据见 `今日完成报告-2026-10-20-后端-B25审计日志查询与导出申请.md`。真实 MySQL/Flyway V14 回放、MinIO 联通和速率限制仍保持独立待办。

### 2026-10-20 BE-B23 MCP ACTIVE 注册表查询

- **ACTIVE MCP 注册表查询已完成。** 新增 `GET /api/v1/admin/mcp/tools`，由 `config:manage` 保护，可按 `roleCode` 筛选；查询只读取 `ENABLED` 工具及其 `ACTIVE` 版本，并返回输入/输出 Schema、endpoint、超时、重试、并发、缓存、脱敏规则和授权角色。
- 新增 JDBC repository、service 聚合和管理端 controller。角色过滤会去除首尾空白、按大写规范化并拒绝非法格式；同一工具的多条授权记录会聚合为排序后的角色列表，不依赖静态 Mock 或前端清单。
- MCP/Prompt 定向测试 6/6、`smart-mall-app` 全量单测 449/449、Maven compile 和 `git diff --check` 均通过。未修改 Flyway、seed、前端或密钥。
- 证据见 `今日完成报告-2026-10-20-后端-B23-MCP注册表查询.md`。MCP 实际调用执行、输入/输出 Schema 校验、3 秒超时、调用审计、真实 MySQL/Flyway 回放及管理端真实联调仍是后续独立切片。

### 2026-10-19 BE-RAG-025 重放过期契约收尾

- owner 已通过数据库校验但 `Last-Event-ID` 已被 200 条窗口裁剪、5 分钟 TTL 淘汰或从未属于该窗口时，重放接口明确返回 `409 / ERR-006`；客户端据此重新加载 MySQL 会话事实，不再把空 200 误判为已追平。
- 格式错误的 `Last-Event-ID` 在访问 Redis 前返回 `400 / ERR-001`；Redis 不可用、类型损坏或事件绑定异常继续返回 `503 / ERR-009`。正常重放不再写回窗口，也不会触发模型生成。
- 公共 SSE 契约、单元测试和真实 Spring HTTP/MySQL/Redis 测试已同步；主模块单元测试 427/427，知识/商品/RAG 合并集成回归 93/93 全部通过。证据见 `今日完成报告-2026-10-19-后端-BE-RAG-025-重放窗口过期契约.md`。
- 下一阶段进入 P0 FAQ 的版本、审核、发布与知识索引接线；随后补模型配置、系统健康和审计管理端。真实 provider、正式向量维度及正式 alias 验收仍保持独立待办。

### 2026-10-19 BE-RAG-024 启动故障、悬空消息与重放一致性收尾

- 异步 worker 在第一条 `PENDING -> STREAMING` 更新失败时，会在工作线程边界把消息推进为 `FAILED`、发送一个脱敏终止事件、关闭 SSE 并释放 Redis 并发许可；不再只把异常留在内部 token 中。
- 新增默认启用的超时恢复任务。它只批量处理超过“流执行上限 + 宽限期”的 assistant `PENDING/STREAMING`，以状态条件保证多实例幂等；V11 使用在线索引支持有界扫描，未应用到本机开发库。
- Redis SSE 重放的去重、追加、200 条裁剪和 TTL 已合并为单次 Lua 原子操作；真实 Redis 40 路并发写入验证窗口严格有界、无重复并保留 TTL。
- 主模块单元测试 425/425，知识/商品/RAG 合并集成回归 93/93 全部通过，0 跳过。证据见 `今日完成报告-2026-10-19-后端-BE-RAG-024-启动恢复与重放原子性.md`。
- 后续继续补齐重放窗口过期的显式客户端契约，再进入 P0 FAQ 发布链路、模型配置、系统健康和审计管理端缺口；真实 provider 与正式索引验收保持独立待办。

### 2026-10-19 BE-RAG-023 回答事务收尾

- 回答消息、trace、hit、citation 由同一事务提交，提交前重查 owner/ACTIVE/过期状态，并检查取消；SQL 成功后才发送 citation/DONE。
- 引用外键失败、生成期间删除会话、观测写完后取消均已通过隔离 Spring/MySQL 测试，无半条成功事实。工作内部取消也会关闭 transport 和运行清理回调。
- 主模块单元测试 421/421，应用 HTTP/事务场景 11/11，知识/商品/RAG 合并集成回归 91/91 全部通过，0 跳过。证据见 `今日完成报告-2026-10-19-后端-BE-RAG-023-回答与观测事实事务收尾.md`。
- 后续继续 RAG worker 启动阶段的依赖故障与悬空状态排查、Redis 重放写入/保留期一致性，再补 P0 FAQ、模型配置、系统健康和审计等管理端缺口；真实 provider 与正式索引验收保持独立待办。

### 2026-10-19 BE-RAG-022 配置绑定与应用 HTTP 验证

- 应用级 HTTP/SSE 验证复现：属性源已传入模型配置，但 Spring 容器中的 Chat record 仍未配置。Chat/Embedding 的无参构造器导致未使用参数构造器绑定；已在两个模型、每日调用限额和两个 worker record 上显式指定 `@ConstructorBinding`。
- 新增真实 Spring 容器绑定测试，验证地址、占位 Key、模型名、1024 维、显式零重试/零额度、非默认 worker 参数和非法配置启动失败；不再仅用直接 new record 的单测证明配置可用。
- 主模块单元测试 420/420、应用级真实 HTTP/SSE 8/8、Redis 并发门禁 6/6 通过。另修复重连 CORS、额度错误不可重试、中断线程许可释放及断开连接的异常处理；证据见 `今日完成报告-2026-10-19-后端-BE-RAG-022-应用HTTP配置绑定与取消收尾.md`。
- 下一切片统一提交回答消息、trace、hit 和 citation，防止提交到一半留下矛盾成功事实。真实新加坡 provider、费用预算及正式模型档案仍未验收。

### 2026-10-19 Day33G 商品 Outbox 执行入口补记

- 商品 Outbox 已接入专用定时调度、逐次唯一 owner、独立心跳续租、执行时限和失租隔离；ES 写入后再次检查租约才确认 SQL，失租的旧 worker 不回写成功或失败。
- `PRODUCT_OUTBOX_WORKER_ENABLED` 默认 `false`；开启后消费已有商品事件并可能产生 Embedding 请求。每日调用上限记录为不可自动重试的 `MODEL_DAILY_CALL_LIMIT`，超时记录固定 `WORKER_TIMEOUT`，不保存供应商异常正文。
- 商品 worker/SQL/ES 集成测试 21/21 通过，使用一次性容器和合成向量。正式商品全量重建、模型档案及 alias 发布尚未验收。
- 下一切片补应用级真实 HTTP/SSE 终态、重连及依赖故障验证，继续按发现的问题修复。

### 2026-10-19 BE-RAG-021 完成补记

- **每日模型 HTTP 尝试上限与流式故障收尾已实现。** 所有应用 Chat/Embedding HTTP 尝试（包括重试）先经过 Redis 原子计数，默认 UTC 每日 Chat 200、Embedding 1000，Redis 异常拒绝调用。调用数限制不表示费用预算完成，独立 Node 探针不计入应用计数。
- 修复 Chat 流错误体额度识别、取消异常包装、排队取消许可泄漏、SSE 首个事件持久化失败遗留 PENDING、排队超时和晚注册 deadline 清理；部分 token 后失败不重新生成。
- 主模块单元测试 405/405、Redis 调用门禁 6/6、本机真实 HTTP 故障注入 10/10 通过，无真实供应商调用。
- 证据见 `今日完成报告-2026-10-19-后端-BE-RAG-021-每日调用门禁与HTTP故障收尾.md`。知识、游客反馈、并发门禁及模型故障合并集成回归 58/58 通过。商品 Outbox 调度见 Day33G 补记，继续应用级 SSE/依赖故障及正式索引联调。

### 2026-10-19 BE-RAG-020 完成补记

- **游客反馈与归属迁移一致性已完成。** 反馈入口接受已有游客凭据或登录 JWT；仅允许当前 owner 未过期 ACTIVE 会话内的已完成 assistant 消息，跨 owner、删除或未完成消息均按 404 隐藏。
- 重复反馈原记录更新；claim 在同一事务中转移会话和既有反馈，撤销旧 guest proof，审计失败回滚；并发反馈在会话锁之后重查状态，避免归属迁移后旧凭据回写。
- 主模块单元测试 395/395、MVC 上下文 14/14、专用 MySQL 游客反馈集成测试 7/7 通过，无跳过。证据见 `今日完成报告-2026-10-19-后端-BE-RAG-020-游客反馈与归属迁移.md`。
- 下一项继续每日模型调用上限、HTTP/SSE 故障注入；费用预算与删除后匿名指标仍单独待验收。

### 2026-10-19 BE-KB-020/021 完成补记

- **知识索引执行入口与版本生命周期已补齐。** 后台领取→解析→分批向量化→ES 读回→chunk 登记→任务完成现已连接；独立心跳续租、每次领取唯一 owner、失租隔离、有界执行和来源停用后的任务失败已实现。worker 默认关闭，未向真实 provider 自动消费文档。
- `text-embedding-v4` 批量默认及有效上限修正为 10，65 个切片分成 7 批。新增发布、停用、回滚接口，以来源版本号防止覆盖并发修改，发布前核验 ES，SQL 内原子替换 ACTIVE 并写审计。
- 真实隔离 MySQL 10/10、ES 11/11，合计 21 项集成测试通过，涵盖并发发布、租约失效、停用来源、正文篡改和审计失败回滚；定向单元测试 24/24 通过。
- 记录见 `今日完成报告-2026-10-19-后端-BE-KB-020与021-索引执行与版本生命周期.md`。新加坡真实 smoke 仍受 VPN/网络 TLS 重置阻断；正式 provider/模型维度、正式 alias 发布和业务端到端验收仍未关闭。下一代码切片继续游客反馈与会话归属一致性。

### 2026-10-19 BE-RAG-014 验证补记

- **BE-RAG-014 / 部分 token 后的失败终态与取消复核：已完成。** 编排统一使用同一事件序号，防止 provider 在输出 token 后失败时 error 序号回退；provider 返回后再次检查取消，避免将已取消的部分回答保存为 COMPLETED。
- 定向 `RagChatOrchestrationServiceTests` 通过（6/6）；主模块单元测试通过（351/351，0 失败、0 错误、0 跳过）。
- 已完成切片级安全复核：错误事件使用固定脱敏消息，未返回上游异常正文；本切片未修改认证/权限、SQL/Flyway、Docker 或模型凭证。前端及其他后端工作区改动未纳入切片。
- 完整记录见 `今日完成报告-2026-10-18-后端-BE-RAG-014-失败终态待验证.md`。下一项保持为 ACTIVE Prompt 版本读取、引用/trace/hit 主编排接线、重放/心跳与真实 provider/ES 验收中的首个边界清晰切片。

### 2026-10-19 BE-RAG-015 完成补记

- **ACTIVE Prompt 版本读取：已完成。** 新增 `RagPromptVersionRepository` 的参数化 JDBC 读取，只选择 `SHOPPING_RAG`、`ENABLED` 模板下的 `ACTIVE` 版本；缺失时 fail-closed，不回退到数据库外的生产模板。
- `RagPromptAssembler` 仅允许 `question/context/toolResults/constraints` 四个已定义变量，用户输入、证据和工具结果继续位于独立数据分区；未知变量直接拒绝。
- 定向 Prompt/编排测试 14/14 通过，主模块单元测试 356/356 通过；未发现敏感信息，未修改迁移、Docker、认证或前端文件。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-015-ACTIVE-Prompt版本读取.md`。下一项为 trace/hit/citation 与主编排接线。

### 2026-10-19 BE-RAG-016 完成补记

- **trace/hit 主编排接线：已完成。** 成功 RAG 回答在 assistant 消息转为 COMPLETED 前写入现有事务化 `RagTracePersistenceService`，记录 ACTIVE Prompt 版本、RRF 命中、耗时和脱敏 query hash；持久化失败进入既有依赖失败终态。
- 检索端口补充完整候选正文与商品 ID，命中校验使用原文 `content_hash`，不把截断 quote 当作正文保存；citation 仍未伪造，等待来源标题和引用映射端口单独接线。
- 定向 trace/orchestration/SSE 测试 12/12 通过，主模块单元测试 356/356 通过；未修改迁移、Docker、认证或前端文件。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-016-trace-hit主编排接线.md`。下一项为 citation 生成与 `ai_message_citation` 接线。

### 2026-10-19 BE-RAG-017 完成补记

- **引用生成与 `ai_message_citation` 主编排接线：已完成。** 检索适配器通过参数化批量读取仍为 ENABLED/ACTIVE 的知识来源标题和版本号；缺失或来源不匹配时 fail-closed，不使用 sourceId 拼接标题。
- 成功回答为每个已选证据生成连续 `CitationSnapshot`，先与 trace/hit 在同一事务边界持久化，再发送带统一序号的 `CITATION` SSE；引用持久化失败不发送 `DONE`，消息不会标记为 `COMPLETED`。
- 定向 citation/adapter/orchestration/SSE 测试 15/15 通过，主模块单元测试 359/359 通过；未修改 Flyway、Docker、认证或前端文件，未发现敏感信息。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-017-citation主编排接线.md`。下一项为 Redis-backed SSE 重放/心跳，随后进行真实 HTTP/SSE、provider、Embedding、ES 与 C 端联调。

### 2026-10-19 BE-RAG-018 完成补记

- **Redis-backed SSE 重放窗口与服务端心跳：已完成。** live `RagSseEmitterBridge` 先通过现有事件状态门禁，再将事件写入按 ULID traceId 分区的 Redis list；窗口固定最多 200 条、TTL 最多 5 分钟，并提供按 `Last-Event-ID` 的应用端重放读取。
- bridge 增加 SSE comment heartbeat，生产 stream service 使用共享 scheduler 按默认 10 秒发送，并在完成、超时、断开和错误时取消任务；Redis replay 写入失败 fail-closed，不发送未进入重放窗口的 live 事件。
- 定向 replay/heartbeat/stream 测试 9/9 通过，主模块单元测试 361/361 通过；未修改 Flyway、Docker、认证或前端文件，未发现敏感信息。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-018-Redis重放与心跳.md`。下一项为真实 HTTP `Last-Event-ID` 重连入口与 Chat/SSE 故障注入验收。

### 2026-10-19 BE-RAG-019 完成补记

- **真实 HTTP `Last-Event-ID` 重连入口与 owner 鉴权：已完成。** 新增 `GET /api/v1/assistant/chat/stream/{traceId}/replay`；重连先通过数据库按 traceId、assistant 消息、会话状态和当前用户/JWT 或游客 cookie 做 owner-scoped 查询，再读取 Redis 短期窗口。无授权事实时统一返回资源不存在，不凭 traceId 直接读取 replay。
- 重连事件走不写回 Redis 的 `sendReplay` 传输路径，校验 traceId 以及 accepted/done 的 session/message 绑定，避免重复 append、重复创建消息或将 replay 事件再次写入窗口；GET 路径保留游客 owner cookie 的 `permitAll`，owner 解析仍拒绝缺失或无效 cookie。
- 定向 RAG/SSE 测试 25/25、Spring MVC 应用上下文测试 11/11、MySQL owner-scoped repository 集成测试 9/9、主模块全量 Maven 测试 365/365 均通过；未修改 Flyway、Docker 数据或前端文件，未发现敏感信息。
- 完整记录见 `今日完成报告-2026-10-19-后端-BE-RAG-019-HTTP重连入口与owner鉴权.md`。下一项为真实 Chat/SSE 取消、超时、Redis/provider/Embedding/ES 故障注入和 C 端联调。

### 2026-10-13 实施状态补记

本段记录当前代码/实测事实，不改变下文每日计划的退出条件：

| 工作项 | 当前状态 | 下一退出条件 |
|---|---|---|
| OQ-02 / 百炼 Embedding | 已选择 `text-embedding-v4`，Key 已本机配置；真实单条/批量 smoke 均收到 `400 AllocationQuota.FreeTierOnly`，未取得向量 | 用户处理百炼额度/调用策略后重试、实测维度并冻结模型档案；1024 仍为候选，OQ-02 未关闭 |
| ES 8.15.3 + IK | 匹配镜像安装与中文分词实测通过 | 保持 Compose IK override，不删除现有卷 |
| Day31 商品 mapping/alias | 实现与隔离 ES 测试通过，未发布正式业务索引 | 实测 provider、启动校验及完整重建验收 |
| Day32 商品文档 | 应用层稳定 DTO、属性/分类祖先/有效 SKU 装配及批次/维度门禁通过 | 接入真实 Embedding，不能把合成测试向量作为商品数据 |
| Day33 商品同步 | 版本化 upsert、重放、下架隔离、商品 Outbox 领取/租约 token/回收/有界重试、任务登记、成功确认和单调 `search_version` 回写、真实 worker 隔离测试通过 | 百炼真实额度和正式向量维度仍未关闭；商品全量重建与公开搜索 API 后续完成 |
| Day34–35 搜索 | BM25/kNN 端口、并行编排/RRF 接线、共同过滤、前 100 候选浅分页、最低价排序、Embedding 故障降级与有界执行、公开 GET 搜索 API、Redis 按地址原子限流、脱敏 `mall_search_log` 遥测持久化已通过隔离测试；BM25 默认且语义调用默认关闭；商品默认索引分词为 `ik_max_word`、查询为 `ik_smart` | 已补管理员搜索分析明细与按日趋势只读查询（时间、指纹、结果状态、模式、分页、每日总量/无结果/降级/不可用/平均延迟）；热词/无结果词文本聚合受日志仅存 HMAC 指纹限制仍未实现；每日模型调用数/费用预算、正式索引数据及 alias 发布、数据保留清理、C 端真实联调仍未完成；公开 API 不发布索引，混合价格排序仅针对融合候选，不计 Day34–35 整体完成 |
| Day40–45 知识/RAG | Embedding 适配器、knowledge bulk/read-back、chunk 登记、VERIFY/alias 工具、RRF、证据门禁、ACTIVE Prompt 版本读取、provider-neutral Prompt 分区、有界流执行取消边界、BE-RAG-008 trace/hit 事务化持久化边界、BE-RAG-012 本地检索→证据→Prompt→Chat 流式主编排、BE-RAG-017 引用主编排接线、BE-RAG-018 Redis 重放窗口/心跳和 BE-RAG-019 HTTP 重连入口/owner 鉴权已完成并通过隔离/MySQL/全量测试；BE-RAG-009 登录会话历史、登录用户反馈、消息/引用回看、游客会话创建/历史 owner 和游客→登录归属迁移已补齐并通过测试 | 百炼额度仍阻断真实 query embedding 和 provider 验收；完整知识发布/停用一致性、正式 ES alias/mapping 验收、真实 Chat/SSE 故障注入与 C 端联调仍待完成；游客反馈、删除后匿名指标仍待后续 |
| BE-RAG-010 并发门禁 | Redis Lua 原子地同时占用 owner 与模型配额；用户/游客限额、全局模型限额、可幂等释放租约、过期回收、Redis 故障 fail-closed 已有实现与 Redis 容器测试；全局 429 已带 `Retry-After`/`no-store`；新增有界生成 worker 接线，`finally` 释放 permit，队列拒绝同步释放；BE-RAG-013 补齐 handle 发布前断开取消竞态；BE-RAG-018/019 已完成 Redis replay window、heartbeat 和 HTTP owner-scoped replay | 仍需真实 Chat/SSE HTTP 验证取消/超时、Redis/provider/Embedding/ES 故障终态；FAQ 安全缓存、每日模型调用/费用预算另待实现 |

证据见 `今日完成报告-2026-10-12-后端-Day44A-商品索引mapping与alias.md` 和
`今日完成报告-2026-10-12-后端-Day33C-商品版本写入与下架隔离.md`、
`今日完成报告-2026-10-12-后端-Day40D-百炼额度错误与独立探针.md`、
`今日完成报告-2026-10-12-后端-Day33D-商品Outbox租约与重试.md`、
`今日完成报告-2026-10-12-后端-Day33F-商品Outbox真实worker.md` 和
`今日完成报告-2026-10-13-后端-Day34A-商品双路检索端口.md` 和
`今日完成报告-2026-10-13-后端-Day34B-并行混合检索编排.md` 和
`今日完成报告-2026-10-13-后端-Day34C-商品价格排序.md` 和
`今日完成报告-2026-10-13-后端-Day34D-公开商品搜索接口.md` 和
`今日完成报告-2026-10-13-后端-Day34E-公开搜索限流.md`。

BE-RAG-003 服务层检索实现与隔离测试证据见
`今日完成报告-2026-10-15-后端-BE-RAG-003知识混合检索.md`。

本轮搜索遥测持久化证据见
`今日完成报告-2026-10-13-后端-Day34F-搜索遥测持久化.md`。

本文把最新 UI 中可见的页面、按钮、状态和角色操作转换为可实现、可测试的后端任务，并验证当前 `rag_smart_mall_schema.sql` 是否能够承载这些功能。本文同时给出 16 周、每周 5 个工作日、共 80 个工作日的后端、Vue 联调、实验、论文和答辩综合安排。

执行时遵守以下优先级：

1. 课题技术路线和范围冲突时，以 `毕业设计任务说明书.md` 为准。
2. 页面、布局、交互入口和用户可见状态，以 `mall-ui-prototype/` 为准。
3. 数据事实、状态机和权限不能由 UI 推断，必须由后端 API 和 MySQL 约束保证。
4. 历史 PRD、旧技术方案和旧审计中出现 ItemCF、UserCF、Ollama、行为训练、支付三表强制要求时，不作为本轮执行依据。
5. HTML 原型是 UI 设计稿，不代表功能已经实现；只有 API、迁移、权限和测试同时完成后，功能才能标记为完成。

### 1.1 已审阅需求文档与版本裁决

本次不是只阅读标题或目录，已经核对以下正文、UI 和工程文件：

| 资料 | 已核对内容 | 本轮效力 |
|---|---|---|
| `毕业设计任务说明书.md`（2026-09-15） | 课题范围、技术路线、角色、P0/P1/P2、16 周安排、验收和最终执行口径 | **最高技术与范围基线** |
| `mall-ui-prototype/`（44 个 HTML 页面） | C 端、账户端、管理端的字段、入口、状态和角色任务 | **最新 UI 基线** |
| `智能购物商城产品需求说明书-完整版.docx`（v1.1，2026-09-02） | 完整 PRD、用例、接口、数据和验收；其中仍含 ItemCF、用户行为推荐及支付三表口径 | 需求来源材料；冲突处已被任务说明书覆盖 |
| `prd-handoff-智能购物商城-v1/` | 多角色评审、数据模型、合同、权限、追踪和历史 design gate | 可复用分析材料；不得覆盖最新裁决 |
| `智能推荐模块技术方案.md` | 向量检索、RAG、导购和旧推荐实验方案 | 仅保留与最新任务书一致的向量/RAG内容 |
| `rag_smart_mall_schema.sql` | 75 张表、字段、索引、外键、CHECK、生成列和 seed | 当前目标 DDL，尚非已执行的迁移 |
| `backend/` | Maven 依赖、配置、安全骨架、模块目录、测试和 Compose | 当前实现事实 |
| `后端实施计划独立评审报告.md` | 排期、前端归属、开放问题、降级、并发、实验与数据治理缺口 | v1.2 修订输入；问题关闭状态见第 13 章 |

裁决结果：旧 PRD 中 ItemCF、`mall_user_behavior`、Redis 相似商品表和支付三表“必须实现”的要求不再有效；保留其角色、用例、RAG、检索、权限、质量和异常场景。最新任务说明书明确采用外部 Chat/Embedding API、Elasticsearch 向量检索与 RAG 多轮导购、单表模拟支付，并明确排除 Ollama 与协同过滤。

## 2. 最终范围决策

| 决策项 | 当前执行结论 |
|---|---|
| 模型接入 | Spring AI 对接可配置的外部 Chat API 和 Embedding API，不使用 Ollama。 |
| 商品搜索 | Elasticsearch BM25、结构化过滤、向量 kNN 和 RRF 混合排序。 |
| AI 导购 | 自然语言需求理解、槽位提取、有限轮次追问、向量候选、商品比较和 RAG 证据解释。 |
| 推荐算法 | 不实现 ItemCF、UserCF，不建设协同过滤训练和用户共现相似表。 |
| 首页推荐 | 使用热门、新品、规则场景或当前会话显式需求，不宣称基于历史行为的个性化推荐。 |
| 支付 | P0 只实现模拟支付；支付宝沙箱是 P1 可选，真实资金支付不进入验收。 |
| MCP | P1 增强，首期只允许三个经过授权的只读工具。P0 RAG 不依赖 MCP 才能运行。 |
| 售后 | P1 简化售后；保留最新 UI 的换货选项时，数据库必须增加 `EXCHANGE`。 |
| 个人中心资产 | 优惠券、积分、收藏、浏览记录为 P2；未建表前不得显示成真实账户数据。 |
| 隐私页 | P2；不得出现“行为用于协同过滤推荐”的表述，可保留 AI 显式偏好记忆。 |

### 2.1 评审后确认的执行决策、假设与开放问题

| 编号 | 类型 | v1.2 处理结论 | 负责人 / 截止 | 未关闭时的门禁 |
|---|---|---|---|---|
| DEC-01 | 决策 | 前端复用现有 `mall-web` 做增量改造，不把 44 个 HTML 页面重新开发一遍；HTML 只作为视觉和状态基线。 | 学生 / 已确认 | 禁止另起一套前端。 |
| DEC-02 | 决策 | 正式计划遵循任务说明书“14 周实施与验收 + 2 周论文定稿与答辩”；论文从第 1 周积累素材，第 9 周起每周固定任务成稿。 | 学生 / 已确认 | Gate 必须同时检查系统与论文证据。 |
| OQ-01（对应 TBD-01） | 开放问题 | 选择一个支持 Spring AI/OpenAI-compatible 的外部 Chat API；记录模型名、上下文、流式协议、限额和数据条款，不做多供应商并行。 | 学生提出，导师确认 / Day 05 | 未关闭只允许 Stub 联调，禁止进入正式 RAG Gate。 |
| OQ-02（对应 TBD-02） | 开放问题 | 选择 Embedding API 并实测响应维度；把维度写入 `ai_model_profile` 和索引模板，变更时创建新索引版本并重跑实验。 | 学生提出，导师确认 / Day 05 | 未关闭禁止建立正式向量 mapping。 |
| ASM-01 | 成本假设 | 开发期外部模型费用暂按 **100 元/月硬上限**控制；供应商控制台设置额度告警，应用设置单请求 token、超时和每日调用上限。该金额由导师或学生在 Day 05 调整确认。 | 学生 / Day 05 | 未确认时使用 100 元默认上限，不自动切换未知供应商。 |
| ASM-02 | 数据假设 | 黄金集由学生标注，导师或同学对分层样本的 20% 做独立复核；若无法取得第二标注人，论文必须声明单标注者限制。 | 学生 / 第 9 周 | 不得把未经复核的人工指标描述为客观真值。 |

Day 01-Day 05 必须执行 100 次依赖探针：Chat 非流式 20 次、流式 30 次、Embedding 单条 20 次、批量 20 次、超时/限流/非法请求 10 次。记录成功率、p50/p95、首 token、实际维度、限流头和估算费用。配额耗尽时不自动付费扩容：AI 页面返回可理解的 `MODEL_QUOTA_EXHAUSTED`，提供普通搜索入口；商城交易链路继续工作。

### 2.2 当前实现起点

开始执行每日计划时，项目状态按以下事实认定：

- `backend/smart-mall-app` 和 `backend/mall-ops-mcp` 已经建立 Maven 工程、启动类、统一错误/响应、traceId 和基础 SecurityFilterChain。
- `smart-mall-app` 的业务模块当前主要是 `package-info.java`，尚无认证、商品、订单、搜索、知识或 RAG 的完整 Controller/Service/Repository，不得计为业务完成。
- 主应用尚未完整引入 MySQL、Flyway、Redis、Elasticsearch、MinIO 和 Spring AI RAG 所需依赖。
- 主应用目前对非健康端点默认 `denyAll`，这是安全骨架，不是 JWT/RBAC 已完成；MCP 服务当前公开 `/sse` 和 `/mcp/**`，必须在 P1 接入前改为服务认证和授权。
- `rag_smart_mall_schema.sql` 仍是可评审的完整目标 DDL；已从它拆出 staged 的 `V1`/`V2` 并补充 `V3`/`V4`，但主应用尚未接入 Flyway 运行依赖，因此还不能算已执行的迁移。
- `mall-web` 现有登录、商品、订单、知识和 AI 数据多为浏览器 Mock，只能用于 UI 行为联调，不能作为后端验收证据。

因此，现有代码相当于完成了部分 Day 06-Day 10 的“目录与通用骨架”，但没有达到任何业务 Gate。正式推进仍从 Day 01 的基线冻结和数据库迁移开始，完成项可在当日验收后快速关闭，不能直接跳过测试。

## 3. 当前数据库是否满足

### 3.1 总体结论

当前 SQL 共 75 张表，已经覆盖身份/RBAC、商品、SKU、媒体、购物车、订单、模拟支付、库存、履约、知识版本、RAG 会话、引用、Trace、评测、MCP、客服、任务和审计。

按 44 个 HTML 页逐页核对后，**37 个页面的数据域可由现有表直接承载，7 个页面在首次审查时含有局部缺口或错误口径**。截至 v1.2，静态 UI 文案已修复 5 项，仍有 2 项需要按 P1/P2 范围处理；这不表示 Vue 功能已经实现。第 4 章另把商品页 AI 抽屉 C12 作为逻辑组件单独列出，因此映射项会比 HTML 文件数多 1。

| 页面 | 首次审查问题 | v1.2 状态与处理结论 |
|---|---|---|
| `index.html` | “依据浏览与偏好推荐”暗示行为推荐 | **静态 UI 已修复**为热门、新品与场景规则；Vue 同步列入 FE-01。 |
| `after-sale.html` | UI 有“换货”，数据库类型只有 `RETURN_REFUND`、`REFUND_ONLY` | **待 P1**：执行 DB-02 后开放；未执行前正式 Vue 隐藏换货。 |
| `account.html` | 优惠券、积分、收藏、浏览记录显示真实数值 | **静态 UI 已修复**为规划中；P2 建表前不进入正式联调。 |
| `privacy.html` | 行为推荐、导出、注销和长期偏好缺少事实表/任务表 | 推荐文案**已修复**；导出、注销、长期偏好仍为 **P2 设计占位**，不得接真实按钮。 |
| `admin/settings.html` | 个性化推荐开关与不做协同过滤冲突 | **静态 UI 已修复**为首页规则推荐与 AI 导购配置。 |
| `admin/models.html` | 写死供应商、1024 维和已配置状态 | **静态 UI 已修复**为读取档案；运行值必须由 API 返回，OQ-01/OQ-02 关闭前不得显示已锁定。 |
| `admin/mcp.html` | 工具列表与 SQL seed 不一致 | **静态 UI 已对齐**三个只读工具；Vue/API 仍须按 ACTIVE 注册表动态渲染。 |

结论如下：

- **P0 主链路可以满足**：不需要推倒重建，也不需要为了旧 ItemCF 或旧支付三表方案新增表。
- **P1 售后需要一项迁移**：若 UI 保留“换货”，修改 `mall_after_sale.type` 约束并补齐换货业务规则。
- **P1 MCP 不需要新表**：现有 MCP 表足够，但 UI 工具列表、SQL seed 和接口契约必须统一成同一组工具。
- **P2 账户资产与隐私任务不满足**：需要新增表，或者在正式实现中移除真实数值和操作入口。
- **现有 SQL 没有完整商城演示业务数据**：角色、权限、配置、Prompt 和 MCP 有 seed，但 UI 中商品、订单、库存、知识、会话和评测数字主要是静态样例。
- **当前最大问题不是表数量不足，而是历史文档口径、枚举、演示数据和接口事件不一致。**

### 3.2 可直接使用的表

| 领域 | 可直接使用的表 | 支撑功能 |
|---|---|---|
| 认证与账户 | `sys_user`、`sys_auth_session`、`sys_user_address` | 注册、登录、刷新令牌、账号状态、地址管理、本人数据隔离。 |
| 角色权限 | `sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`、`sys_user_warehouse` | 消费者、客服、商品运营、履约人员、平台管理员及仓库数据范围。 |
| 文件与配置 | `sys_file_object`、`sys_config`、`sys_audit_log` | 商品图、知识文件、售后附件、版本配置和审计。 |
| 商品目录 | `mall_category`、`mall_brand`、`mall_attribute`、`mall_product`、`mall_sku` 及媒体/规格关联表 | C01-C04、B02-B04。 |
| 搜索 | `mall_search_term`、`mall_search_log`、`ops_outbox_event`、`ops_index_job` | 搜索词、检索日志、MySQL 到 ES 同步和重建任务。 |
| 交易 | `mall_cart`、`mall_cart_item`、`mall_order`、`mall_order_item`、`mall_order_address`、`mall_order_status_log` | C05-C09 购物闭环。 |
| 模拟支付 | `mall_payment` | INIT/PROCESSING/SUCCESS/FAILED/CANCELLED、幂等键、成功唯一和重复支付保护。 |
| 库存履约 | `mall_warehouse`、`mall_inventory`、`mall_inventory_log`、`mall_shipment` 及事件表 | B09-B11、C09。 |
| 售后 | `mall_after_sale` 及 item/attachment/event 表 | C10、B12-B13 的简化售后；换货需迁移。 |
| 知识库 | `ai_knowledge_source`、`ai_knowledge_version`、`ai_knowledge_chunk`、`ai_faq`、`ai_faq_version` | B06-B08、B16、RAG 知识来源。 |
| RAG 会话 | `ai_chat_session`、`ai_chat_message`、`ai_message_citation`、`ai_trace`、`ai_retrieval_hit` | C11、C12、C15、引用和实验指标。 |
| 反馈评测 | `ai_message_feedback`、`ai_quality_issue`、`ai_eval_*` | B17-B19。 |
| MCP | `ai_mcp_tool`、`ai_mcp_tool_version`、`ai_mcp_tool_role`、`ai_mcp_call` | 三个只读工具的版本、授权、Schema 和审计。 |
| 客服运营 | `cs_ticket`、`cs_ticket_event` | B14-B15 会话接管。 |
| 运维 | `ops_maintenance_job`、`ops_alert_event` | B24 健康、任务、告警和高风险操作。 |

### 3.3 必须或条件性修改的数据库项

| 编号 | 优先级 | 修改内容 | 决策与验收 |
|---|---|---|---|
| DB-01 | P0 | 将当前单文件 DDL 和基线 seed 拆为 Flyway `V1` 至 `V5`，保留 75 表最终结构并分离结构与数据迁移。 | 空库一次迁移成功；重复启动不重复 seed；非法状态约束测试通过。 |
| DB-02 | P1 | `mall_after_sale.type` 增加 `EXCHANGE`；统一 API 值为 `RETURN_REFUND`、`REFUND_ONLY`、`EXCHANGE`。 | UI 三个选项都可提交；非法类型返回 422；状态事件可追溯。 |
| DB-03 | P1 | MCP seed 与 UI 列表统一。建议保留 `getProductRealtimeInfo`、`getOrderStatus`、`estimateDelivery` 三个只读工具。 | B23 只展示数据库实际 ACTIVE 工具，不写死四条 Mock；每次调用可按 traceId 查询。 |
| DB-04 | P2 | 若真正实现优惠券，新增 `mall_coupon`、`mall_user_coupon`。 | 领取、使用、过期状态清楚；订单优惠快照可追踪。 |
| DB-05 | P2 | 若真正实现积分，新增 `mall_points_account`、`mall_points_ledger`。 | 余额由流水汇总校验，不允许前端直接修改。 |
| DB-06 | P2 | 若真正实现收藏/浏览记录，新增 `mall_user_favorite`、`mall_browse_history`。 | 仅用于用户查看，不用于 ItemCF/UserCF 训练；支持本人清除。 |
| DB-07 | P2 | 若实现长期 AI 偏好和隐私请求，新增 `ai_user_preference`、`sys_user_consent`、`sys_privacy_request`。 | 同意可撤回；导出/注销有任务状态和审计；偏好来自用户显式输入。 |
| DB-08 | P0 | 建立与最新 UI 场景一致的独立演示数据集，不与 DDL 混写。至少覆盖用户/角色、分类/品牌、12 个 SPU、多个 SKU、库存、购物车、6 种订单状态、模拟支付、物流、知识版本、AI 会话、引用和黄金问题。 | 固定 ID/业务编号和预期结果；重复初始化幂等；前端不再依赖硬编码数字；测试可从空库复现。 |
| DB-09 | P0 | `mall_order` 增加 `request_hash BINARY(32) NOT NULL`，保存规范化建单请求的 SHA-256；订单幂等记录随订单长期保留。 | 同用户、同幂等键、同 hash 返回原订单；同键不同 hash 返回 409 `IDEMPOTENCY_KEY_REUSED`；宕机回滚后无半条订单。 |

数据库迁移顺序固定为“先扩展数据库，再发布兼容代码，再开放 UI”：

1. `V1` 建字典、用户、RBAC、会话、地址、文件、配置和审计。
2. `V2` 建商品、SKU、购物车、订单、单表模拟支付、库存、履约和售后。
3. `V3` 建模型、Prompt、知识、会话、引用、Trace 和 MCP。
4. `V4` 建客服、反馈、评测、Outbox、索引任务、维护任务和告警。
5. `V5` 写字典、五类角色、权限、模型/Prompt 和三个 MCP 工具 seed。
6. `V6` 仅在 P1 Gate 通过后扩展售后 `EXCHANGE`。迁移前检查现有类型，迁移后再发布接受 `EXCHANGE` 的应用；回滚前必须确认没有 `EXCHANGE` 数据，禁止直接缩窄约束导致历史数据失效。
7. P2 账户资产和隐私表各自使用独立迁移，禁止塞回已经发布的 V1-V6 文件。
8. DB-08 的演示数据使用独立 DML 脚本或 `local/test` 初始化器，禁止和建表 DDL 混在同一迁移；生产配置默认不加载演示数据。
9. DB-09 进入尚未发布的订单结构迁移；若 V2 已在任何共享环境执行，则禁止编辑 V2，必须新增前向迁移增加 nullable 字段、回填 hash、校验后收紧为 NOT NULL。

### 3.4 明确不做的数据库改动

- 不新增 `mall_user_behavior` 作为协同过滤数据源。
- 不新增 ItemCF 相似商品表或 Redis 相似表持久化结构。
- P0 不强制把 `mall_payment` 拆成 PaymentIntent/Attempt/Callback 三表。
- MySQL 不保存 embedding 向量正文；只保存模型、版本、hash、ES 文档 ID 和可追踪元数据。
- 不让 MCP Server 直接连接业务表执行任意 SQL。

## 4. 最新 UI 功能、API 与表映射

### 4.1 C 端与账户端

| 页面 | 最新 UI 中需要实现的功能 | 后端能力/API 组 | 主要表 | 结论 |
|---|---|---|---|---|
| A01 登录 | 登录、限流提示、回跳、后台入口区分 | Auth login/refresh/logout | `sys_user`、`sys_auth_session`、审计 | 满足 |
| A02 注册 | 用户名/手机号校验、密码强度、自动登录 | Auth register | `sys_user`、角色关联 | 满足 |
| C01 首页 | 分类、搜索入口、新品/热门、AI 入口、商品卡 | Catalog、Search suggestion | 商品表、ES product、搜索词 | 满足；“依据浏览偏好”文案需改 |
| C02 分类 | 分类树、品牌/价格/可售筛选、排序、分页 | Catalog/Search query | 分类/品牌/商品、ES product | 满足 |
| C03 搜索 | BM25+kNN+过滤+排序、无结果、依赖错误 | Search API | ES product、`mall_search_log` | 满足 |
| C04 商品详情 | SPU/SKU、媒体、价格、库存提示、加购、商品上下文 AI | Catalog detail、Cart、Assistant | 商品/SKU/媒体/库存、知识表 | 满足 |
| C05 购物车 | 加改删选、失效项、金额摘要、登录拦截 | Current cart APIs | `mall_cart`、`mall_cart_item` | 登录用户 P0 满足；游客合并 P1 |
| C06 结算 | 地址、商品快照、备注、金额重算、库存检查、幂等提交 | Checkout preview、Order create | 地址、订单、库存、Redis preview | 满足 |
| C07 支付结果 | 成功、失败、重复支付、重试 | Mock payment API | `mall_payment`、订单状态日志 | 满足；单表即可 |
| C08 订单列表 | 状态筛选、分页、允许操作 | Own order query/actions | 订单及状态日志 | 满足 |
| C09 订单详情 | 支付/地址/商品快照、物流时间线、取消、确认、AI 查询 | Order detail、Shipment | 订单、支付、物流、售后 | 满足 |
| C10 售后 | 订单项、原因、说明、附件、退货退款/仅退款/换货 | After-sale/File | 售后表、文件表 | P1；换货需 DB-02 |
| C11 AI 全页 | 会话、流式状态、引用、拒答、停止、重试、商品比较 | Assistant SSE、Session | 会话、消息、引用、trace、检索命中 | 满足数据需求；接口未实现 |
| C12 AI 抽屉 | 商品上下文、带 productId 提问、结果回到商品 | 同 C11 | 同 C11 + 商品表 | 作为组件实现，不单独建路由 |
| C13 个人中心 | 订单待办、地址、AI 会话、功能导航 | Account aggregate | 用户、地址、订单、会话 | P0 核心满足；资产数字为 P2 |
| C14 地址 | 增删改、默认地址、删除确认、脱敏回包 | Address CRUD | `sys_user_address` | 满足 |
| C15 会话历史 | 会话分页、查看、继续、删除 | Session APIs | 会话、消息、引用 | P1 满足 |
| C16 账号隐私 | 修改凭证、AI 偏好、导出、注销 | Profile/Consent/Privacy job | 用户、会话、审计；P2 新表 | P2 不满足，执行 DB-07 后开放 |

### 4.2 管理端

| 页面 | 角色 | 最新 UI 中需要实现的功能 | 主要表 | 结论 |
|---|---|---|---|---|
| B00 后台登录 | R3-R6 | 独立登录、按角色进入工作台 | 用户、角色、会话 | 满足 |
| B01 工作台 | R3-R6 | 角色化待办、健康摘要、局部降级 | 订单/任务/工单/告警聚合 | 满足，需聚合 API |
| B02 分类品牌 | 商品运营/管理员 | 分类树、品牌、属性、启停用 | 商品目录表 | 满足 |
| B03 商品列表 | 商品运营/管理员 | 筛选、分页、上下架、同步状态 | 商品、SKU、索引任务 | 满足 |
| B04 商品编辑 | 商品运营/管理员 | 草稿、SKU、媒体、规格、发布门禁 | 商品/SKU/文件/Outbox | 满足 |
| B05 索引同步 | 商品运营/管理员 | 对账、重试、单品/全量重建 | Outbox、索引/维护任务、代际/重建分项、cleanup意图和mall_search_log | **部分满足**：实时对账、运营修复/发布、旧任务当前授权/事务重试审计及管理员全量/清理/核对已验；当前1012单测/18相关IT通过（旧69不重计）。UI/正式保留/资料质量/容量/多实例仍待，无生产删除。 |
| B06 知识列表 | 运营/客服/管理员 | 来源、版本、状态、绑定商品、预览 | 知识源/版本/分块、审计 | **部分满足**：来源授权审计、版本查询/私有预览、上传登记/本人失败清理及版本/任务公开失败摘要已验；UI/正式资料质量仍待。 |
| B07 上传任务 | 运营/客服/管理员 | 上传、解析进度、失败原因、重试 | 文件、知识版本、索引任务、清理意图、审计 | **部分满足**：当前授权/原子登记/回执核实、本人失败/停滞上传有界明确清理及公开失败摘要已验，固定副本1246单测/63相关IT通过；B08确认/UI/正式质量/多实例仍待。 |
| B08 版本回滚 | 商品运营/管理员 | 版本对比、发布、停用、回滚 | 知识版本、任务、审计 | **部分满足**：当前授权/确认原因审计/本人结果核实、旧引用32HTTP、P0引用SSE/版本呈现与消息DTO静态接线局部已验；范围见各knowledge/citation-wire/rag-history-dto契约。完整UI/版本对比、协调发布与正式质量容量仍待。 |
| B09 待履约 | 仓储/管理员 | 仓库范围、待拣货、最小 PII | 订单、库存、仓库授权 | 满足 |
| B10 发货物流 | 仓储 | 承运商、单号、商品项、确认发货 | 发货单/事件/库存日志 | 满足 |
| B11 库存盘点 | 仓储/管理员 | 现存/预占/可售、调整原因、流水 | 库存/库存日志 | 满足 |
| B12 异常订单 | 仓储/客服 | 暂停、转客服、恢复、解决 | 订单异常、工单、审计 | P1 满足 |
| B13 退货入库 | 仓储 | 售后校验、入库、库存流水 | 售后、库存日志 | P1 满足 |
| B14 咨询队列 | 客服 | 按意图/命中/错误筛选、脱敏摘要 | 会话、trace、工单 | 满足 |
| B15 接管台 | 客服 | 原子接管、人工回复、结束接管 | 工单事件、聊天消息 | P1 满足 |
| B16 FAQ | 客服/运营 | 草稿、审核、发布、触发索引 | FAQ 版本、知识任务 | 满足 |
| B17 反馈标注 | 客服 | 点赞点踩、问题分类、修复状态 | 反馈、质量问题 | P1 满足 |
| B18 质量报表 | 客服/管理员 | 引用、拒答、检索、延迟指标 | trace、retrieval、eval | P1 满足 |
| B19 黄金集 | 客服/管理员 | 数据集、问题、来源、运行评测 | `ai_eval_*` | P1 满足 |
| B20 用户角色 | 管理员 | 禁用、角色分配、最后管理员保护 | RBAC 表、审计 | 满足 |
| B21 系统参数 | 管理员 | 阈值、topK、超时、功能开关、版本发布 | `sys_config` | **部分满足**：预算/Chat超时/AI入口/小时限流/回答引用/订单支付保留/知识阈值与两路topK已有版本审计及实际消费者、最终授权与一致快照；最新1662unit/21相关IT，新检索81HTTP，见knowledge-retrieval-settings契约。真实管理UI仍待，Embedding保护补丁待原具体答复；保留参数作用下一批全部待付订单，Chat请求超时非全SSE期限，503计数确认不确定。 |
| B22 模型 Prompt | 管理员 | 外部模型档案、Prompt 版本、激活/回滚 | model/prompt 表 | P1 满足 |
| B23 MCP 策略 | 管理员 | 工具、Schema、角色、超时、调用日志 | MCP 表 | 表满足，UI/seed 需 DB-03 对齐 |
| B24 健康任务 | 管理员 | MySQL/Redis/ES/MinIO/Model API/MCP、任务重试 | 任务/告警 + Actuator | 满足；不得再显示 Ollama |
| B25 审计 | 管理员 | actor/action/target/trace 查询、脱敏 | `sys_audit_log` | 满足 |
| B26 搜索分析 | 管理员 | 搜索日志明细筛选与分页（指纹、结果状态、模式、时间） | `mall_search_log` | 已提供只读管理员明细与按日趋势查询；热词/无结果词文本聚合因仅保存 HMAC 指纹暂不开放 |

## 5. 后端接口基线

所有接口统一使用 `/api/v1` 前缀。列表默认 `page=1&pageSize=20`，后台普通列表使用页码分页，会话、审计和事件流使用游标分页。创建返回 201，删除返回 204，校验失败返回 422，唯一或状态冲突返回 409，未登录返回 401，后台越权返回 403，本人资源可使用 404 隐藏存在性，依赖故障返回 503 并附 `Retry-After`。

| API 组 | 关键接口范围 | 必须保证的规则 |
|---|---|---|
| Auth | register、login、refresh、logout、me、addresses | BCrypt、refresh 轮换、限流、ownerId、地址加密。 |
| Catalog | categories、brands、products、skus、media、publish/off-sale | 公开端只读 ON_SALE；版本冲突 409；发布同事务写 Outbox。 |
| Search | search、suggestions、admin index jobs/rebuild | ES 不可用返回 503；不能静默全表扫；交易前回 MySQL。 |
| Cart | current cart、items、selection、merge | 数量和 SKU 状态重校验；冲突逐行返回。 |
| Checkout/Order | checkout-previews、orders、cancel、confirm | 金额服务端重算；固定 SKU 锁序；Idempotency-Key。 |
| Payment | mock-pay、payment result | 相同幂等键返回原结果；成功支付不能重复推进订单。 |
| Fulfillment | queues、inventory、adjustments、shipments、events | 仓库数据范围；库存不可为负；所有调整有原因和流水。 |
| After-sale | after-sales、attachments、review、receive | 本人订单项、时间窗、类型枚举、事件只追加。 |
| Knowledge | sources、versions、uploads、jobs、chunks、publish/rollback | 2 秒内受理；解析异步；只有 VERIFY 通过的 ACTIVE 版本可检索。 |
| Assistant | chat/stream、sessions、messages、feedback | POST SSE；事件 id/seq/traceId；引用来自当次候选；无证据拒答。 |
| Guide | guide/chat、reset | 槽位来自显式对话；最多有限轮追问；候选来自 ES 向量和过滤。 |
| MCP | internal realtime APIs、tools、tool policies、call logs | 服务认证、角色、ownerId、Schema、3 秒超时、只读、审计。 |
| Admin | dashboard、users/roles、config、health、jobs、audit | `@PreAuthorize`；高风险操作二次确认；敏感值不回显。 |

### 5.1 API 与 SSE 唯一契约

1. OpenAPI、Java DTO、TypeScript 类型和 SQL CHECK 的枚举以 `contracts-v1` 目录生成的版本化清单为唯一来源；旧 `/api` 文档只能作为历史材料。
2. REST 统一 `/api/v1`。页码分页参数为 `page`、`pageSize`，默认 1/20、最大 100；会话、消息、审计、任务和事件使用不可解释游标 `cursor`、`limit`。
3. POST SSE 使用 `fetch` 读取响应流，不使用只能 GET 的原生 `EventSource`。事件顺序固定为 `accepted -> status* -> token* -> citations? -> toolCalls? -> done|error`。
4. SSE 每个事件都包含 `id/type/seq/traceId/data`；客户端用 `Last-Event-ID` 请求重放并按 `id` 去重，服务端只允许一个终态，Redis 最多保留 5 分钟或 200 条。
5. CI 增加契约漂移检测：发现 `/api/` 非版本路径、未知 enum、缺少 `traceId` 或 SSE 事件字段时失败。

### 5.2 幂等与并发规则

| 场景 | 实现与数据规则 | HTTP/结果 | 必须通过的断言 |
|---|---|---|---|
| 同一用户、同幂等键、同请求体重复建单 | 对规范化 JSON 做 SHA-256，`mall_order.request_hash` 与订单一起提交；Redis 60 秒短锁仅用于削峰，不作为事实源。 | 返回原订单，200，并带 `Idempotent-Replayed: true`。 | 只有一个订单、一组订单项和一次库存预占。 |
| 同一用户、同幂等键、不同请求体 | 比较持久化 request hash，不创建或修改订单。 | 409 `IDEMPOTENCY_KEY_REUSED`。 | 原订单和库存保持不变。 |
| 建单事务提交前宕机 | 订单、订单项、地址快照和预占同事务回滚；短锁到期后允许重试。 | 重试按新请求正常执行。 | 不存在半订单、孤立订单项或库存泄漏。 |
| 模拟支付重复请求 | `mall_payment.request_hash` + 唯一键判定；相同请求返回原支付结果。 | 同 hash 重放 200；不同 hash 返回 409。 | 成功支付至多一条，订单只推进一次。 |
| 支付与 30 分钟取消并发 | 锁定订单聚合行并按 version/状态 CAS；先提交的合法状态转换获胜。 | 取消先提交则支付 409；支付先提交则取消任务跳过。 | 不出现 `CANCELLED` 且支付成功，不重复释放库存。 |
| 多 SKU 并发预占 | 按 `warehouse_id, sku_id` 升序锁库存行，校验 `available_qty` 后统一更新。 | 任一 SKU 不足则整个建单 409。 | 无负库存、无部分预占、无死锁重试失控。 |
| ES 收到乱序 Outbox | ES 文档 ID 固定为聚合 ID，使用 `version_type=external_gte` 和 `aggregate_version`；下架写不可搜索 tombstone 文档而非依赖物理删除。 | 旧版本事件记为已忽略，不覆盖新文档。 | 乱序回放后 ES 版本和 MySQL `search_version` 一致。 |
| 并发移除最后管理员 | 先 `SELECT` 锁定 `PLATFORM_ADMIN` 角色行，再统计有效管理员并修改关联。 | 最后一名返回 409 `LAST_ADMIN_REQUIRED`。 | 两个管理员并发降权后至少保留一名。 |

### 5.3 游客身份升级与数据范围

- P0 购物车只支持登录用户；游客购物车合并是 P1。P1 实现时，客户端匿名购物车在登录后逐 SKU 重校验并合并到用户活动购物车，相同 SKU 数量相加但最大 99，失效/下架项返回冲突明细；服务端价格和库存覆盖客户端值。
- 游客 AI 会话以 `guest_key_hash` 归属。登录时只允许绑定当前浏览器持有有效证明、未过期且尚无 userId 的会话；不扫描或合并其他匿名会话，不改变消息顺序，也不产生浏览行为表。绑定操作写审计。
- owner 资源（地址、订单、会话、售后）必须在 SQL 条件中包含当前 userId；未授权访问统一按 404 隐藏存在性。
- 仓储人员只能读取 `sys_user_warehouse` 当前授权仓库的待处理资源；订单转仓后，旧仓库人员只保留已执行事件的脱敏审计可见性，不能继续操作订单；跨仓订单按 shipment/库存行拆分授权，不因能看一个仓库而暴露另一仓地址或库存。

### 5.4 依赖故障与降级矩阵

| 故障依赖 | 受影响功能 | 用户可见行为 | 技术兜底与验收 |
|---|---|---|---|
| MySQL | 登录、商品事实、购物车、订单、后台写操作 | 对相关操作返回 503 和重试提示；静态页面可打开但不能伪造成功。 | 快速失败，禁止写 Redis/ES 形成新业务事实；恢复后无半事务。 |
| Elasticsearch | 搜索、向量导购、RAG 检索 | 搜索显示“搜索暂不可用”并提供分类入口；商品详情和交易仍可用。 | 禁止回退 MySQL 模糊全表扫；记录 `SEARCH_UNAVAILABLE`。 |
| Embedding API | 新商品/知识向量化、向量召回 | 普通 BM25 搜索继续；导购提示语义能力暂不可用。 | 索引任务进入 `RETRY_WAIT`；已存在的 BM25 证据满足阈值时可做受限 RAG。 |
| Chat API / 配额 | AI 生成、槽位抽取 | AI 返回明确错误和普通搜索入口；商品、购物车、订单完全可用。 | 503 `MODEL_UNAVAILABLE` 或 `MODEL_QUOTA_EXHAUSTED`，不自动切换未批准供应商。 |
| Redis | 登录/公开搜索限流、preview、SSE 重放、短期槽位 | 已签发 access token 的普通目录等不依赖 Redis 的只读请求可继续；登录、公开搜索、结算预览、AI 新请求快速失败；断线提示无法恢复。 | 交易事实不丢；refresh 仍以 MySQL session 校验；不得无上限放开登录/公开搜索/AI。 |
| MinIO | 图片/知识/售后附件上传与下载 | 商品使用占位图；上传返回 503；无附件交易仍可继续。 | 任务保持待重试，不把失败文件标为 ACTIVE。 |
| MCP | 实时价格/库存/订单/配送问答 | 静态知识可继续；动态问题明确“暂时无法查询”，提供订单页或商品页入口。 | SSE `toolCalls` 标失败并以 `done(DEGRADED)` 结束；不得用索引旧值冒充实时值。 |

### 5.5 MCP 失败契约

| 内部失败 | 内部 HTTP/错误码 | Assistant SSE 行为 |
|---|---|---|
| 工具超时 | 504 `MCP_TIMEOUT` | `toolCalls` 标记 timeout；有可靠静态证据则继续，否则 `done(DEGRADED)`。 |
| 工具不存在或已禁用 | 404 `MCP_TOOL_NOT_FOUND` | 不尝试猜测工具名，记录安全审计并降级。 |
| 角色无权调用 | 403 `MCP_TOOL_FORBIDDEN` | 对用户只显示“当前操作不可用”，不暴露策略细节。 |
| 查询他人 owner 资源 | 404 `RESOURCE_NOT_FOUND` | 不暴露订单是否存在，记录 DENIED 审计。 |
| 输入/输出 Schema 不符 | 422 `MCP_SCHEMA_INVALID` | 丢弃不可信结果，不注入 Prompt。 |
| MCP 服务不可用 | 503 `MCP_UNAVAILABLE` | 进入依赖降级矩阵，不编造动态事实。 |

### 5.6 数据治理与保留期

| 数据 | P0 保留规则 | 删除/脱敏与日志规则 |
|---|---|---|
| AI 会话与消息 | 默认 30 天；用户主动删除后立即从普通查询隐藏。 | 到期删除或匿名化 userId；质量样本必须单独脱敏，不导出完整原文。 |
| AI trace / 检索命中 | 默认 90 天，论文实验版本冻结到答辩结束。 | query 只存 hash/脱敏摘要；禁止记录完整 Prompt、模型密钥、地址和手机号。 |
| 应用运行日志 | local 7 天，演示/部署环境 30 天。 | 结构化记录 traceId、actorId、action、result、duration、errorCode；自动扫描 token、手机号、地址和 `sk-`。 |
| 审计日志 | 至少覆盖完整项目周期，建议 1 年。 | 追加写；普通业务 API 不允许更新/删除；before/after 仅存脱敏摘要。 |
| 订单/支付/库存流水 | 按交易演示事实长期保留。 | 不随用户清除会话删除；个人标识按 P2 注销规则匿名化。 |
| 上传文件 | 与业务/知识版本生命周期一致。 | 私有桶；删除元数据前先校验引用关系，操作写审计。 |

## 6. 角色任务与验收

| 角色 | 必须能完成的任务 | 必须被拒绝的任务 | 主要页面 |
|---|---|---|---|
| 游客 | 浏览、搜索、公开 AI 商品知识问答 | 结算、订单、地址、本人数据查询 | C01-C04、C11-C12 |
| 消费者 | 加购、结算、模拟支付、本人订单/地址/会话、AI 导购 | 他人订单、他人地址、后台 API | A01-A02、C05-C15 |
| 客服/AI 运营 | 咨询队列、FAQ、脱敏会话、质量标注 | 修改库存、支付、系统安全策略 | B06-B07、B14-B19 |
| 商品/内容运营 | 分类品牌、商品 SKU、媒体、知识资料、索引任务 | 查看完整用户 PII、修改平台 RBAC | B02-B08、B16 |
| 仓储/履约人员 | 授权仓库订单、库存、拣货、发货、退货入库 | 越权仓库、模型配置、角色管理 | B09-B13 |
| 平台管理员 | 用户角色、参数、模型、MCP、健康、任务、审计 | 绕过订单/库存状态机直接改业务事实 | B01、B20-B25 |

每个角色至少编写一条正常流程、一条水平越权、一条垂直越权和一条依赖失败测试。前端菜单隐藏只是体验，后端必须通过 Spring Security、`@PreAuthorize`、ownerId 和 warehouseIds 再次校验。

## 7. 后端工程实施约束

1. 采用模块化单体 `smart-mall-app`，MCP 保持独立 `mall-ops-mcp`；不拆业务微服务。
2. 按 `api/application/domain/infrastructure` 分层，Controller 不直接访问 Mapper。
3. 交易事实只写 MySQL；ES 是可重建读模型；Redis 只放 token、限流、短期 preview、SSE 重放和导购槽位。
4. 商品/知识同步使用事务 Outbox；订单状态由订单状态机服务独占修改。
5. 金额统一 `BigDecimal` 并固定两位小数；客户端金额永不可信。
6. 配置密钥只从环境变量读取；数据库保存配置键或密文，不保存明文 API Key。
7. SSE 每个事件包含 `id`、`type`、`seq`、`traceId`、`data`；Redis 保存最近 5 分钟或 200 条事件。
8. 上传执行 MIME sniff、扩展名/大小白名单、SHA-256 和私有桶；下载使用短时签名 URL 或受控代理。
9. 每个 P0 模块必须同时具备单元测试、集成测试、权限测试和至少一个失败/降级场景。

### 7.1 技术栈能否使用现有 75 张表

**架构上可以，当前工程状态下还不能直接使用。** 表结构与所选技术没有根本冲突，但主应用缺少运行依赖、数据源配置、迁移和 Repository 实现。适配关系如下：

| 技术 | 对现有表/数据的用法 | 兼容判断 | 实现要求 |
|---|---|---|---|
| Java 21 + Spring Boot 3.4.5 | 承载 REST、事务、任务、SSE 和模块化单体 | 兼容 | 保持 Controller → Application → Domain → Infrastructure；外部调用不得占用长事务。 |
| MySQL 8.0.36 | 直接执行包含 JSON、CHECK、生成列、`DATETIME(3)`、`utf8mb4_0900_ai_ci` 的 DDL | 兼容且版本不可降到 MySQL 5.7 | 连接会话固定 UTC；启用严格 SQL 模式；验证 CHECK 真正生效。 |
| MyBatis-Plus 3.5.x + 显式 SQL | 映射 75 张表的普通 CRUD、条件更新、锁和游标查询 | 兼容，但主应用尚未引入运行时依赖 | JSON 使用 Jackson/TypeHandler；BINARY/VARBINARY 使用 `byte[]`；生成列只读；复杂状态机与聚合查询写显式 SQL。 |
| Flyway | 将当前单文件 SQL 变成可重复部署的 V1-V5 和后续迁移 | SQL 包已 staged，运行时当前尚未接入 | DDL 与 DML 分离；迁移发布后不可编辑；空库和升级路径均用 Testcontainers 验证。 |
| Elasticsearch 8.15.3 | 保存 `product_v*` 与 `knowledge_chunk_v*` 搜索/向量读模型 | 兼容，但数据不在 MySQL 向量列中 | MySQL 只存版本、hash、`es_doc_id`；通过 Outbox 重建；RRF/kNN 用 ES 客户端验证，不把 ES 当结算事实源。 |
| Spring AI 1.0.0 | 调外部 Chat/Embedding API，编排 Prompt、Embedding、RAG 和 MCP Client | 兼容，但主应用尚未引入模型 starter | 先锁定模型协议和 embedding 维度；OpenAI-compatible 不代表所有供应商的 embedding 接口完全一致，必要时写 adapter。 |
| Redis 7.2 | refresh 撤销、限流、previewToken、SSE 重放、短期导购槽位 | 兼容，不需要对应持久表 | Redis 丢失不得损坏订单、库存、知识版本和聊天终态；长期偏好不得只存在 Redis。 |
| MinIO | 保存商品媒体、知识原件、售后附件和导出文件 | 兼容 | 对象内容放 MinIO，`sys_file_object` 只存元数据和归属；私有桶、MIME sniff、hash 和短时 URL。 |
| Spring Security 6 | 使用 `sys_user`、会话和 RBAC 表完成认证授权 | 表结构兼容，代码未完成 | 主应用当前除健康接口外 `denyAll`；需实现 JWT/refresh/RBAC/ownerId。MCP 当前公开路径必须改为服务认证。 |
| Vue 3 UI | 通过 `/api/v1` 和 SSE 使用聚合 DTO | 数据域兼容，尚未联调 | 不让 Vue 直接对应单表；价格/库存/权限/状态由后端聚合和校验；删除浏览器 Mock。 |

### 7.2 后端读取真实表数据前的启动门禁

满足以下条件后，才能说“技术栈已经正常使用现有表数据”：

1. `smart-mall-app/pom.xml` 已加入 MySQL Driver、Flyway MySQL、MyBatis-Plus、Redis、Elasticsearch、MinIO、Spring AI、Tika/PDFBox、Resilience4j 和对应 Testcontainers 依赖。
2. Docker Compose 已包含 MySQL、Redis、Elasticsearch、MinIO；当前 Compose 只有两个应用服务，不是完整运行环境。
3. Flyway 能从空库建立 75 张表，并验证第二次启动无漂移；应用禁止 `ddl-auto` 自动改表。
4. 持久化映射完成 `BIGINT UNSIGNED` 63 位 ID 边界、JSON、加密二进制字段、生成列、UTC 时间和 `DECIMAL(12,2)`/`BigDecimal`。
5. DB-08 演示数据可从空库复现，UI 展示的商品、订单、库存、引用和报表均能追溯到数据库/ES，而不是 HTML 常量。
6. MySQL、ES、Redis、MinIO 和模型 API 任一故障都有明确 503/降级路径；交易事实仍以 MySQL 为准。
7. 通过至少一条完整证据链：`页面操作 -> /api/v1 -> 应用服务 -> MySQL/ES -> API DTO -> UI`，并保留接口测试与 SQL/Trace 证据。

### 7.3 前端实施归属与页面策略

现有 `mall-web` 已有 31 个唯一页面编号对应的 Vue 路由以及 AI 抽屉组件，因此选择**增量改造**，不重新开发 44 个 HTML 页面。每个后端领域完成时，同周完成对应 Vue 数据层、错误态、权限态和响应式联调。

| 编号 | 范围 | v1.2 处理方式 |
|---|---|---|
| FE-01 | 首页推荐 | 已移除 `CF | VECTOR`、ItemCF 和浏览行为文案；正式接口为 `/api/v1/recommendations/home`，只返回 `POPULAR/NEW/SCENE/SESSION` 来源。 |
| FE-02 | 公共 API | `.env.example`、HTTP 客户端和 Assistant fallback 统一 `/api/v1`；CI 禁止新增无版本业务路径。 |
| FE-03 | 已有 P0 页面 | A01-A02、C01-C11、C13-C14、B00-B07、B09、B11、B14、B16、B20-B21、B24-B25 复用现有组件，按领域逐步移除 Mock。 |
| FE-04 | P0 缺页/占位 | 增加 B10 发货页面；C12 继续作为商品详情 AI 抽屉；B12/B18 占位不计入 P0 完成。 |
| FE-05 | P1 页面 | C10 换货、C15 会话历史、B08、B12-B13、B15、B17-B19、B22-B23 仅在 P0 Gate 通过后实现。 |
| FE-06 | P2 页面 | C16 隐私任务、B26 搜索分析以及优惠券/积分/收藏/浏览历史不阻塞毕业设计验收。 |

前端页面完成定义：视觉与 `mall-ui-prototype` 对齐；不直接 import `mocks/*`；正常/加载/空/错误/无权限状态可触发；API/SSE 契约测试通过；桌面 1440px 与移动 390px 无溢出；关键流程保留截图和 traceId。

### 7.4 实验协议与指标采集

2026-10-29新增独立材料声明检查工具`check_golden_materials.py`及最终31项测试，契约见`backend/docs/day65/golden-materials-contract.md`。检查80条分层、主标注与至少16条分层复核声明的内部一致性；只演示2条合成元数据，原指标工具不改。COMPLETE只是机械声明完整，真实资料/真人身份/独立性/标签正确性未验证，formalDatasetReview与gate仍NOT_EVALUATED；以下人工材料、复核和真实运行要求均未由工具替代。

2026-10-27新增离线来源级指标计算工具及25项合成测试，见backend/tools/retrieval-eval/README.md和backend/docs/day65/retrieval-metrics-contract.md；仅为以下协议的计算准备，不替代80条标注、独立复核、实际检索/模型运行与系统验收。MRR明确为输入排名窗口内的观测值；工具不实现B19/P1管理功能。

1. 黄金集最终固定 **80 条**：商品事实 20、商城/售后政策 15、无证据与注入拒答 15、MCP 实时查询 10、单轮/多轮导购 20。第 9 周完成初版，第 10 周复核，第 14 周冻结。
2. 学生完成全部标注；导师或同学分层复核 20%。记录标注人、日期、分歧和最终结论。没有第二标注人时在论文中声明限制。
3. 固定 MySQL 演示数据版本、ES alias/index version、Chat/Embedding model profile、Prompt version、topK、RRF 参数、温度、随机种子或供应商可用的等价确定性配置。
4. 每种实验至少预热后运行 3 次，报告中位数和离散范围；检索质量与生成质量分别统计，不用主观生成分数替代 Recall/MRR。
5. 第 14 周用 3 天分别完成检索、RAG、导购实验，另设 1 天清洗、复核和制图；原始 JSON/CSV、运行参数和 traceId 归档。

| 指标 | 数据来源与计算口径 |
|---|---|
| Recall@5、MRR、NDCG@K | `ai_eval_case`/`ai_eval_case_source` 的期望集合 + `ai_retrieval_hit` 排名，结果写 `ai_eval_result`。 |
| 无结果率、搜索延迟 | `mall_search_log` 的 normalized query、结果数和耗时；区分合法无结果与依赖失败。 |
| 引用正确率、拒答正确率 | `ai_message_citation`、`ai_eval_result` 与人工复核结果。 |
| 首 token、总延迟、错误率 | `ai_trace.first_token_ms/total_ms/status/error_code`。 |
| 槽位完整率、平均追问轮数 | `ai_chat_message.metadata_json.guideSlots/guideRound` 与会话消息序号；正式消息落库时保存槽位快照。 |
| 候选命中率、任务完成率 | `ai_retrieval_hit` 的商品候选与 `ai_eval_case.product_id` 对照；会话终态和人工复核写入运行 `metrics_json`。 |
| 交易不变量 | 订单、支付、库存集成测试；金额、库存、幂等通过率必须 100%。 |

## 8. 16 周、80 个工作日综合实施计划

### 第 1 周：基线、前置决策与设计

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 01 | 冻结任务说明书、v1.2 计划和最新 UI；建立需求/页面/API/表/测试追踪编号；整理开题或中期材料清单。 | 基线清单完成；旧 ItemCF、Ollama、支付三表口径标为历史；学校材料有负责人和日期。 |
| Day 02 | 对 OQ-01/OQ-02 做供应商、协议、数据条款、费用和维度比较；申请测试 Key。 | 候选结论表和 100 次探针脚本准备完成；密钥不入库/代码。 |
| Day 03 | 执行 100 次 Chat/Embedding 探针，记录成功率、p50/p95、首 token、维度、限流与成本。 | 实测报告可复查；不能通过者淘汰。 |
| Day 04 | 由学生提出、导师确认模型与维度；设计 Flyway V1-V5、DB-08 demo 与独立 perf 数据集。 | OQ-01/OQ-02 关闭或 G1 明确阻断；DDL/DML/perf 数据分离。 |
| Day 05 | 冻结状态、金额、分页、错误、幂等、SSE 和降级契约；盘点 `mall-web` 路由；建立论文目录与文献矩阵。 | OpenAPI 公共 Schema、枚举差异、FE-01~06 和论文提纲完成。 |

### 第 2 周：工程底座与通用能力

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 06 | 补齐主应用依赖并做 Java 21 / Boot / Spring AI / MyBatis-Plus / ES 最小兼容启动。 | Maven 依赖收敛；无 SNAPSHOT；兼容性结论表、依赖漏洞扫描和最小启动通过。 |
| Day 07 | 建立 Docker Compose 开发依赖和 `.env.example`。 | MySQL、Redis、ES、MinIO 可启动；无密钥提交。 |
| Day 08 | 实现统一响应、输入白名单、错误码、traceId、结构化日志脱敏和安全响应头。 | 400/401/403/404/409/422/429/503 通过；日志扫描无 token、手机号、地址和 Key。 |
| Day 09 | 接入 Flyway V1-V5，并实测 CHECK、生成列、DATETIME(3)、BIGINT UNSIGNED、collation。 | 空库/重复启动通过；75 表与约束一致；产出逐项验证 SQL。 |
| Day 10 | 建立 OpenAPI、Testcontainers、架构测试和前端契约客户端；完成 G1。 | `/api/v1`、SSE、DTO 和枚举冻结；模型/维度已锁定；CI 全绿。 |

### 第 3 周：认证、账户和 RBAC

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 11 | 实现注册、用户名/手机号规范化、BCrypt 和默认 CUSTOMER 角色。 | A02 成功/重复/非法输入测试通过。 |
| Day 12 | 实现登录、失败计数、账号枚举防护、锁定和 Redis 原子限流。 | A01 正常、错误密码、锁定、429、伪造转发 IP 测试通过。 |
| Day 13 | 实现 RS256 access JWT、HttpOnly refresh Cookie、轮换、退出、精确 CORS 与 Cookie 端点 CSRF。 | refresh 重放撤销 token family；恶意 Origin/缺 CSRF 返回 403。 |
| Day 14 | 实现角色权限、缓存失效、方法授权和锁定角色行的最后管理员保护。 | 五类角色映射、水平/垂直越权和并发降权测试通过。 |
| Day 15 | 实现资料/地址 ownerId；把 A01/A02/C13/C14 Vue 改为真实 `/api/v1` 数据。 | 他人地址返回 404；页面正常/错误/无权限态和移动端联调通过。 |

### 第 4 周：商品目录、SKU、媒体和发布

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 16 | 实现分类、品牌、属性管理和字典缓存。 | B02 树无环；被引用分类不能直接删除。 |
| Day 17 | 实现商品聚合、草稿、乐观锁和后台分页查询。 | B03/B04 保存和冲突测试通过。 |
| Day 18 | 实现 SKU、规格组合、价格校验和可售状态。 | 重复规格组合 409；已交易 SKU 只能停用。 |
| Day 19 | 实现 MinIO 私有上传、MIME/大小/hash 校验和商品媒体关联。 | 非法文件 422；主图唯一；短时访问地址有效。 |
| Day 20 | 实现发布/下架与 Outbox，加入商品演示数据；联调 C01-C04、B02-B04 Vue。 | 发布门禁、乱序基础测试通过；相关页面不再 import 商品 Mock。 |

### 第 5 周：购物车、结算与订单

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 21 | 实现当前用户购物车查询和加购。 | C05 可加购；下架/缺货返回可定位冲突。 |
| Day 22 | 实现数量修改、选择、删除和失效项检查。 | 数量 1-99；服务端结果覆盖客户端金额。 |
| Day 23 | 实现结算预览、地址/SKU/价格/库存重校验和短期 previewToken。 | C06 可显示差异；过期 preview 返回 409。 |
| Day 24 | 按第 5.2 节实现 request hash 幂等建单、快照和固定 SKU 锁序预占。 | 同键同 hash 重放、同键异 hash 409；无负库存和部分订单。 |
| Day 25 | 实现本人订单与状态机；联调 C05-C06、C08-C09 Vue。 | 他人订单 404；购物车、结算、订单页面移除交易 Mock。 |

### 第 6 周：模拟支付、库存与履约

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 26 | 实现 `mall_payment` 模拟支付成功、失败、取消和幂等。 | C07 三种 UI 状态可复现；重复请求返回原结果。 |
| Day 27 | 实现待支付取消、库存释放、确认收货和支付/超时取消竞态。 | 先提交状态获胜；无成功支付且已取消、无重复释放。 |
| Day 28 | 实现仓库、库存查询、调整和库存流水。 | B11 按仓库授权；负库存被阻断。 |
| Day 29 | 实现待履约队列、原子领取和拣货状态。 | B09 只返回授权仓库及最小 PII。 |
| Day 30 | 实现发货/物流与固定交易数据；新增 B10 Vue 并联调 C07、B09-B11。 | 发货事务正确；支付、库存、履约页面无 Mock；G2 商城闭环通过。 |

### 第 7 周：Elasticsearch 商品搜索

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 31 | 使用已关闭的 OQ-02 值建立 mapping、IK、版本化 alias；未关闭则阻断本周。 | `product_v1`/`product_read` 可创建；启动时实测维度一致。 |
| Day 32 | 实现商品 ES 文档装配和 Embedding 适配器。 | 只索引 ON_SALE；文档记录商品版本。 |
| Day 33 | 实现 Outbox Worker、`external_gte`、不可搜索 tombstone、幂等重试。 | 商品更新 60 秒内可检索；任意乱序回放不覆盖新版。 |
| Day 34 | 实现 BM25、kNN、结构化过滤和 RRF 混合搜索。 | C02/C03 分类、品牌、价格、排序和分页通过。 |
| Day 35 | 实现无结果/降级与 B05；联调 C02-C03、B05 Vue。 | ES 停机不扫 MySQL；前端区分无结果与故障并提供分类入口。 |

### 第 8 周：知识文件与索引流水线

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 36 | 实现知识源、版本、列表和绑定商品 API。 | B06 可按状态/商品筛选；版本 hash 去重。 |
| Day 37 | 实现知识文件受理和异步 `ops_index_job`。 | B07 上传 2 秒内返回 sourceId/jobId。 |
| Day 38 | 接入 Tika/PDFBox，保留页码、标题和解析错误。 | PDF/DOCX/HTML/TXT 样本通过；损坏文件进入 FAILED。 |
| Day 39 | 实现清洗、约 800 token 分块、120 overlap 和稳定 hash。 | 相同文件重复处理得到相同 chunk 编号/hash。 |
| Day 40 | 批量 Embedding 写 knowledge 索引；联调 B06-B07 上传/任务 Vue。 | 批次重试、超时、维度错误可观察；知识页面不再使用 Mock。 |

### 第 9 周：知识发布与 RAG 检索

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 41 | 实现 WRITE_ES、VERIFY、SWITCH_ALIAS、DONE 阶段。 | 数量/hash/页码验证失败时不得 ACTIVE。 |
| Day 42 | 实现知识发布、停用、失败重试和分块预览。 | B06/B07/B08 后端能力就绪。 |
| Day 43 | 实现 RAG BM25+kNN 并行召回、过滤和 RRF。 | 固定问题能记录三路排名与耗时。 |
| Day 44 | 实现证据门禁、topK、阈值、冲突检测和拒答。 | 无证据不会生成商品参数、政策或实时事实。 |
| Day 45 | 实现 citation/retrieval hit，扩充黄金集初版至 80 条并完成分层；同步完成论文需求与总体设计章初稿。 | 引用可定位；数据集类别/来源明确；论文前三章或学校等价章节达到可评审状态。 |

### 第 10 周：Spring AI、Prompt 与 SSE

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 46 | **已完成 provider-neutral Chat provider 适配边界**：OpenAI-compatible completion/SSE 增量端口、模型配置、HTTPS/回环地址门禁、有限重试、配额/上游错误归一化和敏感响应不落日志；尚未接入 Spring `SseEmitter`/HTTP。 | 未配置模型明确依赖不可用；17 项本地契约测试和 `smart-mall-app` 全量测试通过；真实 Chat provider smoke、SSE HTTP 接线和 C 端联调仍待后续切片。 |
| Day 47 | 实现 Prompt 版本、证据分区、XSS/Prompt 注入与不可信工具结果防护。 | ACTIVE Prompt 门禁；恶意文档/用户输入/HTML 输出安全测试通过。 |
| Day 48 | **已完成会话持久化、创建入口、游客历史 owner 和游客→登录归属迁移边界**：消息序号、消息状态和 owner/guest 隔离；默认 30 天过期；登录 JWT 和随机 HttpOnly 游客 owner cookie 均可创建会话；持有有效 cookie 的游客可读取自己的会话/消息并软删除；登录后可用当前 cookie + JWT 原子绑定未过期游客会话并写审计。消息 HTTP/SSE 仍待实现。 | MySQL owner 隔离、`FOR UPDATE` 并发序号、游客 cookie 轮换/优先级、缺失 cookie 401、归属切换/审计测试通过；C11 新建/历史/绑定入口已开放，继续会话与 SSE 尚未开放。 |
| Day 49 | **已完成 provider-independent SSE 契约与 Spring MVC `SseEmitter` 发送桥边界**：事件校验、顺序发送、终态关闭、断开/超时状态和发送失败归一化；真实 fetch POST SSE Controller、重连重放和 Chat/检索编排仍待实现。 | 4 项发送桥测试和 `smart-mall-app` 全量测试通过；不宣称 C 端真实 SSE 已联调。 |
| Day 50 | 实现取消、心跳、重放与降级；联调 C04 抽屉/C11 Vue；同步完成论文 RAG 实现章节素材。 | 重连不重复 token；AI 页面不再默认 Mock；流程图、接口与 trace 样例归档。 |

### 第 11 周：向量多轮 AI 导购

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 51 | **部分完成**：候选服务已定义叶分类ID、预算、场景、精确SKU规格与排除品牌的有界不可变输入Schema；自然语言映射/模型抽取与会话来源接线仍待补。 | 当前仅显式请求条件参与候选；不据Schema构造测试宣称模型提取或偏好来源已验收。 |
| Day 52 | **部分完成**：规则路由、ACTIVE Prompt/hash、当前消息模型提案和严格解析已实现；受控目录精确映射/歧义冲突阻断已接，成功全部需确认。确认HTTP已在Day54接线；模型意图、语义质量与真正搜索回退待补。 | 目录映射历史554单测、目录映射集成1/1、18项观测/17次本地合成Chat HTTP通过；历史提案契约541单测/1IT另有证据。词法阻断及待确认预览不替代完整语义或正式模型验收。 |
| Day 53 | **内部候选能力已完成**：纯kNN及同SKU预算/规格过滤、当前目录批量复核、前100窗口计数与>20收窄判断；导购HTTP与会话编排待接。 | 新增6项单测、全量521/521、最终真实ES/MySQL/本地合成Embedding专项1/1通过；返回候选当前上架且满足支持的硬条件，不替代完整导购/G4。 |
| Day 54 | **部分完成**：导购状态/确认/幂等/候选/历史/引用/回退/编辑/发布链及调度/续租/503恢复耗尽已有；知识过期预算、商品/知识真实崩溃恢复及商品ES写后SQL确认前幂等恢复已补。多实例/任意迟到写入、正式质量/UI等待补。 | 新post-write1IT/26HTTP首轮通过，8Embedding/2Chat，506次期限前检查、同事件/job新租约、ES内容/序号/任期不变且SQL推进4。1177输入/2证据归档匹配，收尾仅并行预算IT变化见closeout，本轮证据/源码保持；728/30仅历史，G4/P0未通过。 |
| Day 55 | 实现 Top-3 与引用；联调 C04/C11/C12 导购 Vue；同步完成论文导购实现章节。 | 每条理由可追溯；Vue/Java/文档均不存在 CF 通道。 |

### 第 12 周：P0 管理端与角色闭环

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 56 | **部分完成**：计数/健康/入口/六类明细及启用ES/MinIO验证已有；参数白名单和混合view已实际补齐。当前源码入口/参数及计数重集成通过，其他影响范围、前端与容量待验。 | 最新当前捕获快照19项定向检查、新1IT/32HTTP及计数1IT/22HTTP；905声明匹配。历史导购编译错误已修正，持续并行源码仍需绑定证据，B01/P0不关闭。 |
| Day 57 | **部分完成**：真实上传失败→本人HTTP发现ID→明确恢复后端核心链已有；前端、原计划其他任务/容量与全角色系统待验，自动扫描不默认新增。 | 新1IT27应用HTTP＋2成功GET/1缺失HEAD、前32定向独立保留；GET两行由人类具体委托安全决定后应用，total3→2/外人保持。非当前全量/正式数据或系统Gate。 |
| Day 58 | 完成 B09-B11 履约、发货和库存管理接口联调。 | 仓储越权、重复发货和负库存测试通过。 |
| Day 59 | 完成 B14/B16 咨询只读队列、FAQ 发布和知识索引联动。 | 客服仅见脱敏摘要；FAQ 发布可改变后续检索。 |
| Day 60 | **部分完成**：角色/健康/任务/审计已有分层链；告警操作、B21每日模型上限、Chat请求超时及AI入口开关已有版本/审计/实际消费者。B21其他参数、前端和系统联调仍待；演示/论文另按计划。 | 最新入口候选30+当前启动18跨阶段定向/新1IT61应用+3本机Chat HTTP通过，已接受流/所属历史回放重置保留；948当前输入/949声明与3证据匹配。旧超时66/34+4、调用上限51/64和告警8/36各按原专项，不相加或关闭G5/P0。 |

### 第 13 周：P0 收敛与条件 P1

> Day 60 的 P0 功能 Gate 未通过时，本周全部用于 P0 修复；通过后只选择答辩价值最高且能在本周闭环的 P1，不强行塞满所有 P1。

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 61 | 复查所有 P0 页面/API/表追踪；若选择换货则执行 DB-02，否则正式 Vue 隐藏换货。 | 每项 P0 有实现和测试证据；售后枚举不存在半开放状态。 |
| Day 62 | 执行认证、CSRF、注入、水平/垂直越权、最后管理员、文件与日志脱敏模块级补漏。 | 认证/CSRF/最后管理员已有集成证据，483 项单元测试通过；文件访问及 V1→V14 MySQL/MinIO 集成 10/10 通过，安全补漏验收关闭。 |
| Day 63 | 按第 5.4 节执行 MySQL/ES/Redis/MinIO/Chat/Embedding/MCP 故障注入。 | 最新全量单测 492/492、结算与业务故障整应用集成 17/17、知识重试 13/13、模型 HTTP 11/11 通过；六类 P0 依赖已有模块/业务故障证据。真实 provider/正式索引数据与完整系统 Gate 保持独立验收；MCP 执行故障仍属未实现 P1，不把查询能力当作执行完成。 |
| Day 64 | 执行 SQL/N+1、连接池、缓存失效、限流和核心链路性能基线。 | JDBC/真实 HTTP 读取与结算下单、连接池饱和、缓存失效和并发限流已补证；目录/文件查找、热缓存借连接、冷鉴权误报 401 和下单 SKU 逐条读取已修复；496 单测、结算 23 与写基线 1 通过。继续 AI 延迟基线，正式 provider 与全链路 Gate 仍待验证。 |
| Day 65 | **Gate复核进行中**：此前导购编译错误已修正，最新捕获当前应用main编译及B01参数/角色计数定向重集成通过（19检查、32及22HTTP）；购物/FAQ/RBAC/发布/审计/客服/工作台/导购等历史分层证据保留，各按清单范围，不冒充全系统。 | 继续按最新导购投影报告与依赖影响补当前业务验证、真实创建商品与索引衔接等实际缺口、前端及正式provider/索引数据/全角色验收；G4/P0不关闭，P1不提前接收。 |

### 第 14 周：实验、部署候选与实施验收

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 66 | 清洗并冻结 80 条黄金集、搜索查询集、模型/Prompt/索引/数据版本；完成 20% 复核。 | 数据集版本不可变；分歧和限制记录完整。 |
| Day 67 | 运行 BM25、纯向量、混合检索实验各 3 次。 | Recall@5、MRR/NDCG、无结果率、延迟原始数据与图表完成。 |
| Day 68 | 运行 RAG 引用、拒答、Prompt 注入、首 token 实验各 3 次。 | 引用正确率、拒答正确率、首 token 和失败样例可追溯。 |
| Day 69 | 运行单轮/多轮导购实验各 3 次。 | 槽位完整率、候选命中率、平均追问轮数、解释正确率和完成率完成。 |
| Day 70 | 复核统计、生成图表、完成新环境部署候选，并撰写论文实验章初稿。 | G3-G5 实验与系统证据齐全；论文实验章数据可复算。 |

### 第 15 周：系统验收与论文初稿

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 71 | 执行全角色、商城、RAG、安全、并发和降级系统级回归。 | 无 P0 缺陷；模块周测试与系统回归证据关联。 |
| Day 72 | 执行 Vue 关键路径 E2E、1440/390 响应式、可访问性和大响应检查。 | 消费者端与必要管理端可运行；无 Mock 事实和关键溢出。 |
| Day 73 | 在空环境执行 Docker、Flyway、demo seed、ES alias、MinIO 初始化和恢复演练。 | 一条命令启动；不依赖开发机历史数据。 |
| Day 74 | 整合需求、设计、实现、测试、实验和图表，完成论文完整初稿。 | 章节、图表、引用、接口和代码事实一致。 |
| Day 75 | 执行格式、引用、查重前自检并提交导师反馈；冻结答辩演示脚本 v1。 | 问题清单有优先级、负责人和截止日。 |

### 第 16 周：缺陷修复、论文定稿与答辩

| 工作日 | 当日任务 | 当日交付与验收 |
|---|---|---|
| Day 76 | 只修复系统和论文阻断项，重跑受影响测试与实验。 | 修复可追踪，无无关扩范围。 |
| Day 77 | 冻结 OpenAPI、数据库字典、架构图、部署和操作说明。 | 文档、接口、枚举、实现一致。 |
| Day 78 | 根据反馈修改论文、复核引用和实验数字并形成定稿候选。 | 所有结论能回到原始数据、traceId 或文献。 |
| Day 79 | 完整演练前台、后台、AI、拒答、降级和恢复；准备录屏/截图离线材料。 | 连续演示成功，外部 API 不可用时仍能解释和展示证据。 |
| Day 80 | 冻结代码与论文，归档 tag、压缩包、校验值、PPT、演示脚本和复现说明。 | G7 通过；不再临时增加功能。 |

## 9. 每日执行方式

每个工作日按以下顺序执行：

1. 上午先运行上一日测试和依赖健康检查，确认基线没有回退。
2. 当天只完成表中一个主要目标，不并行扩展 P2 页面。
3. 先冻结 DTO、错误码、权限和状态，再写 Controller/Service/Repository。
4. 当天代码必须附带测试；没有测试和接口示例不得标记完成。
5. 下班前记录完成项、失败项、traceId、下一日阻塞和范围变更。

每日完成定义：编译通过、对应测试通过、OpenAPI 更新、数据库迁移可重放、角色权限通过、错误态可从 UI 触发、没有明文密钥和敏感日志。

从第 9 周起，每周至少形成一项可直接进入论文的版本化证据（章节、架构图、流程图、表设计说明、实验数据或测试图表）；论文任务不是“有空再写”，与代码任务具有同等 Gate 效力。

## 10. 阶段 Gate

| Gate | 截止 | 必须满足，否则不得进入下一阶段 |
|---|---:|---|
| G1 数据、依赖与契约 | Day 10 | OQ-01/OQ-02 关闭；100 次探针、兼容启动、Flyway 空库、`/api/v1`/枚举/SSE 冻结；无 ItemCF/Ollama。 |
| G2 商城闭环 | Day 30 | 注册到模拟支付、订单、履约和对应 Vue 可重复演示；金额/库存/幂等正确。 |
| G3 搜索知识 | Day 45 | 商品/知识索引可重建；BM25+kNN+RRF 有固定数据；论文需求与设计章可评审。 |
| G4 RAG 导购 | Day 55 | SSE、引用、拒答、多轮向量导购和 Vue 入口完整；无协同过滤；实现素材已归档。 |
| G5 P0 管理端 | Day 60 | 主要角色 API/UI、健康、任务、审计可联调；首版演示脚本与论文实现章初稿完成。 |
| G6 P0 正式验收/P1 决策 | Day 65 | 安全、并发、性能基线与降级矩阵全绿；只有剩余工期明确时才接收 P1。 |
| G7 实验与部署候选 | Day 70 | 80 条黄金集、三类实验、图表和空环境候选版本可复查；论文实验章初稿完成。 |
| G8 论文与系统初稿 | Day 75 | 系统回归、E2E、恢复演练、论文完整初稿和导师问题单完成。 |
| G9 最终交付 | Day 80 | 新环境可部署；测试/实验可复查；论文、PPT、演示脚本与代码一致。 |

## 11. 立即需要修订的现有口径

1. **已完成（静态 UI）**：首页改为热门、新品与场景推荐；账户资产改为规划中；设置页移除行为推荐；模型页不写死供应商/维度；健康页不显示 Ollama；MCP 页展示三个只读工具。
2. **已完成（Vue 口径）**：`mall-web` 已移除 `CF | VECTOR`、ItemCF、Redis 相似表和“猜你喜欢/协同过滤”文案；API base 已统一为 `/api/v1`。当前仍是规则 Mock，正式联调时按 FE-01 替换为 API。
3. **待 P1 决策**：售后 UI/Java/TypeScript/SQL 统一 `RETURN_REFUND`、`REFUND_ONLY`、`EXCHANGE`；不执行 DB-02 就隐藏换货。
4. **待 P2**：隐私导出/注销、长期偏好和优惠券/积分/收藏/浏览历史只保留设计占位，不接真实操作。
5. **待实施**：MCP 和模型管理 Vue 必须从后端 ACTIVE 注册表/档案读取，不显示静态调用量、测试分数或“已配置”状态。
6. **待实施**：后端补齐 Spring AI、MySQL、Flyway、Redis、Elasticsearch 和 MinIO；当前目录骨架不能按完成统计。数据库迁移 SQL 已 staged，但未通过运行时验证。
7. **待实施**：建立 DB-08 demo 与独立 perf 数据，商品、订单、库存、知识、会话、引用和评测页面逐域移除浏览器 Mock。
8. **已修订目标 DDL**：`mall_order.request_hash` 支持同幂等键不同请求体的可靠判定；迁移方式按 DB-09 执行。

## 12. 最终结论

以最新任务说明书和 `mall-ui-prototype` 为准后，现有数据库无需推倒重建即可启动后端 P0：商城交易、Elasticsearch 混合检索、知识入库、Spring AI RAG 和向量多轮导购都有对应的数据基础。但“表结构可承载”不等于“技术栈已接通”或“表内已有 UI 数据”：当前 44 个 HTML 页面中有 37 个页面的数据域可直接承载，7 个页面需要改文案、改为数据驱动或补 P1/P2 迁移；后端主应用仍缺关键运行依赖和业务实现，UI 样例也尚未形成可重复初始化的数据集。

开发前必须先关闭 OQ-01/OQ-02，并完成模型探针、基线冻结、Flyway 拆分、DB-08/DB-09、依赖与 Compose、接口/枚举/SSE 统一；前端复用 `mall-web` 随领域增量联调。P1 只在 P0 Gate 全绿后处理换货、会话历史、客服接管和 MCP；优惠券、积分、收藏、浏览历史、长期偏好和隐私任务留在 P2。

项目管理时不再以“完成了多少 HTML 页面或建了多少表”判断进度，而以九个 Gate 和可重复的端到端验收判断是否完成。

## 13. 独立评审问题关闭记录

| 评审项 | v1.2 处理 | 状态 | 验证位置 |
|---|---|---|---|
| P0-1 排期与论文冲突 | 按 14 周实施验收 + 2 周论文答辩重排；第 9 周起论文进入 Gate。 | 已解决（计划） | 第 8、9、10 章 |
| P0-2 前端无归属 | 决定复用 `mall-web`，按领域安排联调并列 FE-01~06。 | 已解决（计划）；实现进行中 | 第 7.3、8 章 |
| P0-3 OQ 与成本 | OQ-01/OQ-02 设负责人/Day 05；增加 100 次探针、100 元/月暂定上限和配额降级。 | 已解决（管理机制）；数值待 Day 05 确认 | 第 2.1、8、10 章 |
| P0-4 降级不可验收 | 增加七类依赖降级矩阵。 | 已解决（契约） | 第 5.4 节 |
| P0-5 幂等与并发不明确 | 决定 request hash、409、持久介质、支付/取消竞态、ES external_gte、库存锁序。 | 已解决；目标 DDL 已补字段 | DB-09、第 5.2 节 |
| P0-6 实验偏薄 | 黄金集固定 80 条、20% 复核、三类实验各一天、指标绑定数据源。 | 已解决（协议） | 第 7.4、8 章 |
| P1-1/P1-2 兼容与 MySQL 特性 | Day 06/09 增加最小启动和逐特性 SQL 实测。 | 已解决（计划） | 第 8 章 |
| P1-3 身份升级 | 定义游客会话绑定与 P1 购物车合并边界。 | 已解决（规则） | 第 5.3 节 |
| P1-4/P1-5 管理员与仓库并发边界 | 锁定稳定角色行；定义转仓和跨仓可见性。 | 已解决（规则） | 第 5.2、5.3 节 |
| P1-6 数据治理 | 增加脱敏字段、日志/会话/trace/审计保留期。 | 已解决（规范） | 第 5.6、8 章 |
| P1-7 MCP 错误契约 | 定义 404/403/422/503/504 与 SSE 降级。 | 已解决（契约） | 第 5.5 节 |
| P1-8 测试过晚 | 安全、并发、降级、性能测试移到对应模块和第 13 周，最后只做系统回归。 | 已解决（计划） | 第 8 章 |

评审结论从“B+，排期不可执行”调整为“**关键规划缺陷已闭环，可在 OQ-01/OQ-02 和 G1 通过后执行**”。文档层关闭不等于代码已实现；所有“待实施”项必须以测试、迁移、API、Vue 和 trace 证据转为 Verified。
