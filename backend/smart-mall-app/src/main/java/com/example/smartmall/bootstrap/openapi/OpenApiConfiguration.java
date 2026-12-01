// 声明 com.example.smartmall.bootstrap.openapi 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap.openapi;

// 引入 ApiPaths，用于项目内模块类型。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 Components，用于当前实现所需的第三方类型。
import io.swagger.v3.oas.models.Components;
// 引入 OpenAPI，用于当前实现所需的第三方类型。
import io.swagger.v3.oas.models.OpenAPI;
// 引入 Info，用于当前实现所需的第三方类型。
import io.swagger.v3.oas.models.info.Info;
// 引入 SecurityScheme，用于当前实现所需的第三方类型。
import io.swagger.v3.oas.models.security.SecurityScheme;
// 引入 GroupedOpenApi，用于当前实现所需的第三方类型。
import org.springdoc.core.models.GroupedOpenApi;
// 引入 Value，用于Spring 框架组件与集成接口。
import org.springframework.beans.factory.annotation.Value;
// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 定义 OpenAPI 元信息，以及消费者、管理端、内部接口的文档分组。
public class OpenApiConfiguration {

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 创建商城 API 文档元信息，设置名称和版本。
    OpenAPI smartMallOpenApi(@Value("${info.app.version}") String version) {
        // 创建并返回 OpenAPI 结果，字段值由当前表达式给出。
        return new OpenAPI()
                // 通过 `.info(new Info()` 配置或转换当前链中的结果。
                .info(new Info()
                        // 通过 `.title("Smart Mall API")` 配置或转换当前链中的结果。
                        .title("Smart Mall API")
                        // 通过 `.version(version)` 配置或转换当前链中的结果。
                        .version(version)
                        // 通过 `.description("RAG Smart Mall backend contract"))` 配置或转换当前链中的结果。
                        .description("RAG Smart Mall backend contract"))
                // 通过 `.components(new Components().addSecuritySchemes(` 配置或转换当前链中的结果。
                .components(new Components().addSecuritySchemes(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "bearerAuth",
                        // 通过 `new SecurityScheme()` 完成当前依赖调用或数据转换。
                        new SecurityScheme()
                                // 通过 `.type(SecurityScheme.Type.HTTP)` 配置或转换当前链中的结果。
                                .type(SecurityScheme.Type.HTTP)
                                // 通过 `.scheme("bearer")` 配置或转换当前链中的结果。
                                .scheme("bearer")
                                // 通过 `.bearerFormat("JWT")))` 配置或转换当前链中的结果。
                                .bearerFormat("JWT")));
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 声明消费者接口文档分组并按路径匹配。
    GroupedOpenApi consumerApi() {
        // 返回 `GroupedOpenApi.builder().group("consumer").pathsToMatch(ApiPaths.BASE + "/**").pathsToExclude(ApiPaths.ADMIN …`，作为当前方法的处理结果。
        return GroupedOpenApi.builder()
                // 通过 `.group("consumer")` 配置或转换当前链中的结果。
                .group("consumer")
                // 通过 `.pathsToMatch(ApiPaths.BASE + "/**")` 配置或转换当前链中的结果。
                .pathsToMatch(ApiPaths.BASE + "/**")
                // 通过 `.pathsToExclude(ApiPaths.ADMIN + "/**", ApiPaths.INTERNAL + "/**")` 配置或转换当前链中的结果。
                .pathsToExclude(ApiPaths.ADMIN + "/**", ApiPaths.INTERNAL + "/**")
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 声明管理接口文档分组并按路径匹配。
    GroupedOpenApi adminApi() {
        // 返回 `GroupedOpenApi.builder().group("admin").pathsToMatch(ApiPaths.ADMIN + "/**").build()`，作为当前方法的处理结果。
        return GroupedOpenApi.builder()
                // 通过 `.group("admin")` 配置或转换当前链中的结果。
                .group("admin")
                // 通过 `.pathsToMatch(ApiPaths.ADMIN + "/**")` 配置或转换当前链中的结果。
                .pathsToMatch(ApiPaths.ADMIN + "/**")
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 声明内部接口文档分组并按路径匹配。
    GroupedOpenApi internalApi() {
        // 返回 `GroupedOpenApi.builder().group("internal").pathsToMatch(ApiPaths.INTERNAL + "/**").build()`，作为当前方法的处理结果。
        return GroupedOpenApi.builder()
                // 通过 `.group("internal")` 配置或转换当前链中的结果。
                .group("internal")
                // 通过 `.pathsToMatch(ApiPaths.INTERNAL + "/**")` 配置或转换当前链中的结果。
                .pathsToMatch(ApiPaths.INTERNAL + "/**")
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();
    }
}
