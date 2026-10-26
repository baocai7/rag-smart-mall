# 本人FAILED商品媒体只读发现

已启用GET /api/v1/admin/files/product-media/failed。方法catalog:manage门禁，并直接核对当前数据库ACTIVE账户/角色及catalog权限；只列本人创建、配置桶、PRODUCT_MEDIA、FAILED且未软删的元数据。恢复POST的旧许可未被扩大使用；用户就此具体GET补丁回复“帮我决定，要安全，不改动整体的核心逻辑就行”，据此只加入精确GET authenticated两行，保留方法/当前数据库/创建人门禁及原有核心逻辑。

## 查询与响应

只接单值page/size，默认1/10，上限200/50。未知范围、重复、空值、零/负/前导零/小数/越界均400。不允许creator/user/owner/bucket/status/role等客户端范围。权限、total、items处于同一REPEATABLE_READ只读事务；按created_at DESC,id DESC稳定分页，数据库错误保留503，不返回伪造空成功。

200、Cache-Control:no-store。data为page/size/total/items，item仅fileId/status/createdAt/sizeBytes/contentType。无原始文件名、创建人、桶、对象键、hash、签名URL或原文；未知MIME统一application/octet-stream。列表不访问MinIO，可以在对象存储故障时提供数据库元数据。

FAILED仅陈述元数据状态；列表不探测对象存在、不查询引用或承诺可恢复。近期、被引用或键不合格文件仍可能列出，POST恢复继续当前事实校验。没有定时/扫描/批量删除或前端改动。

## HTTP闭环验证

使用真实登录与上传、激活SQL拒绝及MinIO暂停生成新孤儿；故障协调只看桶内对象计数，文件ID从新GET的第一页获取，随后经已验confirmed恢复POST清理。隔离SQL只为外人/状态/桶/业务/同时间分页/MIME负例准备元数据；这些夹具无存储对象、不把它们当真实上传证明。

实际OwnedFailedMediaDiscoveryHttpIT覆盖只读列表在MinIO暂停时200、归属隔离/字段白名单/稳定分页、非法query400、暖缓存下数据库撤权403、数据库不可用503，以及真实发现ID→近期409→合成创建年龄资格→存储503→恢复成功→列表移除。年龄通过时间夹具，不代表真实等待或FAILED后静置。首轮32定向已通过；随后新1IT首轮通过，27应用HTTP（含3登录与实际上传/失败），另2成功存储GET/1缺失HEAD分列。操作ID来自新GET页首，不通过SQL定位；SQL仅8条过滤/分页元数据夹具与故障/时间资格。恢复后本人可见FAILED由3变2，外人失败夹具未变、ACTIVE基准字节保留。MinIO暂停时只读列表200，当前DB撤权403/满池503、输入400均实际覆盖。


## 完成证据与范围

HTTP最终16:56:30结束，IT24.290秒/Maven28.859秒，32项单测未重复。证据evidence/owned-media-discovery-journey-{http,summary,build-inputs,manifest,freshness}-20261026.json；911输入/910声明及4证据一次HASHES_MATCH，8本轮文件及默认YAML匹配。此前owned-media-discovery-unit阶段的待批准状态与原hash完整保留，是历史阶段而非当前阻塞。

首次真实上传失败→HTTP发现ID→明确确认恢复的后端核心链已有合成证据；未验证前端、完整恢复资格读取、自动/批量清理、迟到写入对账、并发容量/多实例、正式数据/provider或全角色系统Gate。列表元数据样本不是每种格式/后台UI验收。没有默认扩大扫描/删除范围。
