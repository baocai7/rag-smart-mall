// 声明 com.example.smartmall.architecture 包，归属模块依赖约束测试。
package com.example.smartmall.architecture;

// 静态引入 noClasses，供下方测试断言、请求构造或辅助调用直接使用。
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

// 引入 ClassFileImporter，用于当前实现所需的第三方类型。
import com.tngtech.archunit.core.importer.ClassFileImporter;
// 引入 ArchRule，用于当前实现所需的第三方类型。
import com.tngtech.archunit.lang.ArchRule;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 ModuleBoundary 的实现、边界和失败处理；下方用例给出具体场景。
class ModuleBoundaryTests {

    // 定义 BUSINESS_MODULES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String[] BUSINESS_MODULES = {
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "auth", "file", "catalog", "search", "trade", "fulfillment",
        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
        "knowledge", "rag", "mcp", "support", "admin"
    };

    // 定义 BUSINESS_PACKAGES 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String[] BUSINESS_PACKAGES = java.util.Arrays.stream(BUSINESS_MODULES)
            // 将每个元素转换为 lambda 或方法引用指定的新结构。
            .map(module -> ".." + module + "..")
            // 传入方法引用 .toArray(String[]::new)，供当前回调或流操作调用。
            .toArray(String[]::new);

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 shared 共享模块不反向依赖业务模块。
    void sharedKernelDoesNotDependOnBusinessModules() {
        // 计算rule（ArchRule）：`noClasses().that().resideInAPackage("..shared..").should().dependOnClassesThat().resideInAnyPackage(BUSINESS_…`。
        ArchRule rule = noClasses()
                // 通过 `.that()` 配置或转换当前链中的结果。
                .that()
                // 通过 `.resideInAPackage("..shared..")` 配置或转换当前链中的结果。
                .resideInAPackage("..shared..")
                // 通过 `.should()` 配置或转换当前链中的结果。
                .should()
                // 通过 `.dependOnClassesThat()` 配置或转换当前链中的结果。
                .dependOnClassesThat()
                // 通过 `.resideInAnyPackage(BUSINESS_PACKAGES)` 配置或转换当前链中的结果。
                .resideInAnyPackage(BUSINESS_PACKAGES);

        // 执行当前入口的校验；具体参数见本行。
        rule.check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证共享契约不依赖 Spring 等外部框架。
    void sharedKernelIsFrameworkAgnostic() {
        // 计算rule（ArchRule）：`noClasses().that().resideInAPackage("..shared..").should().dependOnClassesThat().resideInAnyPackage("org.spri…`。
        ArchRule rule = noClasses()
                // 通过 `.that()` 配置或转换当前链中的结果。
                .that()
                // 通过 `.resideInAPackage("..shared..")` 配置或转换当前链中的结果。
                .resideInAPackage("..shared..")
                // 通过 `.should()` 配置或转换当前链中的结果。
                .should()
                // 通过 `.dependOnClassesThat()` 配置或转换当前链中的结果。
                .dependOnClassesThat()
                // 通过 `.resideInAnyPackage(` 配置或转换当前链中的结果。
                .resideInAnyPackage(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "org.springframework..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "jakarta.servlet..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "com.baomidou..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "co.elastic.clients..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "org.springframework.data..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "org.springframework.ai..");

        // 执行当前入口的校验；具体参数见本行。
        rule.check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证领域层不依赖 API、应用适配或基础设施外层。
    void domainDoesNotDependOnOuterLayersOrAdapters() {
        // 计算rule（ArchRule）：`noClasses().that().resideInAPackage("..domain..").should().dependOnClassesThat().resideInAnyPackage("..api.."…`。
        ArchRule rule = noClasses()
                // 通过 `.that()` 配置或转换当前链中的结果。
                .that()
                // 通过 `.resideInAPackage("..domain..")` 配置或转换当前链中的结果。
                .resideInAPackage("..domain..")
                // 通过 `.should()` 配置或转换当前链中的结果。
                .should()
                // 通过 `.dependOnClassesThat()` 配置或转换当前链中的结果。
                .dependOnClassesThat()
                // 通过 `.resideInAnyPackage(` 配置或转换当前链中的结果。
                .resideInAnyPackage(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "..api..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "..application..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "..infrastructure..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "..bootstrap..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "org.springframework..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "jakarta.servlet..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "com.baomidou..",
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "co.elastic.clients..");

        // 通过 `rule.allowEmptyShould(true)` 完成当前依赖调用或数据转换。
        rule.allowEmptyShould(true)
                // 执行当前入口的校验；具体参数见本行。
                .check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 API 层不直接访问基础设施实现。
    void apiDoesNotReachIntoInfrastructure() {
        // 计算rule（ArchRule）：`noClasses().that().resideInAPackage("..api..").should().dependOnClassesThat().resideInAPackage("..infrastruct…`。
        ArchRule rule = noClasses()
                // 通过 `.that()` 配置或转换当前链中的结果。
                .that()
                // 通过 `.resideInAPackage("..api..")` 配置或转换当前链中的结果。
                .resideInAPackage("..api..")
                // 通过 `.should()` 配置或转换当前链中的结果。
                .should()
                // 通过 `.dependOnClassesThat()` 配置或转换当前链中的结果。
                .dependOnClassesThat()
                // 通过 `.resideInAPackage("..infrastructure..")` 配置或转换当前链中的结果。
                .resideInAPackage("..infrastructure..");

        // 通过 `rule.allowEmptyShould(true)` 完成当前依赖调用或数据转换。
        rule.allowEmptyShould(true)
                // 执行当前入口的校验；具体参数见本行。
                .check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证模块间调用只通过约定的应用层边界。
    void modulesOnlyReachOtherModulesThroughApplicationLayer() {
        // 创建imported（var），初始化参数见当前表达式。
        var imported = new ClassFileImporter().importPackages("com.example.smartmall");
        // 逐个处理 BUSINESS_MODULES 中的 sourceModule。
        for (String sourceModule : BUSINESS_MODULES) {
            // 计算forbiddenTargets（String[]）：`java.util.Arrays.stream(BUSINESS_MODULES).filter((targetModule)->!targetModule.equals(sourceModule)).flatMap(…`。
            String[] forbiddenTargets = java.util.Arrays.stream(BUSINESS_MODULES)
                    // 只保留满足当前 lambda 条件的元素。
                    .filter(targetModule -> !targetModule.equals(sourceModule))
                    // 转换各元素后展开嵌套结果，形成单一数据流。
                    .flatMap(targetModule -> java.util.stream.Stream.of(
                            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                            ".." + targetModule + ".api..",
                            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                            ".." + targetModule + ".domain..",
                            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                            ".." + targetModule + ".infrastructure.."))
                    // 传入方法引用 .toArray(String[]::new)，供当前回调或流操作调用。
                    .toArray(String[]::new);

            // 通过 `noClasses()` 完成当前依赖调用或数据转换。
            noClasses()
                    // 通过 `.that()` 配置或转换当前链中的结果。
                    .that()
                    // 通过 `.resideInAPackage(".." + sourceModule + "..")` 配置或转换当前链中的结果。
                    .resideInAPackage(".." + sourceModule + "..")
                    // 通过 `.should()` 配置或转换当前链中的结果。
                    .should()
                    // 通过 `.dependOnClassesThat()` 配置或转换当前链中的结果。
                    .dependOnClassesThat()
                    // 通过 `.resideInAnyPackage(forbiddenTargets)` 配置或转换当前链中的结果。
                    .resideInAnyPackage(forbiddenTargets)
                    // 通过 `.allowEmptyShould(true)` 配置或转换当前链中的结果。
                    .allowEmptyShould(true)
                    // 执行当前入口的校验；具体参数见本行。
                    .check(imported);
        }
    }
}
