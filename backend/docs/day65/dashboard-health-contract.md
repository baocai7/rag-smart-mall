# B01 工作台健康摘要契约

`GET /api/v1/admin/dashboard?view=health`通过现有已认证工作台入口提供独立健康投影。只有数据库中的`PLATFORM_ADMIN`角色且具备`health:read`权限可读；角色声明不取自JWT自报高权限字段。无认证401，缺任一角色/权限403。成功200且`Cache-Control: no-store`。不带view参数时继续返回原计数投影。

健康投影与计数互不隐式调用。健康查询复用`AdminHealthSnapshotPort.snapshot()`与生产Actuator适配器，不调用`taskSnapshot()`、不读取任务明细或业务正文，不创建额外模型探针。此查询可能执行已配置的基础设施健康检查，受现有客户端探测超时约束；没有验收高并发健康探测容量或缓存策略。

## 响应

data包含：

- `checkedAt`：本次投影的UTC时间；没有把旧计数或缓存命中时间当作实际探测时间。
- `status`：基础设施与应用聚合状态，限定为UP/DOWN/OUT_OF_SERVICE/UNKNOWN/UNAVAILABLE。
- `applicationStatus`：Actuator整体状态的白名单映射。整体DOWN不能被部分组件UP覆盖。
- `infrastructure`：固定四个key：database、redis、search、objectStorage，分别取db、redis、elasticsearch、minio探测状态。仅允许UP/DOWN/OUT_OF_SERVICE/UNKNOWN；缺失、关闭或未知上游状态显示UNKNOWN，不补UP。
- `models`：固定chat、embedding两个key，每项只有`configuration`（CONFIGURED/NOT_CONFIGURED/UNKNOWN）与`probeStatus=NOT_PROBED`。不返回模型名称、维度、URL、凭据或provider错误正文。
- `degraded`：基础设施整体不是UP，或任一模型配置未确认为CONFIGURED时为true。即使为false，也不能据此推断模型调用或语义质量通过。
- `errorCode`：健康端口抛运行时异常或返回null时为ERR-009，此时整体和基础设施均UNAVAILABLE、模型配置UNKNOWN，返回200以供工作台局部降级；异常正文不外传。角色/权限依赖自身故障仍由既有认证链返回503，不伪装局部成功。

状态优先级为DOWN、OUT_OF_SERVICE、UNKNOWN、UP，整体应用状态参与相同判定。基础设施全部UP且应用UP才得到UP；其他未列出的组件不会泄露名称或明细，但其故障可反映在applicationStatus中。CONFIGURED仅说明配置存在；NOT_PROBED明确没有验证模型运行可用性。

## 验证范围

`DashboardHealthServiceTests`覆盖角色/权限双门禁、白名单脱敏、缺探测项UNKNOWN、聚合故障优先级、端口异常/null和模型配置与运行健康分离。既有DashboardServiceTests、ActuatorAdminHealthSnapshotAdapterTests及ModuleBoundaryTests为定向回归。

`DashboardHealthHttpIT`通过真实回环HTTP、真实登录JWT、MySQL角色/权限、生产Actuator适配器及本轮隔离MySQL/Redis验证正常探测、Redis暂停及数据库池耗尽、恢复、伪高角色声明和权限有而角色不符的拒绝。ES/MinIO探测关闭，模型配置显式为空；该专项不验证这些依赖的实际可用性。

为避免与另一活跃聊天争用Maven输出，本轮只在`/private/tmp/backend-dashboard-health-20261024/workspace`的受控源码快照构建，复制普通Java、迁移、POM与默认application.yml及必要测试，不复制认证文件、env文件或共享target。完整构建输入hash另归档，测试结论绑定该快照；不宣称当前并行工作区的全量单测通过。

证据为`evidence/dashboard-health-{http,summary,build-inputs,manifest}-20261024.json`。原计数HTTP历史22次不重复累计；基础设施投影不等于B01完整页面、快捷入口/任务明细、模型正式provider、容量或系统P0验收。

## 2026-10-25 启用依赖专项补证

DashboardEnabledDependenciesHttpIT已补启用ES/MinIO实际探测：缺桶DOWN、ES red为OUT_OF_SERVICE、分别断连DOWN及恢复UP；最终1IT/16应用HTTP及6次ES夹具请求单列。15项定向检查不重复运行；首轮red状态测试预期错误保留，后仅修测试重跑IT。生产健康实现未修改，模型仍NOT_PROBED，空桶/空索引不代表上传/召回或provider验收。

见dashboard-enabled-health-contract.md及evidence/dashboard-enabled-health-{http,summary,build-inputs,manifest,freshness}-20261025.json。新结果仅绑定保留兼容性依赖快照，当前根并行导购编译阻塞和完整B01/P0仍未关闭。

2026-10-25查询契约补充：健康视图只接受单个view=health，重复/混合view、用户/仓库或其他参数400，在健康服务前拒绝；有效响应与权限保持。见dashboard-query-contract.md及dashboard-query-closeout清单。
