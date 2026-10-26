# FAILED 商品媒体的显式单对象恢复

新增 `FailedProductMediaRecoveryService.recover(fileId, expectedCreatorId, expectedObjectKey)`、领域存储端口和JDBC实现。它是内部应用调用，不提供HTTP、鉴权、队列、扫描或定时删除；调用方须独立取得授权，并提供可信的精确文件身份。expectedCreatorId是元数据创建人栅栏，不代表系统已验证当前操作者，也不是普通商品运营资源owner模型。

## 资格与动作

- 文件ID/创建人正数，对象键须匹配product-media/四位年/有效月/规范小写UUID及png/jpg/jpeg/webp/pdf/mp4扩展名；不接任意路径或签名参数。
- 数据库按ID、创建人、配置桶和PRODUCT_MEDIA锁定记录，并再次核对完整键。只处理FAILED且未软删、创建年龄至少300秒的文件；ACTIVE/UPLOADING等不删除。匹配DELETED且有deleted_at时返回ALREADY_MARKED_DELETED，不再次调用存储。
- 查询所有当前schema中的七类file_id引用（头像、品牌logo、商品媒体、售后附件、评价媒体、知识版本、维护任务结果），以及订单行对象键快照；任一存在即拒绝。已软删业务的残留引用也保守阻断。正向真实引用夹具本轮只覆盖头像，其余SQL已实际执行但未逐类型构造正向业务。
- 行锁保持到外部DELETE与条件FAILED→DELETED、deleted_at写入结束；成功才返回DELETED。仅一次存储尝试，失败保留FAILED供明确重试，不在请求里无限循环。事务timeout10秒，网络使用独立MinIO配置超时；事务超时不等于硬取消外部请求。

资格失败STATE_CONFLICT/ERR-006，创建人/桶/业务范围缺失RESOURCE_NOT_FOUND/ERR-005，存储不可用DEPENDENCY_UNAVAILABLE/ERR-009。内部结果不是HTTP验收。

## 实际失败与重试

真实API生成一个ACTIVE基准和一个失败新对象。激活触发器延迟后拒绝，同时暂停MinIO让原即时补偿失败，恢复后实际GET确认孤儿仍在。新恢复调用在暂停存储下失败，元数据保持FAILED；存储恢复后，错创建人/键/桶/业务、ACTIVE、创建年龄不足和头像引用均拒绝，原对象字节保持。

再用隔离SQL触发器拒绝DELETED写入：真实对象先删除成功、SQL事务回滚，记录保持FAILED且HEAD NoSuchKey。关故障后重试，对不存在键DELETE幂等成功并标DELETED；再次调用只返回ALREADY_MARKED_DELETED。最终1ACTIVE/1DELETED/0FAILED、1个基准对象。

首轮9新增单测＋5模块检查、1集成通过。3次应用HTTP只负责登录/基准上传/制造失败（200/201/500），恢复是11次内部调用；另4成功存储GET与1缺失HEAD。PUT前观察器可能额外探测，不能将成功GET数当存储总流量。

## 输入与限制

证据evidence/failed-media-recovery-{http,summary,build-inputs,manifest,freshness}-20261026.json。904普通输入独立快照，903声明Java/迁移/POM及3证据一次HASHES_MATCH；5自有文件及默认YAML匹配。不是全量/持续根/系统Gate，未改变发布迁移或其他聊天源码。

五分钟检查的是创建年龄，不是FAILED后静置时间；测试通过修改合成created_at为六分钟前取得资格，没有等待真实五分钟。不能由此保证任意晚到PUT不会重新产生对象；ALREADY_MARKED_DELETED只报告元数据，不重探测迟到对象。SQL与存储没有分布式事务，提交响应可能未知，调用方应按记录事实重试。

未覆盖未知/新增schema引用、无创建人记录、所有codec/内容安全、晚到写入对账、多进程死亡、多实例调度、授权HTTP入口或容量。下一项先按计划核对实际管理/任务重试调用路径与权限范围，再选择独立闭环；不得自动扫描或扩大到其他桶/业务文件。
