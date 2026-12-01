// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 CorsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入 SecuritySecretsProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.security.SecuritySecretsProperties;
// 引入 MinioProperties，用于项目内模块类型。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 Arrays，用于集合、空值包装或通用工具。
import java.util.Arrays;
// 引入 SmartInitializingSingleton，用于Spring 框架组件与集成接口。
import org.springframework.beans.factory.SmartInitializingSingleton;
// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;
// 引入 Profile，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Profile;
// 引入 Environment，用于Spring 框架组件与集成接口。
import org.springframework.core.env.Environment;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 仅在指定环境启用当前配置或组件。
@Profile({"staging", "prod"})
// 在 staging/prod 环境启动时执行安全配置校验，避免缺少配置仍继续启动。
public class DeploymentSafetyConfiguration {

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 注册所有单例完成初始化后执行的校验回调，启动时核验当前部署配置。
    SmartInitializingSingleton deploymentSafetyValidator(
            // 接收Spring环境配置参数（Environment），供当前方法处理。
            Environment environment,
            // 接收部署资源参数（DeploymentResourceProperties），供当前方法处理。
            DeploymentResourceProperties resources,
            // 接收安全配置参数（SecuritySecretsProperties），供当前方法处理。
            SecuritySecretsProperties secrets,
            // 接收跨域配置参数（CorsProperties），供当前方法处理。
            CorsProperties cors,
            // 接收对象存储配置参数（MinioProperties），供当前方法处理。
            MinioProperties minio) {
        // 返回 `()->DeploymentSafetyValidator.validate(activeDeploymentProfile(environment), resources, secrets, cors, minio)`，作为当前方法的处理结果。
        return () -> DeploymentSafetyValidator.validate(
                // 从活动配置中查找 staging/prod 环境，用于部署安全检查。
                activeDeploymentProfile(environment), resources, secrets, cors, minio);
    }

    // 从活动配置中查找 staging/prod 环境，用于部署安全检查。
    private String activeDeploymentProfile(Environment environment) {
        // 返回条件判断结果：`Arrays.stream(environment.getActiveProfiles()).filter((profile)->profile.equals("staging") || profile.equals(…`。
        return Arrays.stream(environment.getActiveProfiles())
                // 只保留 staging 或 prod 活动环境，排除其他环境名称。
                .filter(profile -> profile.equals("staging") || profile.equals("prod"))
                // 使用第一个符合部署环境要求的活动配置。
                .findFirst()
                // 没有匹配部署环境时拒绝继续启动。
                .orElseThrow(() -> new IllegalStateException("staging or prod profile is required"));
    }
}
