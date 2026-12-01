// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 ConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 将指定前缀下的配置绑定到当前类型。
@ConfigurationProperties(prefix = "smart-mall.security.cors")
// 绑定并整理允许跨域访问的来源列表，过滤空白并去重。
public record CorsProperties(List<String> allowedOrigins) {

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public CorsProperties {
        // 把 allowedOrigins未提供 保存到allowedOrigins。
        allowedOrigins = allowedOrigins == null
                // 通过 `? List.of()` 完成当前依赖调用或数据转换。
                ? List.of()
                // 通过 `: allowedOrigins.stream()` 完成当前依赖调用或数据转换。
                : allowedOrigins.stream()
                        // 只保留满足当前 lambda 条件的元素。
                        .filter(origin -> origin != null && !origin.isBlank())
                        // 将每个元素转换为 lambda 或方法引用指定的新结构。
                        .map(String::trim)
                        // 移除相同元素，保持后续结果不重复。
                        .distinct()
                        // 收集当前流的元素为结果列表。
                        .toList();
    }
}
