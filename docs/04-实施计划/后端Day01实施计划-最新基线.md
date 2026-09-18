# 后端 Day 01 实施计划（最新基线）

> 制定日期：2026-09-17  
> 适用角色：学生兼后端负责人；涉及范围和外部模型决策时由项目负责人/指导教师确认  
> 审批结论：**可执行。Day 01 只完成基线冻结、现状取证、风险登记和后续输入准备，不开始业务功能编码。**  
> 上位计划：[`最新UI驱动的后端数据库审查与每日实施计划.md`](./最新UI驱动的后端数据库审查与每日实施计划.md)
> 后续衔接：本日通过后，工程搭建按 [`后端工程搭建Day01规范-最新基线.md`](./后端工程搭建Day01规范-最新基线.md) 执行；该“工程搭建 Day 01”对应总计划 Day 06 的实施入口。

## 1. 最终判断

当前后端不是从零开始：父 Maven、两个应用模块、业务包边界、统一响应/异常、Security 骨架、traceId、ArchUnit 测试和 75 表迁移草案已经存在。但它仍处于**工程骨架阶段**，不能认定数据库、Redis、Elasticsearch、MinIO、Flyway、认证或业务 API 已接通。

Day 01 的正确工作不是写登录、订单、RAG 或 MCP，而是先把“依据哪份文档、当前代码到底有什么、哪些内容不能做、后续按什么顺序做”锁定。该安排与最新 80 工作日计划一致，也避免在旧支付三表、ItemCF、Ollama 和 P1 换货口径上返工。

## 2. Day 01 目标与非目标

### 2.1 当日必须完成

1. 冻结文档效力顺序和 P0/P1/P2 范围。
2. 形成后端工程、依赖、配置、迁移、Compose、测试和版本控制的事实清单。
3. 对所有阻断项登记编号、负责人、截止日、关闭证据和所属 Gate。
4. 冻结模块所有权和依赖方向，确认模块间不得直调 Mapper/Repository。
5. 对 V1-V4 建立迁移发布清单，并阻止 V4 `EXCHANGE` 随 Flyway 自动执行。
6. 建立需求/页面/API/表/测试的首批追踪编号框架。
7. 整理 Day 02 的模型供应商调研输入，以及学校材料责任清单。

### 2.2 当日明确不做

- 不新增 Controller、Service、Mapper、领域模型或业务接口。
- 不在 Day 01 接入 MySQL、Flyway、Redis、Elasticsearch、MinIO 或 Spring AI。
- 不修改 V1-V3 已暂存迁移内容；先查明它们是否在任何数据库执行过。
- 不执行 V4，不开放换货，不实现 P1/P2 功能。
- 不创建正式向量索引，不把占位 `1024` 当作已确认维度。
- 不实现支付三表、正式支付/退款、ItemCF/UserCF、`mall_user_behavior`、Ollama 或写型 MCP。
- 不把已有 `target/*.jar` 当作当前环境可复现构建的证据。

## 3. 输入基线与冲突裁决

Day 01 使用以下效力顺序；低优先级材料与高优先级冲突时，只保留其未冲突的分析结论：

| 优先级 | 输入 | Day 01 用途 |
|---:|---|---|
| 1 | `毕业设计任务说明书.md`、签字版任务书 | 课题、推荐路线和学校交付边界 |
| 2 | `mall-ui-prototype/` 44 页原型 | 页面、角色入口和用户可见状态 |
| 3 | `最新UI驱动的后端数据库审查与每日实施计划.md` | Day 01-80 唯一执行主线 |
| 4 | `项目计划全面审批报告-最新基线.md` | Gate、阻断项和砍项规则 |
| 5 | `业务逻辑与权限决策图集-最新基线.md`、`软件工程图集-Mermaid.md` | 角色、权限、状态机和异常流测试输入 |
| 6 | 当前 `backend/`、V1-V4 SQL 和 75 表目标 DDL | 实现事实；代码事实优先于“已经完成”的文字描述 |
| 7 | 旧 PRD、handoff、早期架构/任务拆分 | 仅作需求来源；被最新裁决覆盖的内容不执行 |

当日冻结以下裁决：

- P0：商城真实闭环、ES 混合检索、知识入库、RAG/SSE、多轮向量导购和主要后台。
- P1：Day 65 后、P0 全绿时最多选择一个完整闭环；售后换货、会话历史、客服接管、MCP 等不得提前混入 P0。
- P2：优惠券、积分、收藏、浏览历史、长期行为/隐私任务等延期。
- 数据：MySQL 是事实源，Elasticsearch 是可重建读模型，Redis 只存短期状态，MinIO 存对象原件。
- 支付：P0 使用单表 `mall_payment` 的模拟支付；支付三表方案不执行。
- 推荐：不做 ItemCF/UserCF 和行为训练；多轮导购只使用当前显式对话槽位。
- 模型：使用可配置外部 Chat/Embedding API；OQ-01/OQ-02 未关闭前不得创建正式向量索引。

## 4. 当前工程事实快照

以下内容是 2026-09-17 的只读核查结果，Day 01 开始时应重新执行命令并保存输出：

| 检查项 | 当前事实 | 状态/处理 |
|---|---|---|
| Java | IntelliJ 自带 JBR 21.0.9；但当前项目 SDK、Maven Importer 和 Runner 仍绑定 Corretto 8；系统终端为 Java 17 | **配置阻断**：将三处切换到 IDE JBR 21，无需另行安装 Java |
| Maven | IntelliJ 捆绑 Maven 3.9.9；已与 JBR 21 执行父工程 `validate`，三个模块 Enforcer 全通过 | **已满足 dev**；系统 PATH 无 `mvn` 不阻断 IDE 开发，Wrapper 留给终端/CI |
| Docker | Docker 29.3.1、Compose 5.1.1 可用 | 可继续 |
| Git | `main` 尚无提交，项目文件全部未跟踪 | **高风险**，先审查敏感文件和 `.gitignore`，再建立可回滚基线 |
| 模块 | `smart-mall-app` + `mall-ops-mcp` | 批准保留 |
| 主应用依赖 | 仅 Web、Validation、Security、Actuator、测试和 ArchUnit 等基础依赖 | Day 06 补齐并做兼容启动 |
| 业务代码 | 主要是包骨架；已有统一响应/异常、Security 和 traceId；无业务 Controller/Service/Repository | 不得声称业务后端已完成 |
| 数据库脚本 | V1 含 75 张表；V2 为参考种子；V3 为搜索结果快照；V4 开放换货 | V1-V3 待实测；V4 阻断 |
| Flyway | 主应用未引入依赖，也无数据源/Flyway 配置 | Day 09 接入并验证 |
| Docker 中间件 | 已有停止的 MySQL 8.0、Redis 7.2、ES 7.17、Kibana 7.17；无 MinIO | MySQL/Redis 有条件复用；ES/Kibana 与 8.15.3 基线不兼容；所有容器当前均不可探活 |
| Compose | 仓库 Compose 仅两个应用服务，没有项目级 MySQL/Redis/ES/MinIO、卷和健康检查 | Day 07 补齐；不得用机器上零散容器冒充可复现项目环境 |
| 配置 | 无数据源、Flyway、Redis、ES、MinIO、模型正式配置 | Day 06-07 补齐配置骨架 |
| 测试 | 3 个主应用测试类；无 Testcontainers 集成基线 | Day 10 前补齐 |
| DB-08 | 独立可重复演示数据尚未实现 | Day 04 设计，Flyway 验证阶段实现 |

## 5. 8 小时执行安排

| 时间 | 任务 ID | 操作 | 当段输出 | 验收点 |
|---|---|---|---|---|
| 09:00-09:30 | D01-01 | 启动会和输入确认 | Day 01 记录首页、参与人、日期、文档版本 | 所有人接受效力顺序和非目标 |
| 09:30-10:30 | D01-02 | 冻结范围与废弃口径 | P0/P1/P2/不做项矩阵 | 不再出现 ItemCF、Ollama、支付三表作为执行项 |
| 10:30-11:30 | D01-03 | 环境与版本控制取证 | Java/Maven/Docker/Git 输出 | 每项有实际输出，不用口头判断 |
| 11:30-12:00 | D01-04 | 工程事实盘点 | 依赖、模块、配置、测试、Compose 缺口表 | “已有/缺失/计划日”三列齐全 |
| 13:30-14:30 | D01-05 | 迁移发布审查 | V1-V4 发布状态表、V4 阻断决策 | V4 标记 `BLOCKED_P1`，Flyway 接入前移出默认扫描路径 |
| 14:30-15:30 | D01-06 | 架构边界冻结 | 模块所有权、允许/禁止依赖表 | 固定 `api -> application -> domain`，基础设施实现端口 |
| 15:30-16:30 | D01-07 | 建立追踪与开放问题 | 首批需求/API/表/测试映射，OQ-01/OQ-02 输入表 | 每个 P0 主链至少有上游需求和验收 ID |
| 16:30-17:15 | D01-08 | 建立阻断清单 | 阻断编号、责任人、日期、Gate、关闭证据 | 不允许只有“待确认”而没有责任与期限 |
| 17:15-17:40 | D01-09 | 整理学校材料 | 开题/中期/任务书/文献材料清单 | 每项有负责人和提交日期 |
| 17:40-18:00 | D01-10 | 当日 Gate 审批 | Day 01 结论与 Day 02 输入 | 满足第 10 节后方可进入 Day 02 |

## 6. 任务卡与验收标准

### D01-01/02：基线与范围冻结

操作：在 Day 01 记录中写明基线文档的路径、日期、效力顺序、P0/P1/P2 和明确不做项；旧材料只登记“保留参考”或“已被覆盖”，不删除原文件。

验收：随机抽查支付、推荐、模型、换货、MCP 五个主题，只能得到一个现行结论；变更范围必须走影响分析，不能靠聊天口头改基线。

### D01-03/04：环境与工程事实盘点

操作：保存 Java、Maven、Docker、Git、POM、配置、迁移、Compose 和测试清单。已有 `target` 产物只记录，不作为当前可构建证明。

验收：事实表必须能回答“今天能否编译、是否能起依赖、是否能迁移空库、是否已有真实业务 API”；未知项写 `UNKNOWN`，禁止猜测为已完成。

### D01-05：迁移发布审查

迁移初始判定：

| 文件 | 内容 | Day 01 状态 | 后续动作 |
|---|---|---|---|
| V1 | 75 表基线 DDL | `STAGED_UNVERIFIED` | Day 09 用 MySQL 8 做空库验证 |
| V2 | 字典/角色/权限/模型等参考数据 | `STAGED_UNVERIFIED` | 检查与 demo 数据、生产加载边界；DDL/DML 继续分离 |
| V3 | 搜索结果快照 JSON | `STAGED_UNVERIFIED` | 先冻结 JSON Schema、top-N 和保留期 |
| V4 | 售后类型加入 `EXCHANGE` | `BLOCKED_P1` | 接入 Flyway 前移出 `db/migration`；P1 获批后以新的前向迁移发布 |

必须先查目标环境的 `flyway_schema_history` 和 `SHOW CREATE TABLE`。任何已在共享环境执行过的迁移都不得原地修改；修正必须新增前向迁移。V1-V3 的发布顺序、回退方案和验证 SQL 在 Day 04-09 逐步定稿。

验收：发布清单中每个文件都有状态、负责人、目标环境、执行证据和回退/前向修复说明；V4 不会随首次 Flyway 启用自动执行。

### D01-06：模块与依赖方向冻结

| 模块 | 唯一职责 | 禁止行为 |
|---|---|---|
| auth | 身份、会话、RBAC、owner/data scope | 不替业务域直接更新订单/库存 |
| catalog | 分类、品牌、商品、SKU、媒体、发布状态 | 不直接操作 ES 索引实现 |
| trade | 购物车、结算、订单、模拟支付 | 不在长事务调用 ES/模型/MinIO |
| fulfillment | 库存、履约、物流、售后 | 不允许 trade 直调其 Mapper |
| search | 商品读模型、Outbox 消费和搜索 | 不作为价格/库存事实源 |
| knowledge | 文件解析、分块、版本和索引任务 | 失败版本不得进入 ACTIVE |
| rag | 检索编排、Prompt、SSE、引用和拒答 | 不直读其他域 Mapper |
| mcp | 只读工具编排；独立 Server 在 P1 接入 | 不允许 SQL/Shell/任意 URL/写操作 |
| support/admin | 客服、FAQ、配置、任务、健康、审计 | admin 不得绕过领域应用服务 |
| shared | 响应、错误、trace、ID/时间/金额等小型共享内核 | 不放用户、订单、商品等业务服务 |

验收：依赖方向固定为 `api -> application -> domain`；`infrastructure` 实现应用/领域端口；跨模块只调用公开 Application Facade，并由 ArchUnit 在 Day 10 前持续验证。

### D01-07/08：追踪、开放问题与阻断

首批追踪至少覆盖：认证/RBAC、商品公开读、购物车/建单/库存/模拟支付、商品索引、知识入库、RAG/SSE/引用、P0 后台。格式统一为：

```text
需求ID -> 页面ID -> API ID -> 表/索引 -> 权限/状态规则 -> 测试ID -> Gate
```

初始阻断清单：

| 阻断 ID | 问题 | 责任人 | 截止 | 关闭证据 |
|---|---|---|---:|---|
| D01-B01 | IntelliJ 项目 SDK、Maven Importer 和 Runner 当前仍使用 Corretto 8 | 后端负责人 | Day 01 | 三处均切到 IDE JBR 21.0.9；使用 IDE Maven 执行 `validate`/测试 |
| D01-B02 | 系统 PATH 无 `mvn` | 已关闭 | 2026-09-17 | IntelliJ 捆绑 Maven 3.9.9 + JBR 21 已执行父工程 `validate`，Enforcer 全通过；CLI/CI 后续可补 Wrapper |
| D01-B03 | Git 尚无基线提交，全部文件未跟踪 | 项目负责人 | Day 01/02 | 敏感扫描与 `.gitignore` 审查完成；经负责人确认后建立基线提交 |
| D01-B04 | V4 在默认迁移目录 | 数据库负责人 | Day 05 | V4 移出默认路径，发布清单标记 P1 |
| D01-B05 | OQ-01/OQ-02 未关闭 | 项目负责人 | Day 04/05 | 模型、协议、费用、数据条款和实测维度签字记录 |
| D01-B06 | 关键依赖与配置未接通 | 后端负责人 | Day 06 | 依赖收敛、无 SNAPSHOT、最小启动通过 |
| D01-B07 | 仓库 Compose 缺基础设施；现有容器均停止，且 ES/Kibana 7.17 与目标 8.15.3 冲突、MinIO 缺失 | 后端负责人 | Day 07 | 项目级 MySQL/Redis/ES 8.15.3/MinIO 可探活，卷/网络/初始化说明完整；不覆盖 ES 7 数据 |
| D01-B08 | Flyway 未运行验证 | 数据库负责人 | Day 09 | 空库、重复启动、升级路径和约束验证通过 |
| D01-B09 | DB-08 演示数据缺失 | 数据库负责人 | Day 09 | dev/test 可重复加载，prod 默认关闭 |
| D01-B10 | 公共 API/SSE 契约未正式冻结 | 前后端负责人 | Day 05/10 | OpenAPI、错误、分页、幂等、枚举和 SSE 评审记录 |

阻断未到截止日不等于失败；但没有责任人、截止日或关闭证据时，Day 01 不得通过。

## 7. 当日交付物

Day 01 执行时创建一个记录目录，建议为 `backend/docs/day01/`，最小交付为：

```text
backend/docs/day01/
├── day01-record.md              # 基线、范围、事实、结论和审批记录
├── blocker-register.md          # 阻断项、责任人、截止日、状态和证据链接
├── migration-release-register.md# V1-V4 状态、环境、校验和及发布边界
├── traceability-seed.md         # 首批需求/页面/API/表/测试/Gate 映射
├── school-materials-checklist.md# 开题、中期、任务书、论文资料清单
├── day02-input.md               # 模型供应商调研字段和 100 次探针准备项
└── evidence/                    # 只读命令输出；不得包含密钥和完整 PII
```

当日只要求这些文档与证据齐备，不要求 POM、Compose、业务代码或数据库连接已经修改完成。

## 8. 验收命令

执行结果写入证据目录；命令失败也要保留输出并登记阻断，不能删除失败证据。

```bash
java -version
mvn -version
JAVA_HOME='/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home' '/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn' -version
docker --version
docker compose version
docker ps -a --format '{{.Names}}\t{{.Image}}\t{{.Status}}\t{{.Ports}}'
git branch --show-current
git status --short
git log -1 --oneline
rg -c '^CREATE TABLE ' backend/smart-mall-app/src/main/resources/db/migration/V1__baseline_schema.sql
rg -n 'ItemCF|UserCF|Ollama|PaymentIntent|PaymentAttempt|PaymentCallback|EXCHANGE' docs backend prd-handoff-智能购物商城-v1
rg -n 'mysql-connector|flyway|mybatis|redis|elasticsearch|minio|resilience4j|testcontainers|springdoc' backend/pom.xml backend/*/pom.xml
```

对废弃术语的检索允许命中“历史说明、禁止项或评审记录”，但不得命中现行实施承诺、P0 任务或生产配置。数据库尚不可连接时，`SHOW CREATE TABLE` 和 `flyway_schema_history` 标记为 `BLOCKED_NO_DATABASE`，不得伪造结论。

## 9. 风险与升级规则

| 风险 | 触发条件 | 当日处理 |
|---|---|---|
| 文档冲突 | 同一功能出现两个现行结论 | 按效力顺序裁决；无法裁决则登记负责人确认，不进入实现 |
| 密钥泄露 | Git/配置/日志发现真实 Key、密码或 token | 立即停止提交，轮换密钥并补敏感扫描证据 |
| 迁移历史不明 | 无法确认 V1-V4 是否执行过 | 禁止编辑原文件；先获取目标库历史和建表结果 |
| V4 误执行 | Flyway 接入仍扫描 V4 | 阻断 Flyway 合并和 G1，不接受“应用暂不展示”作为替代 |
| 环境不一致 | IDE、CLI、CI 使用不同 JDK/Maven | 统一工具链后再做依赖兼容结论 |
| 范围膨胀 | Day 01 出现 P1/P2 代码任务 | 移回待审批池，不占用 P0 时间 |
| 无版本基线 | Git 无提交且继续大量修改 | 先完成敏感审查并由负责人授权建立基线，再推进代码改动 |

## 10. Day 01 完成定义与 Day 02 准入

全部满足时，Day 01 状态记为 `PASS`：

- 文档效力、P0/P1/P2 和明确不做项没有歧义。
- 工程事实清单来自实际文件和命令输出。
- 所有阻断都有 ID、负责人、截止日、Gate 和关闭证据。
- V4 已在发布清单标记为 `BLOCKED_P1`，且确定在 Flyway 接入前移出默认路径。
- 模块所有权和禁止依赖已经记录。
- 首批追踪链覆盖两个 P0 演示闭环和主要后台。
- Day 02 已有模型候选比较字段、测试 Key 申请项和 100 次探针准备清单。
- 学校材料有清单、负责人和日期。

以下内容**不属于 Day 01 完成声明**：数据库已接通、Flyway 已验证、Compose 已完整、业务 API 已完成、认证/RBAC 已完成、RAG/MCP 已完成。

Day 01 通过后，Day 02 只进入 OQ-01/OQ-02 供应商、协议、费用、数据条款和维度候选调研；依赖接入仍按最新主计划在 Day 06 开始，Compose 在 Day 07，Flyway 实测在 Day 09，G1 在 Day 10 完成。

## 11. 审批结论

本计划与最新全项目审批结论、80 工作日主计划和当前代码事实一致，**批准执行**。它不会把“文档已设计”误记为“代码已完成”，也不会提前消耗 P0 工期开发 P1/P2。

Day 01 最终产出的是一个可审计的开发起点：范围唯一、事实清楚、风险有主、后续有序。若当天只能完成一件事，应优先完成基线与阻断登记；没有这个结果，不批准进入业务编码。
