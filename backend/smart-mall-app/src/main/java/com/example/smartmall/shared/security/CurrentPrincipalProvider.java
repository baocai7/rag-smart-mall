// 声明 com.example.smartmall.shared.security 包，归属安全配置与认证适配。
package com.example.smartmall.shared.security;

// 引入 Optional，用于集合、空值包装或通用工具。
import java.util.Optional;

// 让业务层通过共享接口获取当前身份，避免直接依赖 Spring Security。
public interface CurrentPrincipalProvider {

    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    Optional<CurrentPrincipal> current();
}
