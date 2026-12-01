// 声明角色权限所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 Duration：处理业务时间、时区及有效期。
import java.time.Duration;
// 引入 ConfigurationProperties：将外部配置绑定为类型化参数。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 按配置前缀绑定类型化参数，供业务读取有效期或安全策略。
@ConfigurationProperties(prefix = "smart-mall.security.rbac")
// 通过构造器接收角色权限所需依赖，并保存供后续业务调用。
public record RbacProperties(Duration cacheTtl) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public RbacProperties {
        // 若cacheTtl为空，进入此分支处理。
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()) {
            // 抛出 IllegalArgumentException，阻止无效数据或失败状态继续处理。
            throw new IllegalArgumentException("RBAC cache TTL must be positive");
        }
    }
}
