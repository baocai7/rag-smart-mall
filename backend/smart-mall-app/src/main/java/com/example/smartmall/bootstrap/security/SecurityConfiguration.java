package com.example.smartmall.bootstrap.security;

import com.example.smartmall.auth.domain.LoginPolicy;
import com.example.smartmall.auth.domain.MobileProtector;
import com.example.smartmall.auth.domain.SensitiveTextProtector;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.infrastructure.AesGcmMobileProtector;
import com.example.smartmall.auth.infrastructure.AesGcmSensitiveTextProtector;
import com.example.smartmall.auth.infrastructure.HmacSha256ValueHasher;
import com.example.smartmall.auth.infrastructure.LoginSecurityProperties;
import com.example.smartmall.shared.api.ApiHeaders;
import com.example.smartmall.shared.trace.TraceContext;
import java.security.SecureRandom;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain applicationSecurityFilterChain(
            HttpSecurity http,
            RestAccessDeniedHandler accessDeniedHandler,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            CorsConfigurationSource corsConfigurationSource,
            CookieEndpointCsrfFilter cookieEndpointCsrfFilter,
            RbacJwtAuthenticationConverter authenticationConverter) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frameOptions -> frameOptions.deny())
                        .referrerPolicy(referrerPolicy -> referrerPolicy
                                .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions ->
                        exceptions
                                .authenticationEntryPoint(authenticationEntryPoint)
                                .accessDeniedHandler(accessDeniedHandler))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authenticationConverter))
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(cookieEndpointCsrfFilter, BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info")
                        .permitAll()
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/dictionaries/*/items")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/categories")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/brands")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/products")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/search/products")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/products/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/files/*/content")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/categories")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/categories")
                        .authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/categories/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/admin/categories/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/brands")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/brands")
                        .authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/brands/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/admin/brands/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/attributes")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/attributes")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/products")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/products/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/products")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/files/product-media/failed")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/files/product-media")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/files/*/recovery")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/products/*/skus")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/products/*/media")
                        .authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/products/*/status")
                        .authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/admin/products/*/skus/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/admin/products/*/media/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/admin/products/*/skus/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/admin/products/*/media/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/products/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/files/*/content")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/warehouses")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/inventory")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/inventory/**")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/admin/inventory/*/adjustments")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/fulfillment/orders")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/admin/fulfillment/orders/*/warehouses/*/claim")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/admin/fulfillment/shipments/*/ship")
                                .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/admin/fulfillment/shipments/*/events")
                                .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/admin/fulfillment/shipments/*/mock-events")
                                .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/categories/*/attributes")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/categories/*/attributes")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/knowledge/uploads", "/api/v1/admin/knowledge/uploads/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/knowledge/uploads/*/cleanup")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/knowledge/sources")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/knowledge/sources/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/knowledge/sources")
                        .authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/admin/knowledge/sources/*/product")
                        .authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/knowledge/sources/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/admin/knowledge/sources/*/status")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/knowledge/versions")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/knowledge/sources/*/versions")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/knowledge/versions/*/chunks/preview",
                                "/api/v1/admin/knowledge/jobs",
                                "/api/v1/admin/knowledge/jobs/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/admin/knowledge/versions/*/publish",
                                "/api/v1/admin/knowledge/versions/*/disable",
                                "/api/v1/admin/knowledge/versions/*/rollback",
                                "/api/v1/admin/knowledge/versions/*/publish/result",
                                "/api/v1/admin/knowledge/versions/*/disable/result",
                                "/api/v1/admin/knowledge/versions/*/rollback/result",
                                "/api/v1/admin/knowledge/jobs/*/retry")
                        .authenticated()
                        .requestMatchers("/api/v1/admin/cs/faqs", "/api/v1/admin/cs/faqs/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/cs/conversations")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/dashboard")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/catalog/index-rebuilds",
                                "/api/v1/admin/catalog/index-rebuilds/preview",
                                "/api/v1/admin/catalog/index-repairs/preview",
                                "/api/v1/admin/catalog/index-cleanup-candidates",
                                "/api/v1/admin/catalog/index-cleanups",
                                "/api/v1/admin/catalog/index-cleanups/*",
                                "/api/v1/admin/catalog/index-cleanups/*/reconciliation-preview",
                                "/api/v1/admin/catalog/index-rebuilds/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/admin/catalog/index-rebuilds",
                                "/api/v1/admin/catalog/index-repairs",
                                "/api/v1/admin/catalog/index-cleanups",
                                "/api/v1/admin/catalog/index-cleanups/*/cancel",
                                "/api/v1/admin/catalog/index-cleanups/*/resume",
                                "/api/v1/admin/catalog/index-cleanups/*/reconcile",
                                "/api/v1/admin/catalog/index-rebuilds/*/cancel",
                                "/api/v1/admin/catalog/index-rebuilds/*/publish")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/catalog/products/*/index-diagnostic")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/catalog/products/*/index-repairs",
                                "/api/v1/admin/catalog/products/*/index-repairs/*")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/admin/catalog/products/*/index-repairs",
                                "/api/v1/admin/catalog/products/*/index-repairs/*/cancel",
                                "/api/v1/admin/catalog/products/*/index-repairs/*/publish")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/catalog/index-jobs")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/catalog/index-jobs/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/catalog/index-jobs/*/retry")
                        .authenticated()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me")
                        .authenticated()
                        .requestMatchers("/api/v1/cart", "/api/v1/cart/**")
                        .authenticated()
                        .requestMatchers("/api/v1/checkout-previews")
                        .authenticated()
                        .requestMatchers("/api/v1/orders", "/api/v1/orders/**")
                        .authenticated()
                        .requestMatchers("/api/v1/payments", "/api/v1/payments/**")
                        .authenticated()
                        .requestMatchers(
                                "/api/v1/users/me/addresses",
                                "/api/v1/users/me/addresses/**")
                        .authenticated()
                        .requestMatchers("/api/v1/users/me", "/api/v1/users/me/")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/assistant/sessions")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/assistant/feedback")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/assistant/sessions/*/guide-state")
                        .permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/assistant/sessions/*/guide-state")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/assistant/sessions/*/guide-state/reset")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/assistant/sessions/*/guide-proposals",
                                "/api/v1/assistant/sessions/*/guide-proposals/confirm")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/assistant/sessions",
                                "/api/v1/assistant/sessions/*/messages")
                        .permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/assistant/sessions/*")
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/assistant/chat/stream")
                                .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/assistant/chat/stream/*/replay")
                                .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/assistant/capabilities")
                                .permitAll()
                        .requestMatchers("/api/v1/assistant/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/admin/users/*/roles")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/health")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/model-budget")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/model-call-budget-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/model-call-budget-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/chat-timeout-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/chat-timeout-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/assistant-entry-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/assistant-entry-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/assistant-request-rate-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/assistant-request-rate-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/answer-citation-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/answer-citation-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/order-payment-retention-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/order-payment-retention-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/platform/knowledge-retrieval-settings")
                        .authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/admin/platform/knowledge-retrieval-settings")
                        .authenticated()
                        .requestMatchers("/api/v1/admin/ai", "/api/v1/admin/ai/**")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/mcp/tools")
                        .authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/admin/catalog/search-analytics",
                                "/api/v1/admin/catalog/search-analytics/**")
                        .authenticated()
                        .requestMatchers("/api/v1/admin/platform/audit-logs", "/api/v1/admin/platform/audit-logs/**")
                        .authenticated()
                        .requestMatchers("/api/v1/admin/platform/alerts", "/api/v1/admin/platform/alerts/**")
                        .authenticated()
                        .anyRequest()
                        .denyAll())
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Last-Event-ID",
                TraceContext.HEADER_NAME,
                ApiHeaders.IDEMPOTENCY_KEY,
                ApiHeaders.CSRF_TOKEN));
        configuration.setExposedHeaders(List.of(
                TraceContext.HEADER_NAME,
                ApiHeaders.IDEMPOTENT_REPLAYED,
                "X-Assistant-Message-Id",
                "X-Assistant-Trace-Id",
                "Retry-After"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    UserDetailsService emptyUserDetailsService() {
        return new InMemoryUserDetailsManager();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    MobileProtector mobileProtector(
            SecuritySecretsProperties secrets,
            SensitiveValueHasher sensitiveValueHasher,
            SecureRandom secureRandom) {
        return new AesGcmMobileProtector(
                secrets.piiEncryptionKey(),
                sensitiveValueHasher,
                secureRandom);
    }

    @Bean
    SensitiveTextProtector sensitiveTextProtector(
            SecuritySecretsProperties secrets,
            SecureRandom secureRandom) {
        return new AesGcmSensitiveTextProtector(secrets.piiEncryptionKey(), secureRandom);
    }

    @Bean
    SensitiveValueHasher sensitiveValueHasher(SecuritySecretsProperties secrets) {
        return new HmacSha256ValueHasher(secrets.piiHmacKey());
    }

    @Bean
    LoginPolicy loginPolicy(LoginSecurityProperties properties) {
        return new LoginPolicy(
                properties.maxFailures(),
                properties.failureWindow(),
                properties.lockDuration(),
                properties.ipMaxAttempts(),
                properties.accountMaxAttempts(),
                properties.rateWindow());
    }
}
