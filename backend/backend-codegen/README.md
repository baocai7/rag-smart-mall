# Smart Mall Backend Codegen

开发期专用的 MyBatis-Plus FastAutoGenerator 工具。它不属于 `smart-mall-app` 运行时模块，也没有加入根 `backend/pom.xml` 的 `<modules>`；需要生成时从本目录单独执行。

当前版本是可执行的“持久层生成器”，不是对现有后端工程的搭建或改造。后续若需要基础后台 CRUD Controller，可在独立模板评审通过后增加 `CRUD_ADMIN` 模式；当前不会自动暴露数据库表为 HTTP 接口。

## 生成什么

- MyBatis-Plus PO/Entity
- Mapper 接口
- Mapper XML

PO 使用普通 Java getter/setter 模板，不要求业务工程引入 Lombok。

## 不生成什么

- Controller、DTO、Application Service
- Domain Entity、领域服务和状态机
- 订单、库存、支付、RAG、推荐和 MCP 业务逻辑

这些逻辑必须按照 [后端负责人数据库设计](../../prd-handoff-智能购物商城-v1/backend-owner-database-design.md) 和 `contracts/` 手写。

## 前置条件

1. 使用 MySQL 8 开发库，并先执行 Flyway 迁移。
2. 开发库必须包含 `flyway_schema_history`。
3. 生成器使用只读账号连接开发库；禁止使用生产账号。
4. 输出目录必须是空目录，默认 `target/codegen-output`。
5. 使用项目统一的 Java 21。IntelliJ IDEA 自带 JBR 21 和 Bundled Maven，无需另外安装 Maven。

## 执行方式

```bash
cd /Users/ahs/Documents/毕设/backend/backend-codegen
export CODEGEN_DB_URL='jdbc:mysql://127.0.0.1:3306/smart_mall?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC'
export CODEGEN_DB_USER='codegen_readonly'
export CODEGEN_DB_PASSWORD='replace-me'
export CODEGEN_DB_NAME='smart_mall'
export CODEGEN_CONFIRM='YES'
export CODEGEN_OUTPUT_DIR="$PWD/target/codegen-output"

mvn -q clean compile exec:java
```

在 IntelliJ IDEA 中可直接打开右侧 Maven 面板，选中本目录的 `pom.xml`，运行 `compile` 后再运行 `exec:java`。命令行使用 IDEA Bundled Maven 时，当前机器对应路径为：

```bash
JAVA_HOME='/Applications/IntelliJ IDEA.app/Contents/jbr/Contents/Home' \
'/Applications/IntelliJ IDEA.app/Contents/plugins/maven/lib/maven3/bin/mvn' \
  -q clean compile exec:java
```

默认生成 P0 表。只生成指定表时覆盖 `CODEGEN_TABLES`：

```bash
export CODEGEN_TABLES='mall_product,mall_sku,mall_category'
mvn -q compile exec:java
```

## 安全保护

- 未设置 `CODEGEN_CONFIRM=YES` 时拒绝执行。
- 校验实际连接数据库名必须等于 `CODEGEN_DB_NAME`。
- 校验 Flyway 历史表和所有选中表存在。
- 默认拒绝非空输出目录，避免覆盖人工代码。
- 拒绝直接写入 `src/main`；先生成到 `target/generated-sources`，审查后再复制到目标模块。
- 密码只从环境变量读取，不写入源码、配置文件或生成结果。

## 生成后的人工步骤

1. 检查 PO 字段类型、`@TableLogic`、`@Version`、JSON 和密文字段映射。
2. 将生成结果按 `auth/catalog/trade/knowledge` 模块移动到对应 infrastructure 包。
3. 手写库存条件更新、订单幂等建单、支付状态机、Outbox、RAG 引用和权限逻辑。
4. 运行 Java 21 编译、ArchUnit、Mapper 映射和 Testcontainers 集成测试。

## 已验证基线

2026-09-19 使用 Java 21、MyBatis-Plus Generator 3.5.17、Connector/J 9.1.0
连接项目 MySQL 8.0.36 开发库完成只读实测：Flyway 历史存在，默认 38 张 P0 表全部通过校验，
最终只在 `target/codegen-output` 生成 38 个 PO、38 个 Mapper 和 38 个 XML。
未生成 Controller、Service 或 Domain 文件，临时输出清理后不进入 Git。

## 备用方案

若项目最终不采用 MyBatis-Plus，使用 MyBatis 官方 [MyBatis Generator](https://github.com/mybatis/generator) 生成 PO/Mapper/XML；不得同时对同一张表运行两套生成器。数据库、Flyway 和业务分层设计保持不变。
