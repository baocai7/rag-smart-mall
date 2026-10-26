# 商品媒体激活失败的真实对象补偿

既有 `POST /api/v1/admin/files/product-media` 依次独立事务创建UPLOADING元数据、写存储、独立事务激活。激活异常时生产代码删除本次新对象，再尝试标FAILED，并返回原异常；重新上传产生新ID/对象键，不复活失败行。

本轮新增 `ProductMediaCompensationHttpIT`，生产代码/配置无改，补真实存储证据。

## 故障与结果

隔离MySQL控制表和BEFORE UPDATE触发器仅限定合成创建人946001、PRODUCT_MEDIA、activation-failure.png、转ACTIVE且控制位启用。延迟4秒后SQLSTATE45000拒绝激活；容器单独启用log-bin-trust-function-creators，控制位开关恢复，无手工DROP。

先成功上传基准对象，再异步故障上传。在延迟窗口实际查询已提交的UPLOADING元数据，从生产PUT对象GET全部69字节并核验SHA。激活失败后应用返回脱敏500/ERR-017，无SQL/触发器消息；实际HEAD为NoSuchKey，元数据FAILED且未软删，对象键与失败前一致；长度/hash在失败前已核验。基准成功对象字节不变。

关闭故障后同原名上传201，新ID/键与失败对象不同，旧FAILED行保持失败。最终2ACTIVE/1FAILED/0UPLOADING、2对象，商品/消息/索引任务0。这里的500来自人工SQL拒绝，不是数据库断连、503或提交结果不确定的证据。

## 验证强度

首轮新1IT通过，4应用HTTP：登录200、基准201、受控失败500、恢复201。另4成功MinIO GET、1缺失HEAD分列，内部递归列表3次；观察器在PUT前可能额外产生未记录的NoSuchKey探测，成功GET数不是存储总网络请求数。旧mock单测/模块检查未重复跑，历史结果不累计。

证据：evidence/product-media-compensation-{http,summary,build-inputs,manifest,freshness}-20261026.json。897普通输入独立快照，896声明Java/迁移/POM与3证据一次HASHES_MATCH，新IT及默认YAML匹配；YAML独立绑定build-inputs。不使用共享target/env/认证/前端，hash一致不能代表全量、持续根或系统P0。

本轮证明补偿成功，不证明删除失败重试/孤儿对账、进程死亡、提交结果不确定、多实例或容量。现有compensateObject删除异常仅记录脱敏日志；实际失败与恢复机制应按计划另核实并选择有界实施，不能由成功删除推断完成。
