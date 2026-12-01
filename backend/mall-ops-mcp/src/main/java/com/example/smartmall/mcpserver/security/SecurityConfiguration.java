// 声明 com.example.smartmall.mcpserver.security 包，归属安全配置与认证适配。
package com.example.smartmall.mcpserver.security;

// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;
// 引入 HttpSecurity，用于Spring 框架组件与集成接口。
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
// 引入 AbstractHttpConfigurer，用于Spring 框架组件与集成接口。
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
// 引入 SessionCreationPolicy，用于Spring 框架组件与集成接口。
import org.springframework.security.config.http.SessionCreationPolicy;
// 引入 UserDetailsService，用于Spring 框架组件与集成接口。
import org.springframework.security.core.userdetails.UserDetailsService;
// 引入 InMemoryUserDetailsManager，用于Spring 框架组件与集成接口。
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
// 引入 SecurityFilterChain，用于Spring 框架组件与集成接口。
import org.springframework.security.web.SecurityFilterChain;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 配置独立 MCP 服务的无状态安全过滤器链；仅公开健康信息，服务认证就绪前拒绝其他访问。
public class SecurityConfiguration {

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 组装 MCP 服务访问策略：健康检查可公开访问，其余请求按当前实现拒绝。
    SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http) throws Exception {
        // 返回 `http.csrf(AbstractHttpConfigurer::disable).httpBasic(AbstractHttpConfigurer::disable).formLogin(AbstractHttpC…`，作为当前方法的处理结果。
        return http
                // 关闭默认 CSRF 处理；当前独立服务仅放行健康信息，其余请求仍由默认拒绝规则阻止。
                .csrf(AbstractHttpConfigurer::disable)
                // 关闭 HTTP Basic 认证，避免启用额外凭证入口。
                .httpBasic(AbstractHttpConfigurer::disable)
                // 关闭默认表单登录，登录由项目认证接口实现。
                .formLogin(AbstractHttpConfigurer::disable)
                // 关闭框架默认退出入口，由业务接口管理令牌与 Cookie。
                .logout(AbstractHttpConfigurer::disable)
                // 配置会话创建规则，下一项明确使用无状态模式。
                .sessionManagement(session ->
                        // 指定无状态会话策略，不用服务器 HTTP Session 保存认证。
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 开始按路径与请求方法配置下方授权规则。
                .authorizeHttpRequests(requests -> requests
                        // 选择接下来授权规则适用的请求方法与路径。
                        .requestMatchers(
                                // 列出当前路由规则适用的具体请求路径模式。
                                "/actuator/health",
                                // 列出当前路由规则适用的具体请求路径模式。
                                "/actuator/health/**",
                                // 列出当前路由规则适用的具体请求路径模式。
                                "/actuator/info")
                        // 允许前面匹配到的路由匿名访问。
                        .permitAll()
                        // 匹配尚未被前面规则覆盖的全部请求。
                        .anyRequest()
                        // 拒绝前面匹配到的请求，形成默认拒绝的访问边界。
                        .denyAll())
                // 根据前面配置创建最终对象，并结束当前构建链。
                .build();
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 注册空用户服务，避免 Spring Boot 自动生成开发用默认用户。
    UserDetailsService emptyUserDetailsService() {
        // 创建并返回 InMemoryUserDetailsManager 结果，字段值由当前表达式给出。
        return new InMemoryUserDetailsManager();
    }
}
