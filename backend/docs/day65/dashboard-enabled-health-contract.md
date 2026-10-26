# B01 启用ES/MinIO健康探测专项

本专项验证既有`GET /api/v1/admin/dashboard?view=health`在启用搜索与对象存储时的实际状态语义，补充dashboard-health-contract.md中此前只有关闭探测UNKNOWN的边界。没有新增业务接口或正式provider探针。

## 隔离场景

- 真实MySQL/Redis用于应用及RBAC，ES为本机缓存smart-mall-elasticsearch:8.15.3-ik，MinIO为缓存的RELEASE.2025-09-07T16-13-09Z。测试禁用主要容器镜像拉取及ES GeoIP下载，使用独立临时源码快照、合成用户/密钥和随机本地端口。
- MinIO启用但配置的合成桶不存在时，objectStorage和整体DOWN；测试夹具创建空桶后四项基础设施UP。探测本身只bucketExists，不创建桶或对象。
- ES临时关闭分片分配并创建一个空测试索引，实际集群健康为red时，search和整体OUT_OF_SERVICE，即使集群健康接口HTTP200也不冒充UP。恢复分配并等待green后重新UP。
- 分别暂停ES、MinIO容器，生产客户端超时/连接失败映射DOWN；finally恢复容器后再次探测UP。模型配置始终显式为空，configuration=NOT_CONFIGURED、probeStatus=NOT_PROBED，基础设施UP时degraded仍为true。
- 返回不携带端点、桶/索引名称、异常正文、合成凭据、模型名/维度或任务明细。无认证/非平台角色/伪高JWT声明拒绝，成功no-store。

夹具创建桶、索引及修改分配设置，均在已批准的隔离环境完成；无手工删除或对象上传。测试结束时空桶没有对象、空索引没有文档，预算Chat/Embedding使用0、聊天消息0。容器由Testcontainers按批准范围自动清理，不修改开发/生产数据库或正式ES/MinIO。

## 证据与限制

`DashboardEnabledDependenciesHttpIT`通过实际HTTP、登录/JWT、生产Actuator适配器及ES/MinIO客户端验证，不mock健康指示器。应用HTTP与直接ES夹具请求分开记录，后者不计为业务HTTP样本。测试超时为本地故障注入参数，不代表生产容量或端到端健康探测时延SLO。

本轮仍采用05:40已通过兼容性依赖快照。当前根目录并行导购历史投影编译阻塞未变，不能外推当前根编译、全量或系统Gate。没有修改生产健康、共享安全链、导购/知识/审计或前端源码。

实际用例、数量和输入hash归档在`evidence/dashboard-enabled-health-{http,summary,build-inputs,manifest,freshness}-20261025.json`。正式provider、正式索引数据/召回质量、文件上传、权限策略容量、前端接入与完整B01/G4/P0仍待独立验收。
