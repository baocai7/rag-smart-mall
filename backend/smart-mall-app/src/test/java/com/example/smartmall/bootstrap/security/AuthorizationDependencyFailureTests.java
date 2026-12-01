// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 catchThrowable，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.catchThrowable;
// 静态引入 mock，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.mock;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;

// 引入 RbacService，用于项目内模块类型。
import com.example.smartmall.auth.application.RbacService;
// 引入 ApiErrorWriter，用于项目内模块类型。
import com.example.smartmall.bootstrap.web.ApiErrorWriter;
// 引入 ErrorHttpStatusMapper，用于项目内模块类型。
import com.example.smartmall.bootstrap.web.ErrorHttpStatusMapper;
// 引入 ObjectMapper，用于JSON 序列化与读取。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Stream，用于集合、空值包装或通用工具。
import java.util.stream.Stream;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest，用于JUnit 测试生命周期。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 MethodSource，用于JUnit 测试生命周期。
import org.junit.jupiter.params.provider.MethodSource;
// 引入 DataAccessResourceFailureException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 RecoverableDataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.RecoverableDataAccessException;
// 引入 MockHttpServletRequest，用于Spring 框架组件与集成接口。
import org.springframework.mock.web.MockHttpServletRequest;
// 引入 MockHttpServletResponse，用于Spring 框架组件与集成接口。
import org.springframework.mock.web.MockHttpServletResponse;
// 引入 BadCredentialsException，用于Spring 框架组件与集成接口。
import org.springframework.security.authentication.BadCredentialsException;
// 引入 Jwt，用于Spring 框架组件与集成接口。
import org.springframework.security.oauth2.jwt.Jwt;
// 引入 CannotCreateTransactionException，用于Spring 框架组件与集成接口。
import org.springframework.transaction.CannotCreateTransactionException;

// 验证 AuthorizationDependencyFailure 的实现、边界和失败处理；下方用例给出具体场景。
class AuthorizationDependencyFailureTests {
    // 定义 JSON 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    // 按参数源多次执行当前测试场景。
    @ParameterizedTest
    // 使用指定方法生成参数化测试输入。
    @MethodSource("databaseFailures")
    // 验证 JWT 校验后的授权数据库故障返回脱敏且可重试的 503。
    void databaseFailureAfterJwtValidationGetsSanitizedRetryable503(RuntimeException databaseFailure) throws Exception {
        // 创建rbac的模拟依赖，供测试控制返回值和检查调用。
        var rbac = mock(RbacService.class);
        // 配置依赖桩抛出指定异常，用于验证故障分支。
        when(rbac.findActiveAuthorization(42L)).thenThrow(databaseFailure);
        // 计算jwt（var）：`Jwt.withTokenValue("synthetic").header("alg", "RS256").subject("42").build()`。
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "RS256").subject("42").build();
        // 创建failure（var），初始化参数见当前表达式。
        var failure = catchThrowable(() -> new RbacJwtAuthenticationConverter(rbac).convert(jwt));
        // 开始校验实际结果 failure).isInstanceOf(AuthorizationDependencyUnavailableException.class).hasNoCause()，后续链式断言给出期望。
        assertThat(failure).isInstanceOf(AuthorizationDependencyUnavailableException.class).hasNoCause();
        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = new MockHttpServletResponse();
        // 组装认证异常响应入口及其序列化依赖。
        entryPoint().commence(new MockHttpServletRequest(), response,
                // 将 `(AuthorizationDependencyUnavailableException) failure)` 作为当前调用的后续参数传入。
                (AuthorizationDependencyUnavailableException) failure);
        // 开始校验实际结果 response.getStatus()).isEqualTo(503)，后续链式断言给出期望。
        assertThat(response.getStatus()).isEqualTo(503);
        // 开始校验实际结果 response.getHeader("Retry-After")).isEqualTo("1")，后续链式断言给出期望。
        assertThat(response.getHeader("Retry-After")).isEqualTo("1");
        // 开始校验实际结果 response.getHeader("Cache-Control")).isEqualTo("no-store")，后续链式断言给出期望。
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        // 开始校验实际结果 JSON.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("ERR-009")，后续链式断言给出期望。
        assertThat(JSON.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("ERR-009");
        // 开始校验实际结果 response.getContentAsString()).doesNotContain("private-host", "synthetic-secret", "jdbc:")，后续链式断言给出期望。
        assertThat(response.getContentAsString()).doesNotContain("private-host", "synthetic-secret", "jdbc:");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证非法凭证仍返回 401，不按依赖故障重试认证。
    void invalidCredentialsRemain401WithoutRetryingAuthentication() throws Exception {
        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = new MockHttpServletResponse();
        // 组装认证异常响应入口及其序列化依赖。
        entryPoint().commence(new MockHttpServletRequest(), response, new BadCredentialsException("invalid"));
        // 开始校验实际结果 response.getStatus()).isEqualTo(401)，后续链式断言给出期望。
        assertThat(response.getStatus()).isEqualTo(401);
        // 开始校验实际结果 response.getHeader("Retry-After")).isNull()，后续链式断言给出期望。
        assertThat(response.getHeader("Retry-After")).isNull();
        // 开始校验实际结果 JSON.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("ERR-004")，后续链式断言给出期望。
        assertThat(JSON.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("ERR-004");
    }

    // 生成不同数据库故障的参数化测试输入。
    private static Stream<RuntimeException> databaseFailures() {
        // 计算diagnostic（String）：`"jdbc:mysql://private-host failed password=synthetic-secret"`。
        String diagnostic = "jdbc:mysql://private-host failed password=synthetic-secret";
        // 返回 `Stream.of(new DataAccessResourceFailureException(diagnostic), new RecoverableDataAccessException(diagnostic),…`，作为当前方法的处理结果。
        return Stream.of(new DataAccessResourceFailureException(diagnostic),
                // 通过 `new RecoverableDataAccessException(diagnostic), new CannotCreateTransactionException(diagnostic))` 完成当前依赖调用或数据转换。
                new RecoverableDataAccessException(diagnostic), new CannotCreateTransactionException(diagnostic));
    }

    // 组装认证异常响应入口及其序列化依赖。
    private RestAuthenticationEntryPoint entryPoint() {
        // 创建并返回 RestAuthenticationEntryPoint 结果，字段值由当前表达式给出。
        return new RestAuthenticationEntryPoint(new ApiErrorWriter(JSON, new ErrorHttpStatusMapper()));
    }
}
