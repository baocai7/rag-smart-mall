# 后端代码生成器选型与落地方案（v1.1）

> **明确结论：当前主方案使用 MyBatis-Plus，不是原生 MyBatis Generator。** 原生 MyBatis Generator（MBG）保留为备用方案；两者不能同时作为同一模块的主生成链路。

## 1. 最终推荐

推荐使用 **MyBatis-Plus FastAutoGenerator 3.5.17**，以 MySQL + Flyway 迁移后的真实表结构为输入，生成 MyBatis-Plus Entity/PO、Mapper 接口、Mapper XML 和少量枚举/字段常量；Controller、Application Service、Domain Entity、状态机、事务编排和 RAG/订单复杂逻辑不由生成器生成。

推荐形态：

```text
Flyway V1...V6
        ↓
MySQL schema
        ↓
FastAutoGenerator（一次性/显式命令）
        ↓
infrastructure/persistence/{po,mapper,xml}
        ↓
后端负责人手写 application/domain/api 业务逻辑
```

这与当前工程的 Spring Boot 3.4.5、Java 21、MySQL 8、模块化单体和“复杂 SQL 显式维护”决策一致。生成器是开发期工具，不作为应用运行时依赖。MyBatis-Plus 运行时负责通用 CRUD、条件构造器和分页插件；复杂锁、条件更新、Outbox 抢占和统计 SQL 继续写在 XML/注解 SQL 中。

## 2. 为什么选它

本次比较的 GitHub 官方项目：

- [baomidou/mybatis-plus](https://github.com/baomidou/mybatis-plus) —— MyBatis 增强工具和 FastAutoGenerator，Apache-2.0，当前仓库约 1.7 万 Star。
- [mybatis/generator](https://github.com/mybatis/generator) —— MyBatis 官方 Generator，Apache-2.0，当前仓库约 5 千 Star，最新 2.0.0。
- [YunaiV/ruoyi-vue-pro](https://github.com/YunaiV/ruoyi-vue-pro) —— 高质量 Spring Boot + MyBatis-Plus 管理平台，但属于完整业务脚手架，不适合直接嵌入本项目。

| 候选 | 适配度 | 结论 |
|---|---|---|
| MyBatis-Plus FastAutoGenerator | Spring Boot 3、MySQL、Maven、MyBatis-Plus 显式 SQL 直接匹配；可自定义模板和表范围 | **主方案** |
| 原生 MyBatis Generator 2.0.0 | MyBatis 官方项目，Apache 2.0，CRUD 生成能力成熟；但生成模型偏传统 XML/Example，需自行补齐 BaseMapper、分页、乐观锁和模块模板 | **备用方案** |
| jOOQ Codegen | 类型安全强，适合 SQL 密集系统；但会引入另一套 DSL/代码模型，与当前 MyBatis-Plus 决策重复 | 不作为首期主方案 |
| JPA Buddy/Hibernate Generator | 更适合 JPA Entity/Repository；订单锁、Outbox 抢占和复杂统计 SQL仍需额外 SQL | 不采用 |
| RuoYi/若依代码生成器 | CRUD 快，但会生成强耦合 Controller/Service/权限代码，破坏当前领域分层；模板过于平台化 | 不采用；只参考其后台 CRUD 经验 |
| EasyCode/IDE 插件 | 上手快，但依赖个人 IDE，难以在答辩或 CI 中复现 | 仅可作为临时辅助 |

选型依据不是收藏量，而是与当前已锁定的持久层决策、迁移工具和模块边界的匹配度，以及是否能让生成代码可审查、可重复生成。GitHub 信号仅作为质量佐证：MyBatis-Plus 仓库约 1.7 万 Star、MyBatis Generator 官方仓库约 5 千 Star，二者均持续维护；这不等于 Star 数直接决定技术选型。

## 2.1 MyBatis-Plus 与原生 MyBatis 的关系

| 层次 | 当前决策 |
|---|---|
| SQL 执行内核 | 仍然是 MyBatis；MyBatis-Plus 是建立在 MyBatis 之上的增强工具，不是另一种数据库 |
| 运行时主依赖 | `mybatis-plus-spring-boot3-starter`；不要再同时引入 `mybatis-spring-boot-starter` 作为同一数据源的第二套自动配置 |
| 生成器 | `mybatis-plus-generator` 的 FastAutoGenerator |
| 自定义复杂 SQL | 仍写原生 MyBatis XML/注解 SQL，可使用 `select ... for update`、条件更新和 `SKIP LOCKED` |
| Entity/PO | 采用 MyBatis-Plus 注解（如 `@TableName`、`@TableId`、`@Version`），但 PO 不等于领域 Entity |
| 切换备用方案 | 如果导师或团队不接受 MyBatis-Plus，只保留 MyBatis Generator 生成 PO/Mapper/XML；业务分层和数据库设计不变 |

## 3. 生成范围

### 3.1 允许生成

| 生成物 | 目录 | 说明 |
|---|---|---|
| MyBatis-Plus PO/Entity | `infrastructure/persistence/po` | 只表达数据库映射，不承载领域行为；生成结果不依赖 Lombok |
| Mapper 接口 | `infrastructure/persistence/mapper` | 简单 CRUD 和基础查询；复杂锁/条件更新保留显式方法 |
| Mapper XML | `src/main/resources/mapper/{module}` | 生成基础 resultMap；复杂 SQL 人工维护 |
| 字段/状态枚举 | `infrastructure/persistence/constant` | 仅生成与数据库 CHECK 对应的常量，状态迁移仍由领域服务控制 |
| 表结构快照 | `backend-codegen/schema-snapshot` | 记录生成时的 migration 版本和表 hash，便于追踪 |

### 3.2 禁止生成

- Controller、DTO、Application Service、Domain Entity、Domain Service 和状态机。
- 订单、库存、支付、RAG、推荐、MCP 的业务流程。
- 自动覆盖已有人工修改文件。
- 根据数据库表直接生成对外 API；接口必须遵循 `contracts/` 和权限矩阵。

## 4. 推荐 Maven 依赖

在 `smart-mall-app` 中补齐运行时持久层依赖；生成器依赖放到独立的 `backend-codegen` Maven 模块或 Maven profile，禁止打入生产运行包。

```xml
<!-- runtime -->
<dependency>
  <groupId>com.baomidou</groupId>
  <artifactId>mybatis-plus-spring-boot3-starter</artifactId>
  <version>3.5.17</version>
</dependency>
<dependency>
  <groupId>com.mysql</groupId>
  <artifactId>mysql-connector-j</artifactId>
  <scope>runtime</scope>
</dependency>
<dependency>
  <groupId>org.flywaydb</groupId>
  <artifactId>flyway-core</artifactId>
</dependency>

<!-- codegen module/profile only -->
<dependency>
  <groupId>com.baomidou</groupId>
  <artifactId>mybatis-plus-generator</artifactId>
  <version>3.5.17</version>
</dependency>
<dependency>
  <groupId>org.freemarker</groupId>
  <artifactId>freemarker</artifactId>
</dependency>
```

生成器版本必须与运行时 MyBatis-Plus 版本保持一致。数据库驱动、Flyway 和生成器版本应由 Maven dependency management 统一管理；不要使用 IDE 下载的临时 JAR。

## 5. 生成器配置基线

### 5.1 数据源

- URL、用户名和密码只从环境变量读取，例如 `CODEGEN_DB_URL`、`CODEGEN_DB_USER`、`CODEGEN_DB_PASSWORD`。
- 默认只连接开发数据库；生产数据库账号禁止用于生成。
- 生成前必须打印 Flyway 当前版本、数据库名和待生成表清单；连接到错误数据库时立即失败。

### 5.2 表策略

```text
include:
sys_user, sys_role, sys_permission, sys_user_role, sys_role_permission,
sys_auth_session, sys_user_address, sys_file_object,
mall_category, mall_brand, mall_product, mall_product_media, mall_sku,
mall_cart, mall_cart_item, mall_warehouse, mall_inventory, mall_inventory_log,
mall_order, mall_order_address, mall_order_item, mall_order_status_log,
mall_payment_intent, mall_payment_attempt, mall_payment_callback,
ai_knowledge_source, ai_knowledge_version, ai_knowledge_chunk,
ai_chat_session, ai_chat_message, ai_message_citation, ai_trace,
ai_retrieval_hit, ai_model_profile, ai_prompt_template, ai_prompt_version,
sys_config, sys_audit_log, ops_outbox_event, ops_index_job
```

`P1` 表通过显式 profile 追加，不得默认生成全部表。表名采用下划线转驼峰：`mall_order_item` → `MallOrderItemPo`；列名保留数据库命名，Java 属性使用 lowerCamelCase。

### 5.3 映射规则

| 数据库规则 | Java 映射 |
|---|---|
| `BIGINT UNSIGNED` | `Long`，禁止使用 `long` 表示可空外键 |
| `DECIMAL(12,2)` | `BigDecimal` |
| `DATETIME(3)` | `Instant` 或 `OffsetDateTime`，由统一 TypeHandler 处理 UTC |
| `TINYINT(1)` | `Boolean` |
| `JSON` | `JsonNode`/受限值对象；核心查询字段不得只放 JSON |
| `BINARY(32)` | `byte[]`，日志和 DTO 禁止直接返回 |
| `version` | `@Version` 乐观锁字段；更新失败转换为 409 |
| `deleted_at` | `@TableLogic` 仅用于允许软删除的主数据，订单/日志禁止逻辑误删 |
| `*_hash`、`*_cipher` | PO 可读写，API DTO 不得暴露；必须经过脱敏/加密适配器 |

## 6. 生成后必须人工补充的复杂接口

| 领域 | 手写接口/SQL | 原因 |
|---|---|---|
| 认证 | refresh family 轮换、重放撤销、登录失败锁定 | 安全状态机不能由 CRUD 推断 |
| 商品/搜索 | Outbox 写入、ES 版本校验、读模型装配 | MySQL 与 ES 最终一致需要显式编排 |
| 库存 | 条件预占、释放、发货扣减、按 SKU 顺序加锁 | 防止超卖和死锁 |
| 订单 | 幂等建单、金额重算、订单快照、状态迁移 | 跨表事务和不变量 |
| 支付 | PaymentIntent/Attempt/Callback 状态机、重复回调 | 外部事件不能由普通 update 覆盖 |
| 知识/RAG | ACTIVE 门禁、hash/数量校验、引用快照、SSE 重连 | 证据可追溯和流式语义 |
| 推荐 | 行为同意、ItemCF 计算、下架过滤、降级 | P1-Optional 但必须遵守数据治理 |
| MCP | 白名单、Schema 校验、工具超时、调用审计 | 防止模型伪造动态事实 |

## 7. 安全的生成工作流

1. 后端负责人提交 Flyway migration，并在空库和演示数据副本上执行。
2. 运行 `mvn flyway:info` 或应用启动检查，确认 migration 已达到目标版本。
3. 使用只读开发账号运行 FastAutoGenerator，限定 `include` 表清单。
4. 输出到独立生成目录；生成器检测到已有人工文件时失败，不覆盖。
5. 执行编译、ArchUnit、Mapper 映射检查和关键集成测试。
6. 人工审查字段类型、软删除、乐观锁、唯一键和敏感字段；通过后再复制/提交生成物。
7. migration、生成配置、schema snapshot 和生成代码一起提交，记录 `schemaVersion` 与生成器版本。

Flyway 是唯一的 schema 变更入口。先改 migration，再重新生成；禁止先手工改 Java PO 再反向修改数据库。

## 8. 目录建议

```text
backend/
  smart-mall-app/
    src/main/java/com/example/smartmall/
      catalog/infrastructure/persistence/po/
      catalog/infrastructure/persistence/mapper/
      trade/infrastructure/persistence/po/
      trade/infrastructure/persistence/mapper/
      knowledge/infrastructure/persistence/po/
      knowledge/infrastructure/persistence/mapper/
    src/main/resources/mapper/catalog/
    src/main/resources/mapper/trade/
    src/main/resources/mapper/knowledge/
  backend-codegen/
    src/main/java/.../CodeGenerator.java
    src/main/resources/templates/
    schema-snapshot/
```

生成器按领域分组输出，不把所有表放进一个 `entity` 包；这样与现有 `auth/catalog/trade/knowledge/rag/search/admin` 模块边界一致。

## 9. 验收标准

- 重新执行生成命令得到的代码 diff 为空，或差异只来自明确的 migration 版本变化。
- 生成的 PO/Mapper 通过 Java 21 编译，且不引入 Controller/Service 业务代码。
- `mall_inventory` 的条件更新、`mall_order` 幂等建单和 Outbox 抢占均使用人工 SQL 测试通过。
- 敏感字段没有出现在 API 响应、普通日志或生成的 Swagger 模型中。
- 生成器连错数据库、缺少 Flyway 版本、表清单不一致或目标文件已存在时必须失败。
- 使用 Testcontainers 的 MySQL 8 环境完成空库迁移、生成后编译和关键集成测试。

## 10. 当前决策与待确认

- **已推荐**：MyBatis-Plus FastAutoGenerator 3.5.17 + FreeMarker，自定义模板，DB-first，生成持久层骨架。
- **当前工具状态**：已提供独立 `backend/backend-codegen` Maven 工具；未加入业务工程的 modules，也未修改 `smart-mall-app`。
- **需后端负责人确认**：是否采用 `Long + Instant + BigDecimal + JsonNode` 的映射基线；是否将生成代码放入 `src/main/generated` 或独立 `backend-codegen` 模块。
- **需项目负责人确认**：是否接受在当前 Maven 工程中补齐 MyBatis-Plus、MySQL Driver 和 Flyway 依赖。
- **仍受 OQ-01/OQ-02 影响**：`ai_model_profile` 的 provider/model/dimension 只能从契约配置生成，不能把历史 Ollama 值写入模板或种子数据。
