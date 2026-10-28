# B05 商品实时索引版本对账（2026-10-28）

GET /api/v1/admin/catalog/products/{productId}/index-diagnostic，200返回ApiResponse<ProductIndexDiagnostic>、JSON/no-store。productId必须规范正signed-long十进制，无前导零、符号、空白、溢出；不接受任何query或客户端namespace/代际。当前数据库ACTIVE用户、ACTIVE商品运营或平台管理员角色，并同时拥有来自ACTIVE角色的catalog:manage/index-job:manage；JWT/缓存grant之外仍查库，读取后再授权。此入口不给运营maintenance权限。

| 字段 | 含义 |
|---|---|
| productId / productStatus / deleted / expectedSearchable | 当前SQL商品事实与生产catalog可索引资格 |
| businessVersion | SQL业务版本，十进制字符串 |
| confirmedProjectionVersion | SQL search_version确认值，十进制字符串，绝非实时ES读数 |
| activeGeneration / routingRevision | 当前持久路由；无路由时回落配置代，仍须实际读alias一致 |
| physicalIndex / indexUuid | 服务端派生的当前读物理名与此次观察UUID |
| documentPresent | 实时GET是否发现文档 |
| esSourceVersion / esExternalVersion / esDocumentStatus | 实际源version、ES _version及ON_SALE/OFF_SALE；缺失/无效可为空并被省略 |
| comparison | 下表有限结果，不等同完整索引健康 |
| lastIncrementalSuccessAt | 此商品成功PRODUCT_UPSERT/PRODUCT_DELETE任务finished_at最大值，跨代历史，UTC；可省略 |
| observedAt | 本次观察结束UTC时间，不是ES最后写入时间 |

| comparison | 判定 |
|---|---|
| MISSING_DOCUMENT | 当前SQL可索引，但实际读代无文档 |
| ABSENT_NOT_INDEXABLE | 当前SQL不可索引且无文档，不伪报版本一致 |
| INVALID_DOCUMENT | 已有文档的身份/版本类型/边界/状态等元数据不合法，不返回原始异常字段 |
| VERSION_CONFLICT | 合法元数据但ES external不等于sourceVersion+1 |
| ES_BEHIND / ES_AHEAD | 版本编码正确，实际source版本低于/高于SQL业务版本 |
| STATE_MISMATCH | 版本相同，但SQL资格与ON_SALE/OFF_SALE不符 |
| VERSION_MATCH | 源/外部版本编码及SQL业务版本/可索引状态相符；包括正确OFF_SALE墓碑 |

例如SQL业务4、SQL确认2、ES源4/外部5时为VERSION_MATCH，同时保留确认2供运营识别SQL确认滞后。SQL search_version初始0也不等于曾成功写入版本0的证据。原商品详情esVersion维持旧SQL语义，消费者应改用此独立观察而非偷换旧字段。

SQL短只读RR事务读取当前授权、商品/完整catalog资格、路由与增量成功历史；事务外校验单一ON_SALE过滤、非write、无routing的真实读alias，读取确切index UUID后，只GET productId/version/status且realtime=true，随后再验元数据/alias、另开SQL短事务复核整个快照。配置代1但持久路由/实际读代3时读3。每次只诊断一个商品，不扫全部目录、不创索引/切alias/改版本、不调用模型或唤醒worker。历史查询使用既有(product_id,status)索引限制在该商品，仍可能遍历它的成功历史；5s事务上限不是生产容量证明。

401无JWT；403当前用户/角色/双grant不符；400规范ID/query错误；404为SQL商品不存在；409为商品/route/实际alias/UUID在观察期间不符；503为SQL/ES依赖、关闭/缺失读索引或不合法alias配置。文档缺失是成功的诊断结果，ES错误不映射成缺失，不以SQL模糊搜索回退。响应不含完整商品正文、embedding、凭证或上游异常正文。

最后成功增量时间不是当前读代最后同步时间，不包含独立全量/单品代际发布。任务失败详情/重试继续使用index-jobs；代际构建/发布使用index-rebuilds。VERSION_MATCH只证明版本/状态元数据相符，不能证明相同版本完整正文/向量未被篡改、搜索已refresh、模型语义或正式质量。

ES读和两次SQL快照不是分布式原子观察，最后读后可能继续变化；不防御任意手工ABA。16次元数据端口读取断言在SQL事务外，端口数不冒充全部ES HTTP请求数。测试数据为明确最小元数据故障夹具，不把它称为合格搜索商品文档。

最终同一命令979应用单测/178类及14相关IT/7类全部通过；新增36unit/4类、1HTTP IT/28应用HTTP（含3登录、1OpenAPI）。36定向与首轮失败1IT不累加，之前67IT属于前一阶段、当前未全数重跑。1315个Java/SQL/build输入执行前后无漂移，13本轮源码/9份证据由独立校验器HASHES_MATCH绑定；V1–V20未改，YAML/seed仅归档时另记hash。

真实HTTP28含3登录/1OpenAPI，运营与管理员成功、双grant错误角色403、暖JWT权限撤销403、ES读后角色撤销403、商品/alias/路由变化409、精确隔离v3关闭503/重开恢复、墓碑/缺失/外部编码/落后/超前/状态异常均覆盖。outbox/维护意图/审计新增0，SQL确认未推进。首轮缺测试springdoc开关失败单独保留，最终成功不覆盖旧证据。

证据product-index-diagnostic-*20261028分别保存新HTTP、失败轮、既有修复各阶段/完整重建/创建回归、最终JUnit清单与输入hash；不归档XML环境、JWT、密码、签名URL和原始日志正文。系统Gate均NOT_EVALUATED，UI/运营单品修复执行/正式资料和质量容量验收待。
