# 商品创建、媒体与公开访问HTTP整链

新增ProductMediaJourneyHttpIT将既有商品/文件接口串成可复用的实际HTTP流程，补充此前MockMvc上传/预置商品媒体的证据范围。初始只预置合成员工/消费者角色、一个空叶分类和隔离MinIO空桶；商品、媒体文件、主图关联、SKU和状态变更均经实际接口生成。

## 链路与边界

1. 真实登录后POST admin/products创建DRAFT，重复productNo拒绝；无认证和消费者创建拒绝。
2. 使用Java ImageIO生成1像素PNG，通过真实multipart上传。无权、扩展名/MIME不符和坏签名拒绝；MinIO暂停时503并记录FAILED元数据，恢复后上传ACTIVE，SHA-256与长度核验。
3. ACTIVE但未绑定的文件不提供管理预览。关联到草稿主图后管理链接307/no-store，消费者仍拒绝；跟随合成本地签名URL读回PNG真实字节。草稿及审核态的公开文件链接404。
4. HTTP创建有效SKU、提交审核、发布；过期商品版本和重复关联拒绝，公开详情使用真实媒体链接及SKU价格。
5. OFF_SALE后公开商品详情与新公开文件链接404，管理预览按权限保留。先前已签出的URL在原有效期内仍可能读取；测试明确记录该事实，不把应用层禁止新签名说成存储URL即时撤销。

现有签名有效期为5分钟；本专项不等待过期，也不验收即时撤销。私有对象未因下架物理删除。没有执行DELETE接口、清理既有数据或修改生产实现。

## 受控副作用

真实上传服务会创建并finally删除本次上传暂存文件，激活异常时可能补偿删除本次新对象；运行时批准覆盖这些具体合成范围及Testcontainers自动清理。本专项不使用旧集成测试的数据库DELETE清场方法。

仅操作隔离MySQL/Redis/MinIO；主要镜像禁拉取、模型URL/key为空、ES探测和索引worker关闭。状态变更生成Outbox但不执行索引，不调用真实provider。实际签名URL及Bearer不写入证据，读取签名链接前校验本机MinIO主机和随机端口，也不转发应用Bearer。

## 验证证据

事实、实际数量及源码绑定以evidence/product-media-journey-{http,summary,build-inputs,manifest,freshness}-20261025.json为准。上传失败路径单测和模块边界仅作相关回归，不能替代真实HTTP链。

当前应用main普通源码在独立快照中构建，不争用另一后端聊天target、不修改其导购/安全/知识/审计文件。最终状态为OFF_SALE，保留一份ACTIVE、一份FAILED文件元数据、一份对象和主图关联、SKU及3条状态Outbox；不是正式索引发布/检索验收。

完整文件类型、容量、并发上传、真实多实例暂存文件回收、正式provider/索引数据、UI及系统P0继续独立验收。不能把本PNG正常链宣称全部商品/文件流程完成。
