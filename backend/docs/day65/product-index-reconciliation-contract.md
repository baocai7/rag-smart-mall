# B05 原UUID缺失与替换的人工核对（2026-10-28）

本动作对已有清理意图作只观察的历史结论，不接受任意物理索引或新增删除授权。要求JWT maintenance:manage及当前数据库ACTIVE平台管理员；所有成功响应JSON/no-store。清理执行开关、模型端点和后台worker不影响该动作。

| 接口 | 成功 | 契约 |
|---|---:|---|
| GET /api/v1/admin/catalog/index-cleanups/{taskId}/reconciliation-preview | 200 | 无query，规范正Long taskId，读取此namespace任务与确切物理名元数据 |
| POST /api/v1/admin/catalog/index-cleanups/{taskId}/reconcile | 200 | 唯一五字段physicalIndex、indexUuid、observedIndexUuid、observationFingerprint、confirmation=CONFIRM_ORIGINAL_ABSENT |

physicalIndex/indexUuid必须是任务原对象；observedIndexUuid是当前观测UUID或显式JSON null，键不可省略，即使全局响应序列化把预览里的空值省略。字符串边界/规范字符与64位小写hex指纹必检。重复/未知/缺失字段、尾随JSON、非字符串UUID/指纹、额外query或DELETE_INDEX均400；只支持一个任务的一个原UUID，无通配/客户端namespace/actor字段。

预览含taskId、physicalIndex、indexUuid（原）、taskStatus、indexPresent、observedIndexUuid（可省略）、currentIndexHasAliases、observation、canReconcile、observationFingerprint与UTC observedAt。observation为INDEX_ABSENT、UUID_REPLACED或ORIGINAL_PRESENT。只有REVIEW_REQUIRED/CANCELLED且原UUID已不存在时canReconcile=true；替换后的新对象即使带alias也可记录原对象已消失，但新对象被保留。closed原索引仍存在，不能确认缺失。任务指纹绑定状态、原授权人、原UUID、计数与元数据观察，时间不入指纹。

确认在SQL事务外重读两次相同ES元数据，并核对新指纹/当前观测UUID。SQL短事务再次读当前权限并锁任务、核对整个原快照；被重新批准/领取/改变的旧观察409。成功写COMPLETED/ABSENT_CONFIRMED并清故障/租约、写终态时间；计数、原requester和authorizedBy不变。实际核对人记录在PRODUCT_INDEX_CLEANUP_RECONCILED审计actor，after_json包含scope=ORIGINAL_UUID、reason、observedIndexUuid、confirmationHash和原累计许可数。审计失败与完成一起回滚。

同一确认在COMPLETED时先检查持久审计证明，当前授权仍必需；完全相同证明自然返回原任务、不增加审计、不再访问ES。不同证明或先前由worker完成且无人工证明的任务409。并发同证明确认在任务锁后同样自然重放；不把新的观察证明当作新的删除批准。

401为缺失JWT，403为无当前授权，404为此namespace任务不存在，409为原对象仍存在/观察变化/任务状态或证明冲突，503为元数据或SQL依赖不可用。此入口不重置删除窗口、不唤醒worker、不新增许可、不调用删除端口/模型；删除执行关闭时同样可用。原删除/取消/重批接口继续按7.27处理。

ES元数据观察和SQL提交之间没有跨系统原子性；两次读不防御最后读取后的重建、手动ABA或另一进程任意迟到的旧DELETE。结论只限原UUID历史观察，不保证永久物理名缺失，也不授权删除替换对象。普通worker从DELETING恢复缺失与这里的人工证明是不同审计动作。

最终同一命令943应用单测/174类、67IT/14类全部通过，新增12unit、8内部核对IT和1关闭执行开关的HTTP IT，另扩展既有修复HTTP20请求；定向21/33unit、20内部IT与2HTTP IT不累加。1303个声明Java/SQL/build输入执行前后无漂移，14本轮源码和13份证据经独立校验器HASHES_MATCH绑定，V1–V20均未改；YAML/seed仅另记归档时hash。

实际HTTP主链新增20请求、两结论/两审计、额外删除端口0/模型0；独立关闭执行开关场景4HTTP含登录、1审计、executor/scheduler bean为0。主链旧UUID7/8为明确的legacy夹具，不证明历史存在；内部8个新增真实MySQL/ES场景另验实际原UUID删后替换/关闭与竞态。原13删除IT和主链之前的修复53、预览19、删除32分别归档，事实按阶段解释。

证据product-index-reconciliation-*20261028包含21执行IT、20/4HTTP、原专项回归、汇总和输入清单；不归档XML环境、JWT、密码、签名URL或原始日志正文。系统Gate均NOT_EVALUATED，正式保留策略/运营授权/UI/正式资料与质量容量验收待。
