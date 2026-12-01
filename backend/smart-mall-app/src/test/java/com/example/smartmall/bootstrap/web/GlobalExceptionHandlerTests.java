// 声明 com.example.smartmall.bootstrap.web 包，归属Web 错误响应适配。
package com.example.smartmall.bootstrap.web;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 RateLimitException，用于项目内模块类型。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 RecoverableDataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.RecoverableDataAccessException;
// 引入 HttpHeaders，用于Spring 框架组件与集成接口。
import org.springframework.http.HttpHeaders;
// 引入 HttpStatus，用于Spring 框架组件与集成接口。
import org.springframework.http.HttpStatus;
// 引入 CannotCreateTransactionException，用于Spring 框架组件与集成接口。
import org.springframework.transaction.CannotCreateTransactionException;

// 验证 GlobalExceptionHandler 的实现、边界和失败处理；下方用例给出具体场景。
class GlobalExceptionHandlerTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证回滚异常掩盖连接故障时仍能识别并返回 503。
    void rollbackFailurePreservesMaskedConnectionFailureAs503() {
        // 创建异常（var），初始化参数见当前表达式。
        var exception = new org.springframework.transaction.TransactionSystemException("private rollback failure");
        // 通过 `exception.initApplicationException(new RecoverableDataAccessException("private jdbc credentials"))` 完成当前依赖调用或数据转换。
        exception.initApplicationException(new RecoverableDataAccessException("private jdbc credentials"));
        // 创建结果（var），初始化参数见当前表达式。
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(exception);
        // 开始校验实际结果 result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)，后续链式断言给出期望。
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        // 开始校验实际结果 result.getBody().code()).isEqualTo("ERR-009")，后续链式断言给出期望。
        assertThat(result.getBody().code()).isEqualTo("ERR-009");
        // 开始校验实际结果 result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1")，后续链式断言给出期望。
        assertThat(result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        // 开始校验实际结果 result.getHeaders().getCacheControl()).isEqualTo("no-store")，后续链式断言给出期望。
        assertThat(result.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 开始校验实际结果 result.getBody().message()).doesNotContain("private", "credentials")，后续链式断言给出期望。
        assertThat(result.getBody().message()).doesNotContain("private", "credentials");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证只携带连接类 SQLState 的回滚异常仍映射为 503。
    void rollbackWithConnectionSqlStateIs503WithoutOriginalApplicationException() {
        // 创建异常（var），初始化参数见当前表达式。
        var exception = new org.springframework.transaction.TransactionSystemException("private rollback failure",
                // 通过 `new java.sql.SQLException("password=private", "08003"))` 完成当前依赖调用或数据转换。
                new java.sql.SQLException("password=private", "08003"));
        // 创建结果（var），初始化参数见当前表达式。
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(exception);
        // 开始校验实际结果 result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)，后续链式断言给出期望。
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        // 开始校验实际结果 result.getBody().message()).doesNotContain("private")，后续链式断言给出期望。
        assertThat(result.getBody().message()).doesNotContain("private");
    }

    // 按参数源多次执行当前测试场景。
    @org.junit.jupiter.params.ParameterizedTest
    // 使用 ValueSource 元数据，按注解参数配置当前类型、方法或字段。
    @org.junit.jupiter.params.provider.ValueSource(strings = {"23000", "40001", "HY000"})
    // 验证普通事务故障不会被误分类为连接不可用。
    void nonConnectionTransactionFailuresAreNotMisclassifiedAsUnavailable(String state) {
        // 创建异常（var），初始化参数见当前表达式。
        var exception = new org.springframework.transaction.TransactionSystemException("private rollback failure",
                // 通过 `new java.sql.SQLException("private", state))` 完成当前依赖调用或数据转换。
                new java.sql.SQLException("private", state));
        // 创建结果（var），初始化参数见当前表达式。
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(exception);
        // 开始校验实际结果 result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)，后续链式断言给出期望。
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        // 开始校验实际结果 result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNull()，后续链式断言给出期望。
        assertThat(result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isNull();
        // 开始校验实际结果 result.getBody().message()).isEqualTo("Unexpected server error.")，后续链式断言给出期望。
        assertThat(result.getBody().message()).isEqualTo("Unexpected server error.");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证异常原因链存在循环时能够终止遍历并隐藏内部详情。
    void cyclicCauseChainTerminatesWithoutExposingDetails() {
        // 创建first（var），初始化参数见当前表达式。
        var first = new RuntimeException("private first");
        // 创建second（var），初始化参数见当前表达式。
        var second = new RuntimeException("private second", first);
        // 通过 `first.initCause(second)` 完成当前依赖调用或数据转换。
        first.initCause(second);
        // 创建结果（var），初始化参数见当前表达式。
        var result = new GlobalExceptionHandler(new ErrorHttpStatusMapper()).handleTransactionSystemException(
                // 通过 `new org.springframework.transaction.TransactionSystemException("private", first))` 完成当前依赖调用或数据转换。
                new org.springframework.transaction.TransactionSystemException("private", first));
        // 开始校验实际结果 result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)，后续链式断言给出期望。
        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证限流响应含 Retry-After，并禁止缓存。
    void rateLimitResponseIncludesRetryAfterAndIsNotCacheable() {
        // 创建handler（var），初始化参数见当前表达式。
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = handler.handleRateLimit(new RateLimitException(17));

        // 开始校验实际结果 response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS)，后续链式断言给出期望。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        // 开始校验实际结果 response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("17")，后续链式断言给出期望。
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("17");
        // 开始校验实际结果 response.getHeaders().getCacheControl()).isEqualTo("no-store")，后续链式断言给出期望。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 开始校验实际结果 response.getBody().code()).isEqualTo(ErrorCode.RATE_LIMITED.code())，后续链式断言给出期望。
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.RATE_LIMITED.code());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证未预期异常的响应不包含原始异常详情。
    void unexpectedExceptionResponseDoesNotExposeExceptionDetails() {
        // 创建handler（var），初始化参数见当前表达式。
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = handler.handleUnexpectedException(
                // 通过 `new IllegalStateException("upstream secret=do-not-return"))` 完成当前依赖调用或数据转换。
                new IllegalStateException("upstream secret=do-not-return"));

        // 开始校验实际结果 response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR)，后续链式断言给出期望。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        // 开始校验实际结果 response.getBody().message()).isEqualTo("Unexpected server error.")，后续链式断言给出期望。
        assertThat(response.getBody().message()).isEqualTo("Unexpected server error.");
        // 开始校验实际结果 response.getBody().message()).doesNotContain("do-not-return")，后续链式断言给出期望。
        assertThat(response.getBody().message()).doesNotContain("do-not-return");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证数据库不可用转换为脱敏且可重试的依赖故障。
    void unavailableDatabaseMapsToRetryableDependencyFailureWithoutLeakingDetails() {
        // 创建handler（var），初始化参数见当前表达式。
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = handler.handleDataSourceUnavailable(
                // 通过 `new DataAccessResourceFailureException("jdbc:mysql://private-host failed password=secret"))` 完成当前依赖调用或数据转换。
                new DataAccessResourceFailureException("jdbc:mysql://private-host failed password=secret"));

        // 开始校验实际结果 response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)，后续链式断言给出期望。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        // 开始校验实际结果 response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1")，后续链式断言给出期望。
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        // 开始校验实际结果 response.getHeaders().getCacheControl()).isEqualTo("no-store")，后续链式断言给出期望。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 开始校验实际结果 response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code())，后续链式断言给出期望。
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        // 开始校验实际结果 response.getBody().message()).isEqualTo("Database is temporarily unavailable. Please retry shortly.…，后续链式断言给出期望。
        assertThat(response.getBody().message()).isEqualTo("Database is temporarily unavailable. Please retry shortly.");
        // 开始校验实际结果 response.getBody().message()).doesNotContain("private-host", "secret")，后续链式断言给出期望。
        assertThat(response.getBody().message()).doesNotContain("private-host", "secret");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证创建事务时的连接故障转换为可重试依赖失败。
    void transactionCreationFailureMapsToRetryableDependencyFailure() {
        // 创建handler（var），初始化参数见当前表达式。
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = handler.handleDataSourceUnavailable(
                // 通过 `new CannotCreateTransactionException("jdbc:mysql://private-host failed password=secret"))` 完成当前依赖调用或数据转换。
                new CannotCreateTransactionException("jdbc:mysql://private-host failed password=secret"));

        // 开始校验实际结果 response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)，后续链式断言给出期望。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        // 开始校验实际结果 response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code())，后续链式断言给出期望。
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        // 开始校验实际结果 response.getBody().message()).doesNotContain("private-host", "secret")，后续链式断言给出期望。
        assertThat(response.getBody().message()).doesNotContain("private-host", "secret");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证查询期间连接丢失转换为可重试依赖失败。
    void connectionLostDuringQueryMapsToRetryableDependencyFailure() {
        // 创建handler（var），初始化参数见当前表达式。
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = handler.handleDataSourceUnavailable(
                // 通过 `new RecoverableDataAccessException("jdbc:mysql://private-host failed password=secret"))` 完成当前依赖调用或数据转换。
                new RecoverableDataAccessException("jdbc:mysql://private-host failed password=secret"));

        // 开始校验实际结果 response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)，后续链式断言给出期望。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        // 开始校验实际结果 response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1")，后续链式断言给出期望。
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        // 开始校验实际结果 response.getHeaders().getCacheControl()).isEqualTo("no-store")，后续链式断言给出期望。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 开始校验实际结果 response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code())，后续链式断言给出期望。
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        // 开始校验实际结果 response.getBody().message()).isEqualTo(，后续链式断言给出期望。
        assertThat(response.getBody().message()).isEqualTo(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Database is temporarily unavailable. Please retry shortly.");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证业务层依赖不可用异常同样设置重试与禁止缓存响应头。
    void dependencyApiExceptionAlsoGetsRetryAndNoStoreHeaders() {
        // 创建handler（var），初始化参数见当前表达式。
        var handler = new GlobalExceptionHandler(new ErrorHttpStatusMapper());

        // 创建HTTP响应（var），初始化参数见当前表达式。
        var response = handler.handleApiException(new ApiException(
                // 将 `ErrorCode.DEPENDENCY_UNAVAILABLE` 作为当前调用的后续参数传入。
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Checkout preview storage is temporarily unavailable."));

        // 开始校验实际结果 response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)，后续链式断言给出期望。
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        // 开始校验实际结果 response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1")，后续链式断言给出期望。
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        // 开始校验实际结果 response.getHeaders().getCacheControl()).isEqualTo("no-store")，后续链式断言给出期望。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 开始校验实际结果 response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code())，后续链式断言给出期望。
        assertThat(response.getBody().code()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE.code());
        // 开始校验实际结果 response.getBody().message()).isEqualTo(，后续链式断言给出期望。
        assertThat(response.getBody().message()).isEqualTo(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Checkout preview storage is temporarily unavailable.");
    }
}
