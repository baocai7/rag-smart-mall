# 后端工程搭建 Day 01 规范（最新基线）

> 制定日期：2026-09-17  
> 适用工程：`backend/smart-mall-app`、`backend/mall-ops-mcp`  
> 定位：本文定义“后端工程搭建的第 1 天”，在项目总计划的基线冻结通过后执行，对应总计划 Day 06 的工程搭建入口；不替代总计划 Day 01 的范围与文档冻结。  
> 执行边界：只建立可编译、可启动、可验证的工程底座，不开发登录、商品、订单、RAG、MCP 工具等业务功能，不输出或复制任何真实密钥。
> 执行状态（2026-09-17）：工程壳、IDE Java/Maven、四环境配置、包边界、默认拒绝安全、构建测试和双服务冒烟已经完成；数据库/中间件、Flyway 运行时、JWT/RBAC 和业务模块仍未接入。

## 一、环境清单表

状态说明：`[x]` 表示当前仓库或机器已经确认具备；`[ ]` 表示执行时必须补齐或复核；“待确认”不得用猜测值代替。

### 1.1 基础环境

| 状态 | 类型 | 组件 | 项目要求/版本基线 | 职责 | 当前事实与 Day 01 动作 |
|---|---|---|---|---|---|
| [x] | 编译/开发期 | JDK | Java 21，父 POM 强制 `[21,22)` | 编译、测试、运行 Spring Boot | IntelliJ Project SDK 已切换为 `ms-21`（Microsoft OpenJDK 21.0.12），Maven Importer/Runner 均使用项目 SDK；同时已用 IDEA JBR 21.0.9 完成命令行 `verify`。系统终端 Java 17 不影响 IDE 内构建 |
| [x] | 编译/开发期 | Maven | IntelliJ 捆绑 Maven 3.9.9 | 多模块构建、依赖治理、测试和打包 | 已用 IDE Maven + JBR 21 执行父工程 `validate`，三个模块 Enforcer 全通过；系统 PATH 无 `mvn` 不再视为阻断 |
| [x] | 编译/开发期 | Git | 当前 `main` | 版本基线、变更审查和回退 | 仓库尚无首次提交；先做敏感信息与 `.gitignore` 审查，再由负责人确认基线提交 |
| [x] | 编译/开发期 | Docker Engine | 当前检测 29.3.1 | 本地和演示环境容器运行 | 已安装；项目最低支持版本尚未冻结 |
| [x] | 编译/开发期 | Docker Compose | 当前检测 5.1.1 | 编排应用和基础设施 | 已安装；机器存在独立中间件容器，但仓库 Compose 仍只有两个应用服务，不能视为完整项目环境 |
| [x] | 运行时 | Spring Boot | 3.4.5 | 主应用与 MCP Server 运行底座 | 父 POM 已固定 |
| [x] | 运行时 | Spring AI | 1.0.0 | AI/MCP 适配框架 | BOM 已用于版本治理；MCP Server starter 已存在，主应用 Chat/Embedding starter 尚未选择 |
| [ ] | 运行时 | MySQL Server | 8.0.36 / InnoDB / `utf8mb4` | 交易、身份、配置和知识元数据事实源 | 已有停止的 `mysql:8.0` 容器和独立卷，端口 3306；精确补丁版、现有数据和账号用途未知，复用前必须实测并创建项目专用库/账号 |
| [ ] | 运行时 | Redis | 7.2 | 缓存、限流、短期状态、并发信号量 | 已有停止的 `redis:7.2-alpine` 容器和独立卷，端口 6379；主版本满足，仍需启动探活、确认补丁版和项目 key 前缀 |
| [ ] | 运行时 | Elasticsearch | 8.15.3 + 匹配版本 IK | 商品/知识全文与向量读模型 | 现有停止容器为 7.17.0，不兼容本项目基线；必须新建 8.15.3 容器和新数据卷，禁止把 `/Users/ahs/es-data` 直接挂给 ES 8 |
| [ ] | 运行时 | Kibana（可选） | 与 Elasticsearch 同版本 | 本地检索调试 | 现有 7.17.0 容器与目标 ES 8.15.3 不匹配；保留时必须同步升级，P0 运行不强依赖 Kibana |
| [ ] | 运行时 | MinIO | 版本待确认并固定 | 商品图片、知识原件和凭证对象 | Docker 中未发现 MinIO 容器；镜像、SDK 和桶初始化策略尚未确定 |
| [ ] | 运行时 | 外部 Chat API | OQ-01 待关闭 | RAG 生成与多轮导购 | Day 01 只保留配置接口，不要求真实 Key |
| [ ] | 运行时 | 外部 Embedding API | OQ-02 待关闭 | 商品与知识向量 | 模型和实际维度未确认，不得创建正式索引 |
| [ ] | 运行时 | Nginx | 版本待确认 | staging/prod TLS、静态资源和反向代理 | dev/test 非必需，staging/prod 部署前固定 |

当前容器均为 `exited`，因此“镜像/容器存在”只证明可以复用部分本地资产，不等于服务可用。IntelliJ 项目/Maven JDK 切换和 IDE Maven 3.9.9 验证已完成；后续顺序为：启动并核验 MySQL/Redis → 新建 ES 8.15.3 独立容器与数据卷 → 补 MinIO → 配置外部 API。IDE Maven 是 dev 的正式可用入口；Maven Wrapper 仅作为终端/CI 可复现性增强，不再作为 Day 01 阻断。

### 1.2 本机 Docker 资产判定

| 容器 | 当前镜像/端口 | 当前状态 | 是否直接复用 | 处理结论 |
|---|---|---|---|---|
| `mysql` | `mysql:8.0` / 3306 | 已停止，具名卷持久化 | 有条件 | 启动前确认数据用途；启动后执行 `SELECT VERSION()`，为本项目创建独立数据库和最小权限账号，不清理未知旧数据 |
| `my-redis` | `redis:7.2-alpine` / 6379 | 已停止，具名卷持久化 | 有条件 | 启动后执行健康与版本检查，使用项目 key 前缀；不得把历史缓存当业务事实 |
| `es` | `elasticsearch:7.17.0` / 9200、9300 | 已停止，绑定 `/Users/ahs/es-data` | 否 | 新建 ES 8.15.3 和新数据卷；ES 7 数据不能原地挂载给 ES 8 |
| `kibana` | `kibana:7.17.0` / 5601 | 已停止 | 否 | Kibana 可选；需要时创建与 ES 8.15.3 同版本的容器 |
| MinIO | 未发现 | 不存在 | 否 | 按项目 Compose 新增，版本待确认 |

不直接删除、覆盖或重建这些现有容器和数据卷。仓库 Compose 落地时应使用项目级服务名、网络和卷，避免与其他历史项目混用。

### 1.3 dev / test / staging / prod 差异

| 差异项 | dev | test | staging | prod |
|---|---|---|---|---|
| 数据源 | 本机 Compose 独立 MySQL；允许重建 | 每次测试独立 Testcontainers；测试结束销毁 | 独立数据库、账号、网络和卷；禁止连接 prod | 独立持久卷和最小权限账号；禁止使用 dev/test 数据 |
| Redis/ES/MinIO | 本机 Compose；可清空重建 | 独立容器或可控 Stub；测试互不共享 | 与 prod 同主版本、独立命名空间/桶/索引前缀 | 持久化、备份和访问策略明确；不得与 staging 共用 |
| Flyway | 对可丢弃库自动迁移；禁止扫描 V4 | 每个测试库从空库迁移并验证重复启动 | 作为发布步骤先迁移后启动；失败阻断发布 | 受控发布步骤；先备份/验证，已发布迁移不可修改 |
| 日志级别 | 项目包 `DEBUG`，框架 `INFO`，禁止敏感数据 | 默认 `WARN/INFO`，失败保留 traceId | `INFO`，结构化输出，禁止 SQL 参数和密钥 | `INFO/WARN`，结构化输出和脱敏，错误栈仅服务端可见 |
| 第三方密钥 | 本机未提交环境文件；可使用沙箱 Key | 不使用真实 Key，使用固定 Stub | 独立 staging Key，由部署环境注入 | 独立 prod/demo Key，由部署环境或秘密管理注入 |
| 功能开关 | P0 可开；P1/P2 默认关；允许开发者显式切换 | 测试按用例显式设置，默认全关 | 只开放已通过 Gate 的功能 | 仅开放批准功能；换货、MCP、P2 默认关闭 |
| OpenAPI/Actuator | OpenAPI 可用；Actuator 仅必要端点 | 供契约测试使用 | OpenAPI 受保护；健康端点最小暴露 | OpenAPI 默认关闭或仅内网；健康详情不公开 |
| 外部调用 | 短超时，可使用 Stub | 必须确定性 Stub，禁止依赖互联网稳定性 | 使用 staging 服务，独立限额和熔断配置 | 使用批准服务；超时、熔断、预算和降级全部生效 |
| 部署方式 | Compose + IDE/Maven 启动 | Maven 测试 + Testcontainers | 独立 Compose 项目/主机 + Nginx | 独立 Compose 项目/主机 + Nginx；不宣称基础设施高可用 |
| 演示/种子数据 | 允许显式加载 DB-08 dev seed | 使用最小固定 fixture | 使用脱敏的验收数据 | 默认禁止加载 dev/test seed |

隔离规则：四套环境必须使用不同的数据库、账号、Redis DB/实例、ES 索引前缀、MinIO 桶、网络、卷和外部 API Key。禁止通过修改同一份配置文件“切环境”，禁止 staging 与 prod 共用数据或密钥。

### 1.4 配置组织方式

| 配置文件/载体 | 内容范围 | 禁止内容 |
|---|---|---|
| `application.yml` | 应用名、序列化、统一超时默认值、非敏感公共配置 | 默认激活 prod、明文密码、环境专属地址 |
| `application-dev.yml` | 本地端口、dev 日志、Compose 服务地址、开发开关 | 真实 prod Key、生产账号 |
| `src/test/resources/application-test.yml` | 测试开关、Stub、Testcontainers 动态配置 | 固定共享数据库、真实外部 API |
| `application-staging.yml` | staging 非敏感差异、日志和功能开关默认值 | 明文密钥、prod 地址 |
| `application-prod.yml` | prod 安全默认值、最小端点暴露、日志策略 | 任何凭证明文和本地默认密码 |
| `deploy/env.example` | 环境变量名称、用途、是否必填，不提供值 | 可用密钥、口令、私钥和个人信息 |
| 部署环境/CI Secret | 数据库、Redis、MinIO、JWT、加密/HMAC、模型 API 凭据 | 写回仓库、打印到日志或 Actuator |

推荐把当前 `local` profile 统一改名为 `dev`，不长期保留两套同义 profile。基础配置不设置隐式生产默认值；dev 由开发启动配置或 Compose 显式选择，test 由测试注解/构建选择，staging/prod 必须由部署环境显式选择。所有自定义配置使用类型化配置对象，并按“能力是否启用”校验必填项；启用能力却缺少关键配置时应快速失败，关闭的外部能力不得强制要求真实密钥。

## 二、依赖分类表

依赖版本优先由 Spring Boot Parent、Spring AI BOM 或项目属性统一管理，业务模块不得各自写不同版本。BOM 属于“版本治理”，不是运行时依赖；Maven 插件也不得混入应用依赖。

### 2.1 运行时依赖

| 状态 | 能力 | 依赖/组件 | 版本策略 | 职责和边界 |
|---|---|---|---|---|
| [x] | Web | Spring MVC starter | Boot 3.4.5 管理 | REST 与 SSE；不引入全栈 WebFlux |
| [x] | 校验 | Validation starter | Boot 管理 | API 入参校验；不承载领域状态机 |
| [x] | 安全 | Security starter | Boot 管理 | 认证授权骨架；当前默认拒绝尚不是完整 JWT/RBAC |
| [x] | 健康 | Actuator | Boot 管理 | 健康、信息和指标；外部只暴露最小端点 |
| [x] | 持久化 | MyBatis-Plus starter 3.5.17 | runtime 与 codegen 同版，Java 21 构建和 dev 启动通过 | 简单 CRUD；复杂锁、条件更新和统计使用显式 SQL |
| [x] | JDBC | MySQL Connector/J 9.1.0 | 运行时与 codegen 已统一，由 Spring Boot 3.4.5 依赖管理基线确定 | 连接 MySQL 8.0.36；业务模块不单独漂移版本 |
| [x] | 迁移 | Flyway Core + MySQL | Boot 3.4.5 管理；MySQL 8.0.36 已执行 V1-V3 | 唯一建表/升级入口；禁止 `ddl-auto` 改表 |
| [x] | 缓存 | Spring Data Redis | Boot 管理；Redis 7.2.14 健康检查通过 | 缓存、限流、短期状态；丢失不得破坏业务事实 |
| [x] | 搜索 | Spring Data Elasticsearch | Boot 管理；ES 8.15.3 连接和健康检查通过 | mapping/索引仍须在 OQ-02 关闭后实现；MySQL 仍是事实源 |
| [x] | 对象存储 | MinIO Java SDK 8.5.17 | 与固定服务端镜像联合验证，私有桶健康检查通过 | 私有桶、对象元数据和预签名 URL |
| [ ] | AI | Spring AI Chat/Embedding starter | Spring AI 1.0.0 BOM；OQ-01/OQ-02 后选定 | 外部模型适配；模型名和维度不得写死在业务代码 |
| [x] | MCP Server | Spring AI MCP Server WebMVC starter | Spring AI 1.0.0 BOM | 仅存在于 `mall-ops-mcp`；P1 前不实现真实工具 |
| [x] | 容错 | Resilience4j Boot 3 starter 2.3.0 | Java 21 / Boot 3.4.5 构建通过；具体策略随适配器实现 | 外部 API/ES/MCP/MinIO 超时、熔断和隔离；非幂等写不自动重试 |
| [x] | API 文档 | springdoc-openapi 2.8.8 | Java 21 / Boot 3.4.5 构建通过；分组和 Schema 仍待契约 Gate | 生成契约；staging/prod 受保护或关闭 UI |

### 2.2 编译/开发期依赖

| 状态 | 依赖/工具 | 当前/目标版本 | 用途 | 约束 |
|---|---|---|---|---|
| [x] | Spring configuration processor | Boot 管理 | 配置元数据和 IDE 提示 | `optional`，不作为业务运行能力 |
| [x] | Spring Boot Test | Boot 管理 | JUnit 5、MockMvc、上下文测试 | 仅 test scope |
| [x] | Spring Security Test | Boot 管理 | 401/403 和方法权限测试 | 仅 test scope |
| [x] | ArchUnit JUnit 5 | 1.4.1 | 包边界和依赖方向测试 | 仅 test scope；规则需要补强 |
| [x] | Testcontainers | 1.20.6 BOM | MySQL 测试依赖已引入；真实容器集成用例仍待建立 | 仅 test scope；不使用 H2 替代 MySQL 行为 |
| [x] | MyBatis-Plus Generator | 3.5.17 | 独立 `backend-codegen` 生成 PO/Mapper/XML | 不进入应用运行包，不生成 Controller/Application Service |
| [x] | FreeMarker | 2.3.34 | codegen 模板 | 仅 codegen 模块 |
| [x] | Codegen MySQL Driver | 9.1.0 | 读取目标库元数据；与主应用 runtime 统一并通过实库验证 | 仅 codegen 模块；连接错误库必须失败 |

Day 01 不引入 Lombok 等非必要编译插件；优先使用 Java 21 record、构造器注入和明确类型。新增依赖必须写明责任、scope、版本来源、许可证/漏洞检查和可替代方案。

### 2.3 构建插件依赖

| 状态 | 插件/工具 | 当前版本策略 | 职责 | Day 01 验收 |
|---|---|---|---|---|
| [x] | Spring Boot Maven Plugin | Parent 管理 | 重打包和运行 Spring Boot 模块 | 两个应用模块均能识别主类和打包 |
| [x] | Maven Compiler Plugin | Parent 管理，`release=21` | Java 21 编译、参数名和告警 | effective POM 中 release 为 21 |
| [x] | Maven Enforcer Plugin | 3.5.0 | 强制 Java 21、Maven 3.9+、禁止 SNAPSHOT | 错误工具链必须明确失败 |
| [x] | Maven Surefire | Parent 管理，实测 3.5.3 | 单元测试 | `verify` 阶段执行 13 项测试 |
| [ ] | Maven Failsafe | 待配置并由父 POM统一 | Testcontainers 集成测试 | 集成测试和单元测试可分开执行/报告 |
| [ ] | JaCoCo Maven Plugin | 版本待确认 | 覆盖率报告和后续门禁 | Day 01 可登记，不以虚高覆盖率替代关键场景 |
| [ ] | 依赖漏洞扫描工具 | 工具和版本待确认 | 输出依赖风险报告 | 高危问题有结论，不允许静默忽略 |
| [x] | Exec Maven Plugin（codegen） | 3.5.0 | 仅运行独立生成器 | 不进入父工程默认业务构建生命周期 |

## 三、步骤清单

执行原则：上一步未通过验收，不进入下一步。每个勾选项都必须有文件、命令输出或测试结果作为证据，不能以“已经设计过”代替“当前可运行”。

### 3.1 初始化（09:00-10:00）

- [x] 项目总计划基线已冻结，Day 01 执行记录、迁移台账、阻断台账和追踪种子均已提交。
- [x] 复核 `.gitignore`、环境文件、私钥、API Key、数据库口令和构建产物；未发现提交中的真实密钥，`target/`、`.env` 和 `.idea/` 已忽略。
- [x] 在 IntelliJ 将 Project SDK 切换为 `ms-21`（Java 21.0.12），Maven Importer JDK 和 Maven Runner JRE 均使用项目 SDK；Corretto 8 不再参与本项目构建。
- [x] 使用 IntelliJ 捆绑 Maven 3.9.9 作为 dev 构建入口；已与 JBR 21 组合执行父工程 `validate` 并通过。
- [ ] 在 CI 或需要终端构建前，再决定是否加入 Maven Wrapper；系统 PATH 没有 `mvn` 不阻塞当前 IDE 开发。
- [x] 在引入 Flyway 前，将 `EXCHANGE` 迁移移到 `db/pending/BLOCKED_P1__allow_after_sale_exchange.sql`，不在默认扫描路径。
- [x] 确认父工程仅包含 `smart-mall-app` 和 `mall-ops-mcp` 两个运行模块；`backend-codegen` 保持开发工具隔离。

产出物：环境事实记录、工具版本记录、敏感信息检查记录、迁移发布状态表、Git 基线审批记录。

验收标准：IntelliJ Project SDK、Maven Importer 和 Runner 都显示 Java 21；Maven 3.9.9 + JBR 21 的 `validate` 通过；仓库无真实密钥；V4 不会被 Flyway 自动执行；模块边界没有歧义。任一项失败则 Day 01 状态为 `BLOCKED`。

### 3.2 依赖引入（10:00-11:15）

- [x] 在父 POM 统一 Spring AI、Java、ArchUnit 和 Enforcer 版本治理，子模块未重复声明公共版本。
- [x] 主应用已引入并验证持久化、迁移、Redis、ES、MinIO、容错和 OpenAPI 依赖；模型 Chat/Embedding starter 仍等待 OQ-01/OQ-02。
- [x] 测试依赖全部限制为 test scope，配置处理器保持 optional；数据库驱动为 runtime scope。
- [x] 保持 MCP starter 只在 `mall-ops-mcp`；主应用未提前引入 MCP Client。
- [x] 配置/复核 compiler、enforcer、surefire；failsafe、JaCoCo 和漏洞扫描仍登记为后续 Gate。
- [x] 已输出两个运行模块的 runtime dependency tree；Enforcer 确认无 SNAPSHOT，ES 客户端和服务端 8.15.3 已完成连接验证。

产出物：父/子 POM 变更清单、依赖分类记录、依赖树、effective POM、兼容性问题单。

验收标准：依赖收敛；无 SNAPSHOT；运行时、开发期和插件依赖没有混用；所有未确定版本仍明确标记“待确认”，不出现随手选版。

### 3.3 多环境配置（11:15-12:00）

- [x] 建立 `dev/test/staging/prod` 四套 profile，并删除同义 `local` profile。
- [x] 公共配置只放非敏感默认值；环境文件只放差异；密钥变量仅在 `deploy/env.example` 留空声明。
- [x] 为数据库、Redis、ES、MinIO、JWT、PII 加密/HMAC、Chat、Embedding 建立环境变量清单；启用时的类型化必填校验随对应适配器接入实现。
- [x] 配置功能开关默认值：P1/P2、换货和 MCP 默认关闭。
- [ ] 将 dev/test/staging/prod 的数据库、桶、索引前缀、网络和凭据完全隔离。
- [ ] 设置 Actuator、OpenAPI 和日志在四个环境中的不同暴露策略。

产出物：五个配置文件（一个公共、四个环境）、更新后的 `env.example`、配置项字典、环境差异表、密钥注入说明。

验收标准：仓库搜索不到真实密钥；未显式指定 staging/prod 时不会误连生产；关键配置缺失会启动失败；test 不访问真实外部 API。

### 3.4 目录结构（13:30-14:15）

- [x] 保留按业务域组织的模块化单体结构，没有改成全局 `controller/service/mapper` 巨型目录。
- [x] 每个业务域保持 `api/application/domain/infrastructure` 四层。
- [ ] API 层按 `consumer/admin/internal` 端口按需分包；没有获批开放接口时不创建空的 `open` 实现。
- [x] 将 Spring 配置、安全过滤器、异常 HTTP 映射和装配职责归入 `bootstrap`；shared 中不再包含 Spring/Web 适配类。
- [ ] 测试目录镜像生产模块，并把 architecture、integration、contract 测试分开。
- [x] 补强 ArchUnit：domain 不依赖外层/框架，API 不依赖 infrastructure，shared 不依赖业务域或 Spring/Servlet/数据 SDK。

产出物：目标目录、包职责说明、模块所有权表、ArchUnit 规则清单。

验收标准：任一类都能明确归属一个业务域和一层；没有 `common-utils` 杂物包；禁止依赖能被测试自动发现。

### 3.5 基础能力（14:15-16:30）

- [x] 复核现有 `ApiResponse`，补齐分页协议、错误码与 HTTP 状态映射；安全拒绝不返回 HTTP 200。
- [ ] 复核全局异常处理，覆盖参数错误、未认证、无权限、未找到、冲突、语义错误、限流、依赖失败和未知错误。
- [x] 复核 trace filter：接收合法 traceId 或生成新 ULID，贯穿响应头、错误响应和日志 MDC。
- [x] 保留 Security 默认拒绝策略；主应用和 MCP 均只公开最小健康端点，MCP `/sse` 在服务鉴权前保持拒绝。
- [x] 定义 `CurrentPrincipal` 与 `CurrentPrincipalProvider` 边界，不在 Day 01 实现伪造登录用户。
- [ ] 冻结 ID、UTC 时间、金额、分页和幂等键的公共抽象边界；业务状态枚举留在所属领域。
- [ ] 建立 OpenAPI 分组、公共响应/错误 Schema 和 API 版本前缀，但不编造未实现业务接口。
- [ ] 明确日志字段和脱敏规则，禁止记录密码、JWT、API Key、完整手机号、地址和模型原始敏感输入。

产出物：公共协议决策、错误码表、鉴权边界、trace/日志规范、基础能力测试清单。

验收标准：健康请求有 traceId；未知受保护路径仍返回标准 401/403；参数错误有字段详情；异常不暴露堆栈/SQL；domain 不依赖 HTTP 响应模型或 Spring Security。

### 3.6 冒烟验证（16:30-18:00）

- [x] 执行父工程 `clean verify`；Enforcer、Java 21 编译、13 个测试和 4 条 ArchUnit 规则全部通过。
- [x] 分别以 `dev` profile 启动主应用与 MCP Server；端口为 8080/8081，健康端点均返回 `200 UP`。
- [x] 验证主应用未知业务路径返回标准 `401/ERR-004`，MCP `/sse` 在未实现服务鉴权前返回 403。
- [x] dev 真实启动、test 上下文测试均通过，未隐式启用 staging/prod。
- [x] 检查 runtime dependency tree、最终 JAR 和日志；测试/codegen 依赖未作为主应用直接运行依赖，日志未发现密钥和 PII。
- [x] 记录 MySQL/Redis/ES/MinIO 未连通项；当前均未标记为完成。
- [x] 构建结果、测试 XML、启动日志摘要、健康响应、401/403 响应和未决问题已汇总到 Day 01 执行报告。

产出物：Day 01 冒烟报告、测试报告、依赖证据、阻断清单和下一日输入。

验收标准：主应用和 MCP 壳可在正确 profile 下启动；完整构建通过；健康、trace、401/403 和包边界符合规范；没有把未接通的数据库/中间件写成“已完成”。

Day 01 的 `PASS` 只表示工程底座可继续扩展。Flyway 空库、完整 Compose、Testcontainers、JWT/RBAC、数据库 CRUD、搜索、RAG 和 MCP 工具仍按各自 Gate 验收。

## 四、目录结构树

目标结构如下。目录按需求创建，禁止为了“看起来完整”生成大量空类；现有业务包骨架可保留并逐步补齐。

```text
backend/
├── pom.xml                              # 父工程、BOM、插件和版本治理
├── .mvn/ + mvnw                         # 推荐的固定 Maven 入口，版本待确认
├── smart-mall-app/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/example/smartmall/
│       │   │   ├── SmartMallApplication.java
│       │   │   ├── bootstrap/
│       │   │   │   ├── config/          # 配置装配与类型化配置
│       │   │   │   ├── web/             # 全局异常 HTTP 映射等 Web 适配
│       │   │   │   ├── security/        # Security Filter/EntryPoint/DeniedHandler
│       │   │   │   └── observability/   # HTTP trace filter、日志和健康装配
│       │   │   ├── shared/
│       │   │   │   ├── api/             # 统一返回、分页和外部协议基础结构
│       │   │   │   ├── error/           # 框架无关的错误码和基础异常
│       │   │   │   ├── security/        # CurrentPrincipal/权限端口，不放业务权限规则
│       │   │   │   ├── trace/           # traceId/MDC
│       │   │   │   ├── id/              # ID 生成接口
│       │   │   │   ├── time/            # Clock/UTC 边界
│       │   │   │   └── pagination/      # 公共分页协议
│       │   │   ├── auth/
│       │   │   ├── file/
│       │   │   ├── catalog/
│       │   │   ├── search/
│       │   │   ├── trade/
│       │   │   ├── fulfillment/
│       │   │   ├── knowledge/
│       │   │   ├── rag/
│       │   │   ├── mcp/
│       │   │   ├── support/
│       │   │   └── admin/
│       │   └── resources/
│       │       ├── application.yml
│       │       ├── application-dev.yml
│       │       ├── application-staging.yml
│       │       ├── application-prod.yml
│       │       ├── db/migration/         # 仅已批准自动执行的 Flyway 迁移
│       │       ├── db/pending/           # 方案性占位；不在 Flyway 扫描路径
│       │       ├── prompts/
│       │       └── elasticsearch/
│       └── test/
│           ├── java/.../
│           │   ├── architecture/
│           │   ├── integration/
│           │   └── contract/
│           └── resources/application-test.yml
├── mall-ops-mcp/                         # 独立、只读、P1 MCP Server
│   ├── pom.xml
│   └── src/main/... + src/test/...
├── backend-codegen/                      # 开发工具，不进入父工程运行模块
│   ├── pom.xml
│   └── src/main/...
└── deploy/
    ├── docker-compose.yml
    ├── env.example
    ├── nginx/
    ├── elasticsearch/
    ├── db-checks/
    └── seed/                             # dev/test DB-08；prod 默认禁用
```

每个业务域内部使用统一模板：

```text
catalog/
├── api/
│   ├── consumer/                         # C 端/匿名公开商品接口
│   ├── admin/                            # 管理后台接口
│   └── internal/                         # 内部服务接口，按需创建
├── application/                          # 用例、事务、Facade、Command/Query、端口
├── domain/                               # 聚合、值对象、状态机、仓储接口
└── infrastructure/                       # MyBatis PO/Mapper、Repository、外部适配器
```

## 五、决策说明

### 5.1 接口按端拆分方式

推荐方案：**路由和 API 包按端隔离，业务实现仍按领域组织；不为管理后台、C 端、开放接口分别新建 Maven 业务模块。**

| 端 | 推荐路由 | 代码位置 | 认证/暴露规则 | 命名规则 |
|---|---|---|---|---|
| C 端/匿名端 | `/api/v1/...` | `<domain>.api.consumer` | 匿名接口显式白名单；登录后资源从 Principal 获取 ownerId | 资源名复数、小写、kebab-case；Controller 按资源/查询/命令命名 |
| 管理后台 | `/api/v1/admin/...` | `<domain>.api.admin` | RBAC + permission code + data scope；高风险操作审计 | `Admin<Resource>QueryController` / `Admin<Resource>CommandController` |
| 开放接口 | 暂不建设；获批后使用 `/api/v1/open/...` | `<domain>.api.open` | 独立客户端身份、限流、审计和版本生命周期 | 不得把“匿名 C 端接口”称为开放平台 API |
| 内部服务 | `/internal/v1/...` | `<domain>.api.internal` | 仅内网/服务身份；不能靠路径本身当安全措施 | `Internal<Resource>Controller`，禁止前端调用 |
| MCP | 独立 MCP 协议入口 | `mall-ops-mcp` | 服务 JWT + 用户上下文；仅三个批准的只读工具 | 工具名遵循既有契约，不暴露任意 URL/SQL/Shell |
| 运维端点 | 独立 Actuator 管理边界 | bootstrap/observability | 最小暴露；详情仅授权环境 | 不放入业务 `/api/v1` 返回封装 |

理由：按领域组织可以保持数据和业务规则的唯一所有者；按端分 API 包可以隔离 DTO、权限和展示差异。若按端建立四套完整 Service/Repository，会复制业务规则并产生反向依赖，不予采用。

URI 统一使用名词、复数、小写和 kebab-case；查询条件使用 query parameter；只有取消、发布、刷新等无法自然表达为资源变更的操作才使用动作子路径。版本统一放在 URL；C 端和管理端共享 `/api/v1` 的公共协议，但 DTO 不因字段相似而强制复用。

### 5.2 公共包抽取范围

| 公共能力 | 推荐放置 | 可以包含 | 禁止包含 |
|---|---|---|---|
| 工具 | 优先拆成 `shared.id/time/...`，不建万能 `utils` | 无业务含义、无外部状态、稳定的小型能力 | 商品、订单、库存规则；数据库/HTTP 访问；随手堆放的方法 |
| 统一返回 | `shared.api` | `ApiResponse`、分页元数据、traceId、时间戳 | Domain Entity、MyBatis PO、后台敏感 DTO |
| 异常 | `shared.error` + 各领域异常；HTTP 映射放 `bootstrap.web` | 框架无关错误码、基础异常、领域异常、统一 HTTP 映射 | domain 依赖 Web 类型；用通用异常吞掉领域语义；把堆栈/SQL 返回客户端 |
| 常量 | 技术协议常量就近放置 | Header、媒体类型、最大分页等稳定技术常量 | 角色、订单状态、库存类型等业务枚举；“Constants”大杂烩 |
| 鉴权 | `shared.security` 定义上下文/端口，bootstrap/infrastructure 提供实现 | `CurrentPrincipal`、permission/owner scope 接口 | Spring Security 对象泄露到 domain；各 Controller 自行解析 userId |
| 金额/时间/ID | 小型 shared kernel | Money 基础类型、Clock、ID 接口和 UTC 规则 | 订单定价、促销计算或业务号规则全部塞入公共包 |

抽取门槛：至少两个业务域确实复用、语义稳定、没有业务所有权争议，才进入 shared。仅因为“以后可能复用”不能提前抽取。

### 5.3 依赖方向与禁止项

推荐依赖方向：`api -> application -> domain`；`infrastructure` 实现 application/domain 定义的端口；`bootstrap` 只负责组装；shared kernel 位于最底层且不得依赖业务模块。

必须遵守：

- API 不直接调用 Mapper、Repository 实现、Redis、ES、MinIO 或模型 SDK。
- application 负责用例、事务、权限策略调用和跨聚合协调，不返回 MyBatis PO。
- domain 不依赖 Spring MVC、Spring Security、MyBatis、Redis、ES、MinIO、Spring AI 或 API DTO。
- infrastructure 不决定业务状态迁移，只实现端口和数据转换。
- 模块之间只调用公开 Application Facade；禁止跨域访问 Mapper、PO 或内部 Repository。
- `admin` 是入口/治理域，不是超级权限数据层，不能直接更新其他业务域表。
- 外部调用不进入长数据库事务；订单和库存事务不得依赖 ES、模型、MinIO 或 MCP 可用性。

### 5.4 关键推荐决策

| 决策 ID | 推荐方案 | 理由 |
|---|---|---|
| AD1-01 | 保持模块化单体 + 独立只读 MCP Server | 满足毕设周期和强事务需求，避免微服务复杂度 |
| AD1-02 | 标准化为 dev/test/staging/prod，废弃同义 `local` | 环境语义明确，减少配置漂移和误启动 |
| AD1-03 | dev 使用 IntelliJ 捆绑 Maven 3.9.9；终端/CI 再引入 Maven Wrapper | IDE Maven 已通过 Enforcer；Wrapper 用于跨 IDE 和 CI 可复现，不应把系统 PATH 无 `mvn` 误判为当前阻断 |
| AD1-04 | 路由按端、实现按领域，不拆四套 Maven 模块 | 同时获得接口隔离和领域规则复用，避免重复 Service/Repository |
| AD1-05 | `/api/v1`、`/api/v1/admin`、`/internal/v1` 三条现行边界；开放接口获批后使用 `/api/v1/open` | 与当前契约基线一致，并明确内外部授权差异 |
| AD1-06 | 暂不建立开放接口模块 | 当前没有外部合作方、客户端身份和 SLA 需求，空建模块只增加维护成本 |
| AD1-07 | 公共能力小而稳定，禁止万能 `common/utils` | 防止 shared 变成反向依赖中心和业务规则垃圾箱 |
| AD1-08 | V4 移出默认迁移路径；已执行迁移只允许新增前向修复 | 防止 P1 换货提前发布，并保证迁移历史可审计 |
| AD1-09 | Day 01 只验收应用壳和横切能力 | 数据库、中间件和业务功能需要独立集成证据，不能用启动成功冒充完成 |

### 5.5 待确认问题

| 问题 ID | 待确认内容 | 影响 | 负责人/截止建议 |
|---|---|---|---|
| AD1-OQ01 | 是否在进入 CI/staging 前加入 Maven Wrapper；若加入则固定哪个 3.9.x | 跨 IDE/CI 构建可复现性，不阻塞当前 dev | 后端负责人，CI 建立前 |
| AD1-OQ02 | MyBatis-Plus 3.5.17 与 Connector/J 9.1.0 已在 runtime/codegen 统一 | 已完成编译与 MySQL 8.0.36 开发库验证；后续升级继续由依赖基线统一管理 | CLOSED |
| AD1-OQ03 | ES 使用 Spring Data Elasticsearch、官方 Java Client 或适配器组合；IK 镜像来源 | ES 客户端冲突、mapping 和部署 | 架构负责人，ES POC 前 |
| AD1-OQ04 | MinIO 服务端镜像、Java SDK 和桶初始化版本 | 对象协议、漏洞和可复现部署 | 后端负责人，Compose 定稿前 |
| AD1-OQ05 | OQ-01/OQ-02：Chat/Embedding provider、模型、数据条款、费用、限额和实际维度 | AI starter、配置校验和 ES mapping | 项目负责人/导师，正式索引前 |
| AD1-OQ06 | staging 的主机、域名、TLS、Secret 注入和数据保留方案 | 环境隔离与部署验收 | 项目负责人，staging 上线前 |
| AD1-OQ07 | 是否存在真实第三方开放接口需求 | 是否创建 `/api/v1/open`、客户端身份和限流 | 项目负责人；无需求则维持“不建设” |
| AD1-OQ08 | V1-V3 是否曾在共享数据库执行，现有 `flyway_schema_history` 和 `SHOW CREATE TABLE` 结果 | 决定迁移是否可调整以及升级路径 | 数据库负责人，Flyway 接入前 |
| AD1-OQ09 | staging/prod 使用的结构化日志实现和指标后端 | 日志格式、依赖和观测出口 | 后端负责人，部署基线前 |

在上述问题关闭前，可以完成工程骨架和接口抽象，但不得为未知项写死供应商、维度、地址、凭据或客户端实现。
