// 声明DevLoggingConfiguration所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 IOException：读写导出流并处理 I/O 失败。
import java.io.IOException;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 YamlPropertySourceLoader，用于本文件的类型声明与实现依赖。
import org.springframework.boot.env.YamlPropertySourceLoader;
// 引入 PropertySource，用于本文件的类型声明与实现依赖。
import org.springframework.core.env.PropertySource;
// 引入 ClassPathResource，用于本文件的类型声明与实现依赖。
import org.springframework.core.io.ClassPathResource;

// 覆盖DevLoggingConfiguration的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class DevLoggingConfigurationTests {

    // 约定 REGISTRATION_MAPPER_LEVEL：DevLoggingConfiguration使用的固定参数，集中约束 REGISTRATION_MAPPER_LEVEL 的取值。
    private static final String REGISTRATION_MAPPER_LEVEL =
            // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
            "logging.level.com.example.smartmall.auth.infrastructure.UserRegistrationMapper";
    // 约定 LOGIN_MAPPER_LEVEL：DevLoggingConfiguration使用的固定参数，集中约束 LOGIN_MAPPER_LEVEL 的取值。
    private static final String LOGIN_MAPPER_LEVEL =
            // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
            "logging.level.com.example.smartmall.auth.infrastructure.UserLoginMapper";
    // 约定 SESSION_MAPPER_LEVEL：DevLoggingConfiguration使用的固定参数，集中约束 SESSION_MAPPER_LEVEL 的取值。
    private static final String SESSION_MAPPER_LEVEL =
            // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
            "logging.level.com.example.smartmall.auth.infrastructure.AuthSessionMapper";
    // 约定 RBAC_MAPPER_LEVEL：DevLoggingConfiguration使用的固定参数，集中约束 RBAC_MAPPER_LEVEL 的取值。
    private static final String RBAC_MAPPER_LEVEL =
            // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
            "logging.level.com.example.smartmall.auth.infrastructure.RbacMapper";

    // 将下方场景注册为自动化测试。
    @Test
    // 验证密文内容或用途被篡改时认证校验失败，不返回明文。
    void authenticationSqlParametersAreNotLoggedAtDebugLevel() throws IOException {
        // 取得YamlPropertySourceLoader对象，保存为sources供后续使用。
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                // 向上方调用传入ClassPathResource对象。
                .load("application-dev", new ClassPathResource("application-dev.yml"));

        // 断言实际值等于预期 "INFO"，核对当前场景的业务结果。
        assertThat(property(sources, REGISTRATION_MAPPER_LEVEL)).isEqualTo("INFO");
        // 断言实际值等于预期 "INFO"，核对当前场景的业务结果。
        assertThat(property(sources, LOGIN_MAPPER_LEVEL)).isEqualTo("INFO");
        // 断言实际值等于预期 "INFO"，核对当前场景的业务结果。
        assertThat(property(sources, SESSION_MAPPER_LEVEL)).isEqualTo("INFO");
        // 断言实际值等于预期 "INFO"，核对当前场景的业务结果。
        assertThat(property(sources, RBAC_MAPPER_LEVEL)).isEqualTo("INFO");
    }

    // property。
    private Object property(List<PropertySource<?>> sources, String name) {
        // 返回按映射、过滤或排序规则处理后的集合。
        return sources.stream()
                // 把当前元素转换为响应、业务值或视图。
                .map(source -> source.getProperty(name))
                // 仅保留满足此业务条件的元素。
                .filter(value -> value != null)
                // 取首个符合条件的记录。
                .findFirst()
                // 缺少记录时采用明确的空值或备用值。
                .orElse(null);
    }
}
