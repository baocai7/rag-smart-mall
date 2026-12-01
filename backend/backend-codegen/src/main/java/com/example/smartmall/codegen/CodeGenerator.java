// 声明 com.example.smartmall.codegen 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.codegen;

// 引入 FastAutoGenerator，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.generator.FastAutoGenerator;
// 引入 OutputFile，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.generator.config.OutputFile;
// 引入 DateType，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.generator.config.rules.DateType;
// 引入 FreemarkerTemplateEngine，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.generator.engine.FreemarkerTemplateEngine;

// 引入 IOException，用于输入输出及异常处理。
import java.io.IOException;
// 引入 Files，用于字节编码与文件路径处理。
import java.nio.file.Files;
// 引入 Path，用于字节编码与文件路径处理。
import java.nio.file.Path;
// 引入 Paths，用于字节编码与文件路径处理。
import java.nio.file.Paths;
// 引入 Connection，用于JDBC 数据库接口。
import java.sql.Connection;
// 引入 DriverManager，用于JDBC 数据库接口。
import java.sql.DriverManager;
// 引入 ResultSet，用于JDBC 数据库接口。
import java.sql.ResultSet;
// 引入 SQLException，用于JDBC 数据库接口。
import java.sql.SQLException;
// 引入 Statement，用于JDBC 数据库接口。
import java.sql.Statement;
// 引入 LocalDate，用于时间表示与可替换时钟。
import java.time.LocalDate;
// 引入 Arrays，用于集合、空值包装或通用工具。
import java.util.Arrays;
// 引入 LinkedHashSet，用于集合、空值包装或通用工具。
import java.util.LinkedHashSet;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Collectors，用于集合、空值包装或通用工具。
import java.util.stream.Collectors;

/**
 * Development-only generator. It intentionally generates persistence skeletons
 * only; it never creates controllers, services, domain objects, or business SQL.
 */
// 开发期持久化骨架生成入口：确认环境和表结构后生成实体、Mapper 等基础文件，不生成业务服务。
public final class CodeGenerator {

    // 定义 DEFAULT_DB_NAME 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String DEFAULT_DB_NAME = "smart_mall";
    // 定义 DEFAULT_OUTPUT 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String DEFAULT_OUTPUT = "target/codegen-output";
    // 定义 P0_TABLES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final List<String> P0_TABLES = List.of(
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "sys_user", "sys_role", "sys_permission", "sys_user_role", "sys_role_permission",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "sys_auth_session", "sys_user_address", "sys_file_object",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "mall_category", "mall_brand", "mall_product", "mall_product_media", "mall_sku",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "mall_cart", "mall_cart_item", "mall_warehouse", "mall_inventory", "mall_inventory_log",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "mall_order", "mall_order_address", "mall_order_item", "mall_order_status_log",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "mall_payment",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "ai_knowledge_source", "ai_knowledge_version", "ai_knowledge_chunk",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "ai_chat_session", "ai_chat_message", "ai_message_citation", "ai_trace",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "ai_retrieval_hit", "ai_model_profile", "ai_prompt_template", "ai_prompt_version",
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "sys_config", "sys_audit_log", "ops_outbox_event", "ops_index_job"
    );

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private CodeGenerator() {
    }

    // 读取生成配置，依次校验输出范围、核对数据库、生成持久化骨架，最后报告生成表数及输出位置。
    public static void main(String[] args) throws Exception {
        // 计算生成配置（Config）：`Config.fromEnvironment()`。
        Config config = Config.fromEnvironment();
        // 校验配置或输入；具体参数见本行。
        validate(config);
        // 连接配置指定的数据库，核对数据库名、迁移历史及待生成的数据表。
        verifyDatabase(config);
        // 配置并执行 MyBatis-Plus 生成器，将持久化骨架写入指定输出目录。
        generate(config);
        // 向当前程序标准输出报告处理结果。
        System.out.printf("Generated persistence skeletons for %d table(s) into %s%n",
                // 读取待生成表集合，用于当前调用的参数或返回值。
                config.tables().size(), config.outputDirectory());
    }

    // 要求显式确认和明确表集合，检查输出目录是否可用，并拒绝直接输出到 src/main。
    private static void validate(Config config) throws IOException {
        // 检查 `!"YES".equals(config.confirmation())`；条件满足时拒绝当前输入或状态。
        if (!"YES".equals(config.confirmation())) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("Refusing to generate. Set CODEGEN_CONFIRM=YES explicitly.");
        }
        // 检查 config.tables()为空；条件满足时拒绝当前输入或状态。
        if (config.tables().isEmpty()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("No tables selected. Set CODEGEN_TABLES explicitly.");
        }
        // 根据 `!Files.exists(config.outputDirectory())` 决定是否执行此分支。
        if (!Files.exists(config.outputDirectory())) {
            // 确保输出所需目录存在。
            Files.createDirectories(config.outputDirectory());
        }
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (var files = Files.list(config.outputDirectory())) {
            // 检查 `files.findAny().isPresent() && !config.allowNonEmptyOutput()`；条件满足时拒绝当前输入或状态。
            if (files.findAny().isPresent() && !config.allowNonEmptyOutput()) {
                // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
                throw new IllegalStateException("Output directory is not empty: "
                        // 读取输出目录，用于当前调用的参数或返回值。
                        + config.outputDirectory() + ". Use a new directory or set CODEGEN_ALLOW_NON_EMPTY_OUTPUT=true.");
            }
        }
        // 检查 `config.outputDirectory().normalize().toString().contains("src/main")`；条件满足时拒绝当前输入或状态。
        if (config.outputDirectory().normalize().toString().contains("src/main")) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("Refusing to write directly into src/main. Use target/generated-sources first.");
        }
    }

    // 连接配置指定的数据库，核对数据库名、迁移历史及待生成的数据表。
    private static void verifyDatabase(Config config) throws SQLException {
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (Connection connection = DriverManager.getConnection(
                // 读取JDBC连接地址，用于当前调用的参数或返回值。
                config.jdbcUrl(), config.username(), config.password());
             // 计算SQL语句对象（Statement）：`connection.createStatement()`。
             Statement statement = connection.createStatement()) {
            // 声明数据库名（String），稍后根据实际执行结果赋值。
            String databaseName;
            // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
            try (ResultSet result = statement.executeQuery("SELECT DATABASE()")) {
                // 检查 `!result.next()`；条件满足时拒绝当前输入或状态。
                if (!result.next()) {
                    // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
                    throw new IllegalStateException("Could not resolve current database.");
                }
                // 把 `result.getString(1)` 保存到数据库名。
                databaseName = result.getString(1);
            }
            // 检查 `!config.databaseName().equals(databaseName)`；条件满足时拒绝当前输入或状态。
            if (!config.databaseName().equals(databaseName)) {
                // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
                throw new IllegalStateException("Connected to database '" + databaseName
                        // 读取数据库名，用于当前调用的参数或返回值。
                        + "', expected '" + config.databaseName() + "'.");
            }
            // 检查 `!tableExists(statement, "flyway_schema_history")`；条件满足时拒绝当前输入或状态。
            if (!tableExists(statement, "flyway_schema_history")) {
                // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
                throw new IllegalStateException("Flyway history table is missing; migrate the database first.");
            }
            // 创建缺失表集合（Set<String>），初始化参数见当前表达式。
            Set<String> missing = new LinkedHashSet<>();
            // 逐个处理 `config.tables()` 中的 表名。
            for (String table : config.tables()) {
                // 根据 `!tableExists(statement, table)` 决定是否执行此分支。
                if (!tableExists(statement, table)) {
                    // 向当前集合加入元素：missing.add(table)。
                    missing.add(table);
                }
            }
            // 检查 !missing为空；条件满足时拒绝当前输入或状态。
            if (!missing.isEmpty()) {
                // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
                throw new IllegalStateException("Selected table(s) do not exist: " + missing);
            }
            // 向当前程序标准输出报告处理结果。
            System.out.printf("Database verified: %s; Flyway history present; tables=%d%n",
                    // 读取待生成表集合，用于当前调用的参数或返回值。
                    databaseName, config.tables().size());
        }
    }

    // 在当前数据库检查表是否存在。
    private static boolean tableExists(Statement statement, String table) throws SQLException {
        // 计算escaped（String）：`table.replace("\'", "\'\'")`。
        String escaped = table.replace("'", "''");
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (ResultSet result = statement.executeQuery(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = '"
                        // 继续拼接当前表达式所需的文本或数值：+ escaped + "' LIMIT 1")) {。
                        + escaped + "' LIMIT 1")) {
            // 返回 `result.next()`，作为当前方法的处理结果。
            return result.next();
        }
    }

    // 配置并执行 MyBatis-Plus 生成器，将持久化骨架写入指定输出目录。
    private static void generate(Config config) {
        // 通过 `FastAutoGenerator.create(config.jdbcUrl(), config.username(), config.password())` 完成当前依赖调用或数据转换。
        FastAutoGenerator.create(config.jdbcUrl(), config.username(), config.password())
                // 通过 `.globalConfig(builder -> builder` 配置或转换当前链中的结果。
                .globalConfig(builder -> builder
                        // 通过 `.author(config.author())` 配置或转换当前链中的结果。
                        .author(config.author())
                        // 通过 `.disableOpenDir()` 配置或转换当前链中的结果。
                        .disableOpenDir()
                        // 通过 `.outputDir(config.outputDirectory().toString())` 配置或转换当前链中的结果。
                        .outputDir(config.outputDirectory().toString())
                        // 通过 `.dateType(DateType.TIME_PACK)` 配置或转换当前链中的结果。
                        .dateType(DateType.TIME_PACK)
                        // 通过 `.commentDate(LocalDate.now().toString()))` 配置或转换当前链中的结果。
                        .commentDate(LocalDate.now().toString()))
                // 通过 `.packageConfig(builder -> builder` 配置或转换当前链中的结果。
                .packageConfig(builder -> builder
                        // 通过 `.parent(config.parentPackage())` 配置或转换当前链中的结果。
                        .parent(config.parentPackage())
                        // 通过 `.entity("infrastructure.persistence.po")` 配置或转换当前链中的结果。
                        .entity("infrastructure.persistence.po")
                        // 通过 `.mapper("infrastructure.persistence.mapper")` 配置或转换当前链中的结果。
                        .mapper("infrastructure.persistence.mapper")
                        // 通过 `.service("__disabled_service__")` 配置或转换当前链中的结果。
                        .service("__disabled_service__")
                        // 通过 `.serviceImpl("__disabled_service_impl__")` 配置或转换当前链中的结果。
                        .serviceImpl("__disabled_service_impl__")
                        // 通过 `.controller("__disabled_controller__")` 配置或转换当前链中的结果。
                        .controller("__disabled_controller__")
                        // 通过 `.pathInfo(java.util.Map.of(` 配置或转换当前链中的结果。
                        .pathInfo(java.util.Map.of(
                                // 读取输出目录，用于当前调用的参数或返回值。
                                OutputFile.xml, config.outputDirectory().resolve("mapper").toString())))
                // 通过 `.strategyConfig(builder -> builder` 配置或转换当前链中的结果。
                .strategyConfig(builder -> builder
                        // 通过 `.addInclude(config.tables())` 配置或转换当前链中的结果。
                        .addInclude(config.tables())
                        // 通过 `.addTablePrefix("t_")` 配置或转换当前链中的结果。
                        .addTablePrefix("t_")
                        // 通过 `.entityBuilder()` 配置或转换当前链中的结果。
                        .entityBuilder()
                        // 通过 `.enableTableFieldAnnotation()` 配置或转换当前链中的结果。
                        .enableTableFieldAnnotation()
                        // 通过 `.disableSerialVersionUID()` 配置或转换当前链中的结果。
                        .disableSerialVersionUID()
                        // 通过 `.formatFileName("%sPo")` 配置或转换当前链中的结果。
                        .formatFileName("%sPo")
                        // 通过 `.mapperBuilder()` 配置或转换当前链中的结果。
                        .mapperBuilder()
                        // 通过 `.enableMapperAnnotation()` 配置或转换当前链中的结果。
                        .enableMapperAnnotation()
                        // 通过 `.enableBaseResultMap()` 配置或转换当前链中的结果。
                        .enableBaseResultMap()
                        // 通过 `.enableBaseColumnList()` 配置或转换当前链中的结果。
                        .enableBaseColumnList()
                        // 通过 `.formatMapperFileName("%sMapper")` 配置或转换当前链中的结果。
                        .formatMapperFileName("%sMapper")
                        // 通过 `.formatXmlFileName("%sMapper")` 配置或转换当前链中的结果。
                        .formatXmlFileName("%sMapper")
                        // 通过 `.serviceBuilder()` 配置或转换当前链中的结果。
                        .serviceBuilder()
                        // 通过 `.disableService()` 配置或转换当前链中的结果。
                        .disableService()
                        // 通过 `.disableServiceImpl()` 配置或转换当前链中的结果。
                        .disableServiceImpl()
                        // 通过 `.controllerBuilder()` 配置或转换当前链中的结果。
                        .controllerBuilder()
                        // 通过 `.disable())` 配置或转换当前链中的结果。
                        .disable())
                // 通过 `.templateEngine(new FreemarkerTemplateEngine())` 配置或转换当前链中的结果。
                .templateEngine(new FreemarkerTemplateEngine())
                // 通过 `.execute()` 配置或转换当前链中的结果。
                .execute();
    }

    // 声明 Config record 类型，字段与方法由下方结构定义。
    private record Config(
            // 定义记录字段 jdbcUrl（JDBC连接地址），类型为 String。
            String jdbcUrl,
            // 定义记录字段 username（用户名），类型为 String。
            String username,
            // 定义记录字段 password（密码参数），类型为 String。
            String password,
            // 定义记录字段 databaseName（数据库名），类型为 String。
            String databaseName,
            // 定义记录字段 confirmation（confirmation），类型为 String。
            String confirmation,
            // 定义记录字段 author（author），类型为 String。
            String author,
            // 定义记录字段 parentPackage（parentPackage），类型为 String。
            String parentPackage,
            // 定义记录字段 outputDirectory（输出目录），类型为 Path。
            Path outputDirectory,
            // 定义记录字段 tables（待生成表集合），类型为 List<String>。
            List<String> tables,
            // 定义记录字段 allowNonEmptyOutput（allowNonEmptyOutput），类型为 boolean。
            boolean allowNonEmptyOutput) {

        // 读取代码生成器所需的环境变量，解析表集合与输出策略。
        static Config fromEnvironment() {
            // 计算JDBC连接地址（String）：`required("CODEGEN_DB_URL")`。
            String jdbcUrl = required("CODEGEN_DB_URL");
            // 计算用户名（String）：`required("CODEGEN_DB_USER")`。
            String username = required("CODEGEN_DB_USER");
            // 计算密码参数（String）：`required("CODEGEN_DB_PASSWORD")`。
            String password = required("CODEGEN_DB_PASSWORD");
            // 计算数据库名（String）：`value("CODEGEN_DB_NAME", DEFAULT_DB_NAME)`。
            String databaseName = value("CODEGEN_DB_NAME", DEFAULT_DB_NAME);
            // 计算tablesText（String）：`value("CODEGEN_TABLES", String.join(",", P0_TABLES))`。
            String tablesText = value("CODEGEN_TABLES", String.join(",", P0_TABLES));
            // 计算待生成表集合（List<String>）：`Arrays.stream(tablesText.split(",")).map(String::trim).filter((item)->!item.isBlank()).peek(CodeGenerator::va…`。
            List<String> tables = Arrays.stream(tablesText.split(","))
                    // 将每个元素转换为 lambda 或方法引用指定的新结构。
                    .map(String::trim)
                    // 只保留满足当前 lambda 条件的元素。
                    .filter(item -> !item.isBlank())
                    // 传入方法引用 .peek(CodeGenerator::validateTableName)，供当前回调或流操作调用。
                    .peek(CodeGenerator::validateTableName)
                    // 移除相同元素，保持后续结果不重复。
                    .distinct()
                    // 通过 `.collect(Collectors.toList())` 配置或转换当前链中的结果。
                    .collect(Collectors.toList());
            // 创建并返回 Config 结果，字段值由当前表达式给出。
            return new Config(
                    // 将 JDBC连接地址 作为当前调用的后续参数传入。
                    jdbcUrl,
                    // 将 用户名 作为当前调用的后续参数传入。
                    username,
                    // 将 密码参数 作为当前调用的后续参数传入。
                    password,
                    // 将 数据库名 作为当前调用的后续参数传入。
                    databaseName,
                    // 读取可选环境变量，缺失或空白时返回指定默认值。
                    value("CODEGEN_CONFIRM", "NO"),
                    // 读取可选环境变量，缺失或空白时返回指定默认值。
                    value("CODEGEN_AUTHOR", "smart-mall-backend"),
                    // 读取可选环境变量，缺失或空白时返回指定默认值。
                    value("CODEGEN_PARENT_PACKAGE", "com.example.smartmall.generated"),
                    // 通过 `Paths.get(value("CODEGEN_OUTPUT_DIR", DEFAULT_OUTPUT)).toAbsolutePath().normalize(),` 完成当前依赖调用或数据转换。
                    Paths.get(value("CODEGEN_OUTPUT_DIR", DEFAULT_OUTPUT)).toAbsolutePath().normalize(),
                    // 将 待生成表集合 作为当前调用的后续参数传入。
                    tables,
                    // 通过 `Boolean.parseBoolean(value("CODEGEN_ALLOW_NON_EMPTY_OUTPUT", "false")))` 完成当前依赖调用或数据转换。
                    Boolean.parseBoolean(value("CODEGEN_ALLOW_NON_EMPTY_OUTPUT", "false")));
        }

        // 读取必填环境变量；不存在或空白时拒绝继续。
        private static String required(String key) {
            // 计算值（String）：`System.getenv(key)`。
            String value = System.getenv(key);
            // 检查 value == null || value是空白文本；条件满足时拒绝当前输入或状态。
            if (value == null || value.isBlank()) {
                // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
                throw new IllegalArgumentException("Missing required environment variable: " + key);
            }
            // 返回 值，作为当前方法的处理结果。
            return value;
        }

        // 读取可选环境变量，缺失或空白时返回指定默认值。
        private static String value(String key, String fallback) {
            // 计算值（String）：`System.getenv(key)`。
            String value = System.getenv(key);
            // 返回条件判断结果：`value == null || value.isBlank() ? fallback : value`。
            return value == null || value.isBlank() ? fallback : value;
        }
    }

    // 只允许符合规则的小写表名，拒绝异常字符和超长输入。
    private static void validateTableName(String table) {
        // 检查 `!table.matches("[a-z][a-z0-9_]{0,63}")`；条件满足时拒绝当前输入或状态。
        if (!table.matches("[a-z][a-z0-9_]{0,63}")) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Invalid table name: " + table);
        }
    }
}
