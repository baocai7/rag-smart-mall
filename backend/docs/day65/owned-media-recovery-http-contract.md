# 本人失败媒体恢复 HTTP

`POST /api/v1/admin/files/{fileId}/recovery`，Content-Type application/json，唯一请求体为`{"confirmed":true}`，不接受查询参数。fileId须规范正整数且在signed long范围；未知字段、重复JSON键、尾随JSON、false/string/number/null/array等均400，原始body最多128字符。该字符检查不等于网络请求体容量防护。

## 授权与归属

安全链仅新增此POST的authenticated匹配，另有方法catalog:manage门禁；共享两行变更由用户明确批准，原有修改全部保留。OwnedFailedMediaRecoveryService只取CurrentPrincipal的userId，并再次直接查询当前ACTIVE未删用户、ACTIVE角色和catalog:manage权限，缓存/JWT声明不能替代此数据库门禁。

只查当前操作者自己创建、配置桶、PRODUCT_MEDIA的记录，对象键完全由服务器取回。客户端不能指定creator/bucket/key/角色，也不赋予管理员跨创建人清理。另一上传者和未知文件404，无权限403。READ_COMMITTED事务从权限读取贯穿既有恢复内核，使锁定文件后的引用检查不沿用权限查询的旧RR快照；不承诺把任意并发撤权与外部DELETE全程串行化。

既有恢复内核继续验证精确生成键、FAILED未软删、创建年龄≥300秒、已知引用，持行锁DELETE后标DELETED。ACTIVE/近期等409，依赖不可用503。符合已软删状态时ALREADY_MARKED_DELETED只报告元数据，不重新探测迟到对象。SQL与存储无分布式事务。

## 响应

成功200、Cache-Control:no-store，data仅fileId/recoveryState（DELETED或ALREADY_MARKED_DELETED）。不返回创建人、对象键、桶、签名URL或文件原文。存储失败保持FAILED；真实DELETE后元数据更新失败也可保持FAILED并在下一次明确请求中重试。每个请求一次存储调用，没有自动重试/扫描/调度。

## 当前证据

初轮24项定向检查（新增10、旧恢复9、模块5）通过；明确wrapper READ_COMMITTED后仅重跑其6项通过，属于同6个用例，不计新增或30总用例。最终OwnedFailedMediaRecoveryHttpIT首轮1/1、23应用HTTP（含3登录、基准上传和制造孤儿）、3成功存储GET及1缺失HEAD分列。单测是解析/应用边界，实际HTTP才验证安全链/方法权限/SQL/存储。

实际覆盖匿名401、消费者403、另一运营404、未知ID404、严格请求400、ACTIVE/近期409；原即时补偿因MinIO暂停留下真实孤儿，新HTTP暂停存储503、数据库满池503；暖缓存仍有catalog权限时，隔离permission_code临时改名使同JWT返回403，恢复后可用。该夹具不是生产权限管理API或所有缓存即时撤权承诺。真实删除后SQL拒绝500，恢复重试DELETED、再次ALREADY，ACTIVE基准字节不变，最终1ACTIVE/1DELETED/1对象。

证据evidence/owned-media-recovery-{http,summary,build-inputs,manifest,freshness}-20261026.json；908普通输入/907声明源码及3证据一次HASHES_MATCH，8自有文件（安全文件仅两行获准）/默认YAML匹配，不是全量/持续根/系统验收。

## 未闭环范围

尚无FAILED文件发现列表，测试通过JDBC取得失败ID；本接口不代表完整后台寻找/操作流程或前端接入。创建年龄由六分钟前的合成时间夹具取得，不是FAILED后静置/真实等待，晚到PUT对账、多实例/容量/内容安全及系统Gate仍待。下一项先按接口计划核对本人失败文件有界发现与资格读取，新增GET若涉及共享路由需具体批准，不借用现有POST绕开授权。
