package com.example.smartmall.codegen;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.OutputFile;
import com.baomidou.mybatisplus.generator.config.rules.DateType;
import com.baomidou.mybatisplus.generator.engine.FreemarkerTemplateEngine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Development-only generator. It intentionally generates persistence skeletons
 * only; it never creates controllers, services, domain objects, or business SQL.
 */
public final class CodeGenerator {

    private static final String DEFAULT_DB_NAME = "rag_smart_mall";
    private static final String DEFAULT_OUTPUT = "target/generated-sources";
    private static final List<String> P0_TABLES = List.of(
            "sys_user", "sys_role", "sys_permission", "sys_user_role", "sys_role_permission",
            "sys_auth_session", "sys_user_address", "sys_file_object",
            "mall_category", "mall_brand", "mall_product", "mall_product_media", "mall_sku",
            "mall_cart", "mall_cart_item", "mall_warehouse", "mall_inventory", "mall_inventory_log",
            "mall_order", "mall_order_address", "mall_order_item", "mall_order_status_log",
            "mall_payment_intent", "mall_payment_attempt", "mall_payment_callback",
            "ai_knowledge_source", "ai_knowledge_version", "ai_knowledge_chunk",
            "ai_chat_session", "ai_chat_message", "ai_message_citation", "ai_trace",
            "ai_retrieval_hit", "ai_model_profile", "ai_prompt_template", "ai_prompt_version",
            "sys_config", "sys_audit_log", "ops_outbox_event", "ops_index_job"
    );

    private CodeGenerator() {
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.fromEnvironment();
        validate(config);
        verifyDatabase(config);
        generate(config);
        System.out.printf("Generated persistence skeletons for %d table(s) into %s%n",
                config.tables().size(), config.outputDirectory());
    }

    private static void validate(Config config) throws IOException {
        if (!"YES".equals(config.confirmation())) {
            throw new IllegalStateException("Refusing to generate. Set CODEGEN_CONFIRM=YES explicitly.");
        }
        if (config.tables().isEmpty()) {
            throw new IllegalArgumentException("No tables selected. Set CODEGEN_TABLES explicitly.");
        }
        if (!Files.exists(config.outputDirectory())) {
            Files.createDirectories(config.outputDirectory());
        }
        try (var files = Files.list(config.outputDirectory())) {
            if (files.findAny().isPresent() && !config.allowNonEmptyOutput()) {
                throw new IllegalStateException("Output directory is not empty: "
                        + config.outputDirectory() + ". Use a new directory or set CODEGEN_ALLOW_NON_EMPTY_OUTPUT=true.");
            }
        }
        if (config.outputDirectory().normalize().toString().contains("src/main")) {
            throw new IllegalStateException("Refusing to write directly into src/main. Use target/generated-sources first.");
        }
    }

    private static void verifyDatabase(Config config) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                config.jdbcUrl(), config.username(), config.password());
             Statement statement = connection.createStatement()) {
            String databaseName;
            try (ResultSet result = statement.executeQuery("SELECT DATABASE()")) {
                if (!result.next()) {
                    throw new IllegalStateException("Could not resolve current database.");
                }
                databaseName = result.getString(1);
            }
            if (!config.databaseName().equals(databaseName)) {
                throw new IllegalStateException("Connected to database '" + databaseName
                        + "', expected '" + config.databaseName() + "'.");
            }
            if (!tableExists(statement, "flyway_schema_history")) {
                throw new IllegalStateException("Flyway history table is missing; migrate the database first.");
            }
            Set<String> missing = new LinkedHashSet<>();
            for (String table : config.tables()) {
                if (!tableExists(statement, table)) {
                    missing.add(table);
                }
            }
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Selected table(s) do not exist: " + missing);
            }
            System.out.printf("Database verified: %s; Flyway history present; tables=%d%n",
                    databaseName, config.tables().size());
        }
    }

    private static boolean tableExists(Statement statement, String table) throws SQLException {
        String escaped = table.replace("'", "''");
        try (ResultSet result = statement.executeQuery(
                "SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = '"
                        + escaped + "' LIMIT 1")) {
            return result.next();
        }
    }

    private static void generate(Config config) {
        FastAutoGenerator.create(config.jdbcUrl(), config.username(), config.password())
                .globalConfig(builder -> builder
                        .author(config.author())
                        .disableOpenDir()
                        .outputDir(config.outputDirectory().toString())
                        .dateType(DateType.TIME_PACK)
                        .commentDate(LocalDate.now().toString()))
                .packageConfig(builder -> builder
                        .parent(config.parentPackage())
                        .entity("infrastructure.persistence.po")
                        .mapper("infrastructure.persistence.mapper")
                        .service("__disabled_service__")
                        .serviceImpl("__disabled_service_impl__")
                        .controller("__disabled_controller__")
                        .pathInfo(java.util.Map.of(
                                OutputFile.xml, config.outputDirectory().resolve("mapper").toString())))
                .strategyConfig(builder -> builder
                        .addInclude(config.tables())
                        .addTablePrefix("t_")
                        .entityBuilder()
                        .enableTableFieldAnnotation()
                        .disableSerialVersionUID()
                        .formatFileName("%sPo")
                        .mapperBuilder()
                        .enableMapperAnnotation()
                        .enableBaseResultMap()
                        .enableBaseColumnList()
                        .formatMapperFileName("%sMapper")
                        .formatXmlFileName("%sMapper")
                        .serviceBuilder()
                        .disableService()
                        .disableServiceImpl()
                        .controllerBuilder()
                        .disable())
                .templateEngine(new FreemarkerTemplateEngine())
                .execute();
    }

    private record Config(
            String jdbcUrl,
            String username,
            String password,
            String databaseName,
            String confirmation,
            String author,
            String parentPackage,
            Path outputDirectory,
            List<String> tables,
            boolean allowNonEmptyOutput) {

        static Config fromEnvironment() {
            String jdbcUrl = required("CODEGEN_DB_URL");
            String username = required("CODEGEN_DB_USER");
            String password = required("CODEGEN_DB_PASSWORD");
            String databaseName = value("CODEGEN_DB_NAME", DEFAULT_DB_NAME);
            String tablesText = value("CODEGEN_TABLES", String.join(",", P0_TABLES));
            List<String> tables = Arrays.stream(tablesText.split(","))
                    .map(String::trim)
                    .filter(item -> !item.isBlank())
                    .peek(CodeGenerator::validateTableName)
                    .distinct()
                    .collect(Collectors.toList());
            return new Config(
                    jdbcUrl,
                    username,
                    password,
                    databaseName,
                    value("CODEGEN_CONFIRM", "NO"),
                    value("CODEGEN_AUTHOR", "smart-mall-backend"),
                    value("CODEGEN_PARENT_PACKAGE", "com.example.smartmall.generated"),
                    Paths.get(value("CODEGEN_OUTPUT_DIR", DEFAULT_OUTPUT)).toAbsolutePath().normalize(),
                    tables,
                    Boolean.parseBoolean(value("CODEGEN_ALLOW_NON_EMPTY_OUTPUT", "false")));
        }

        private static String required(String key) {
            String value = System.getenv(key);
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("Missing required environment variable: " + key);
            }
            return value;
        }

        private static String value(String key, String fallback) {
            String value = System.getenv(key);
            return value == null || value.isBlank() ? fallback : value;
        }
    }

    private static void validateTableName(String table) {
        if (!table.matches("[a-z][a-z0-9_]{0,63}")) {
            throw new IllegalArgumentException("Invalid table name: " + table);
        }
    }
}
