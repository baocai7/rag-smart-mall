// 声明 com.example.smartmall.bootstrap.web 包，归属Web 错误响应适配。
package com.example.smartmall.bootstrap.web;

// 引入 ApiErrorResponse，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiErrorResponse;
// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 FieldViolation，用于项目内模块类型。
import com.example.smartmall.shared.error.FieldViolation;
// 引入 RateLimitException，用于项目内模块类型。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 ConstraintViolationException，用于当前实现所需的第三方类型。
import jakarta.validation.ConstraintViolationException;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Logger，用于当前实现所需的第三方类型。
import org.slf4j.Logger;
// 引入 LoggerFactory，用于当前实现所需的第三方类型。
import org.slf4j.LoggerFactory;
// 引入 DataAccessResourceFailureException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 RecoverableDataAccessException，用于Spring 框架组件与集成接口。
import org.springframework.dao.RecoverableDataAccessException;
// 引入 CannotCreateTransactionException，用于Spring 框架组件与集成接口。
import org.springframework.transaction.CannotCreateTransactionException;
// 引入 TransactionSystemException，用于Spring 框架组件与集成接口。
import org.springframework.transaction.TransactionSystemException;
// 引入 HttpHeaders，用于Spring 框架组件与集成接口。
import org.springframework.http.HttpHeaders;
// 引入 ResponseEntity，用于Spring 框架组件与集成接口。
import org.springframework.http.ResponseEntity;
// 引入 HttpMessageNotReadableException，用于Spring 框架组件与集成接口。
import org.springframework.http.converter.HttpMessageNotReadableException;
// 引入 AuthorizationDeniedException，用于Spring 框架组件与集成接口。
import org.springframework.security.authorization.AuthorizationDeniedException;
// 引入 FieldError，用于Spring 框架组件与集成接口。
import org.springframework.validation.FieldError;
// 引入 MethodArgumentNotValidException，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.MethodArgumentNotValidException;
// 引入 ExceptionHandler，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.ExceptionHandler;
// 引入 RestControllerAdvice，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.RestControllerAdvice;
// 引入 MaxUploadSizeExceededException，用于Spring 框架组件与集成接口。
import org.springframework.web.multipart.MaxUploadSizeExceededException;
// 引入 MissingServletRequestPartException，用于Spring 框架组件与集成接口。
import org.springframework.web.multipart.support.MissingServletRequestPartException;
// 引入 AsyncRequestNotUsableException，用于Spring 框架组件与集成接口。
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

// 为 MVC 控制器统一处理异常响应。
@RestControllerAdvice
// 统一转换参数、业务、权限及依赖异常；连接故障返回可重试响应，未预期异常不泄露内部细节。
public class GlobalExceptionHandler {

    // 初始化log（Logger），保存当前对象需要的状态。
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 保存业务错误HTTP状态映射器（ErrorHttpStatusMapper）；由构造器或依赖注入提供。
    private final ErrorHttpStatusMapper statusMapper;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public GlobalExceptionHandler(ErrorHttpStatusMapper statusMapper) {
        // 保存业务错误HTTP状态映射器，供当前对象后续方法使用。
        this.statusMapper = statusMapper;
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(MethodArgumentNotValidException.class)
    // 处理 `MethodArgumentNotValid` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(
            // 接收异常参数（MethodArgumentNotValidException），供当前方法处理。
            MethodArgumentNotValidException exception) {
        // 计算违规列表（List<FieldViolation>）：`exception.getBindingResult().getFieldErrors().stream().map(this::toViolation).toList()`。
        List<FieldViolation> violations = exception.getBindingResult().getFieldErrors().stream()
                // 将每个元素转换为 lambda 或方法引用指定的新结构。
                .map(this::toViolation)
                // 收集当前流的元素为结果列表。
                .toList();
        // 返回 `response(ErrorCode.VALIDATION_FAILED, "Request validation failed.", violations)`，作为当前方法的处理结果。
        return response(ErrorCode.VALIDATION_FAILED, "Request validation failed.", violations);
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(ConstraintViolationException.class)
    // 处理 `ConstraintViolation` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            // 接收异常参数（ConstraintViolationException），供当前方法处理。
            ConstraintViolationException exception) {
        // 创建违规列表（List<FieldViolation>），初始化参数见当前表达式。
        List<FieldViolation> violations = exception.getConstraintViolations().stream()
                // 将每个元素转换为 lambda 或方法引用指定的新结构。
                .map(violation -> new FieldViolation(
                        // 通过 `violation.getPropertyPath().toString(), violation.getMessage()))` 完成当前依赖调用或数据转换。
                        violation.getPropertyPath().toString(), violation.getMessage()))
                // 收集当前流的元素为结果列表。
                .toList();
        // 返回 `response(ErrorCode.VALIDATION_FAILED, "Request validation failed.", violations)`，作为当前方法的处理结果。
        return response(ErrorCode.VALIDATION_FAILED, "Request validation failed.", violations);
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(HttpMessageNotReadableException.class)
    // 处理 `UnreadableRequest` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleUnreadableRequest() {
        // 返回 `response(ErrorCode.REQUEST_NOT_READABLE, "Request body is invalid.", List.of())`，作为当前方法的处理结果。
        return response(ErrorCode.REQUEST_NOT_READABLE, "Request body is invalid.", List.of());
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(MissingServletRequestPartException.class)
    // 处理 `MissingRequestPart` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleMissingRequestPart(
            // 接收异常参数（MissingServletRequestPartException），供当前方法处理。
            MissingServletRequestPartException exception) {
        // 返回 `response(ErrorCode.VALIDATION_FAILED, "Required multipart field is missing: " + exception.getRequestPartName(…`，作为当前方法的处理结果。
        return response(
                // 将 `ErrorCode.VALIDATION_FAILED` 作为当前调用的后续参数传入。
                ErrorCode.VALIDATION_FAILED,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Required multipart field is missing: " + exception.getRequestPartName(),
                // 通过 `List.of())` 完成当前依赖调用或数据转换。
                List.of());
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    // 处理 `MaxUploadSizeExceeded` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleMaxUploadSizeExceeded() {
        // 返回 `response(ErrorCode.BUSINESS_RULE_VIOLATION, "The uploaded file must not exceed 10 MiB.", List.of())`，作为当前方法的处理结果。
        return response(
                // 将 `ErrorCode.BUSINESS_RULE_VIOLATION` 作为当前调用的后续参数传入。
                ErrorCode.BUSINESS_RULE_VIOLATION,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "The uploaded file must not exceed 10 MiB.",
                // 通过 `List.of())` 完成当前依赖调用或数据转换。
                List.of());
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(ApiException.class)
    // 处理 `ApiException` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException exception) {
        // 返回 `response(exception.errorCode(), exception.getMessage(), List.of())`，作为当前方法的处理结果。
        return response(exception.errorCode(), exception.getMessage(), List.of());
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler({DataAccessResourceFailureException.class, RecoverableDataAccessException.class,
            // 补充当前注解或调用需要的 Java 类型，具体处理范围由这些类型限定。
            CannotCreateTransactionException.class})
    // 将数据库访问不可用转换为可重试依赖异常响应。
    public ResponseEntity<ApiErrorResponse> handleDataSourceUnavailable(
            // 接收异常参数（Exception），供当前方法处理。
            Exception exception) {
        // 通过 `log.warn("database_dependency_unavailable type={}", exception.getClass().getSimpleName())` 完成当前依赖调用或数据转换。
        log.warn("database_dependency_unavailable type={}", exception.getClass().getSimpleName());
        // 返回 `response(ErrorCode.DEPENDENCY_UNAVAILABLE, "Database is temporarily unavailable. Please retry shortly.", List…`，作为当前方法的处理结果。
        return response(ErrorCode.DEPENDENCY_UNAVAILABLE,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Database is temporarily unavailable. Please retry shortly.", List.of());
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(RateLimitException.class)
    // 转换限流异常，设置 Retry-After，并禁止缓存。
    public ResponseEntity<ApiErrorResponse> handleRateLimit(RateLimitException exception) {
        // 返回 `ResponseEntity.status(statusMapper.status(exception.errorCode())).header(HttpHeaders.RETRY_AFTER, Long.toStri…`，作为当前方法的处理结果。
        return ResponseEntity
                // 通过 `.status(statusMapper.status(exception.errorCode()))` 配置或转换当前链中的结果。
                .status(statusMapper.status(exception.errorCode()))
                // 通过 `.header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))` 配置或转换当前链中的结果。
                .header(HttpHeaders.RETRY_AFTER, Long.toString(exception.retryAfterSeconds()))
                // 通过 `.header(HttpHeaders.CACHE_CONTROL, "no-store")` 配置或转换当前链中的结果。
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                // 通过 `.body(ApiErrorResponse.of(exception.errorCode(), exception.getMessage(), List.of()))` 配置或转换当前链中的结果。
                .body(ApiErrorResponse.of(exception.errorCode(), exception.getMessage(), List.of()));
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(TransactionSystemException.class)
    // 遍历事务异常及其原因链，识别连接故障；使用已访问集合防止循环原因链无限遍历。
    public ResponseEntity<ApiErrorResponse> handleTransactionSystemException(TransactionSystemException exception) {
        // Rollback on a disconnected JDBC connection can mask the original data-access failure.
        // 创建pending（var），初始化参数见当前表达式。
        var pending = new java.util.ArrayDeque<Throwable>();
        // 创建seen（var），初始化参数见当前表达式。
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
        // 向当前集合加入元素：pending.add(exception)。
        pending.add(exception);
        // 在 `(!pending.isEmpty())` 成立期间重复处理当前逻辑。
        while (!pending.isEmpty()) {
            // 计算failure（Throwable）：`pending.removeFirst()`。
            Throwable failure = pending.removeFirst();
            // 根据 `!seen.add(failure)` 决定是否执行此分支。
            if (!seen.add(failure)) continue;
            // 根据 `failure instanceof DataAccessResourceFailureException || failure instanceof RecoverableDataAccessException ||…` 决定是否执行此分支。
            if (failure instanceof DataAccessResourceFailureException
                    // 将当前条件作为另一种可接受情况：failure instanceof RecoverableDataAccessException。
                    || failure instanceof RecoverableDataAccessException
                    // 将当前条件作为另一种可接受情况：failure instanceof CannotCreateTransactionException。
                    || failure instanceof CannotCreateTransactionException
                    // 声明SQL文本（java.sql.SQLException），稍后根据实际执行结果赋值。
                    || (failure instanceof java.sql.SQLException sql
                        // 要求当前附加条件也成立：sql.getSQLState() != null && sql.getSQLState().startsWith("08"))) {。
                        && sql.getSQLState() != null && sql.getSQLState().startsWith("08"))) {
                // 返回 `handleDataSourceUnavailable(exception)`，作为当前方法的处理结果。
                return handleDataSourceUnavailable(exception);
            }
            // 根据 failure.getCause()已提供 决定是否执行此分支。
            if (failure.getCause() != null) pending.add(failure.getCause());
            // 根据 `failure instanceof TransactionSystemException transaction && transaction.getApplicationException() != null` 决定是否执行此分支。
            if (failure instanceof TransactionSystemException transaction
                    // 要求当前附加条件也成立：transaction.getApplicationException() != null) {。
                    && transaction.getApplicationException() != null) {
                // 向当前集合加入元素：pending.add(transaction.getApplicationException())。
                pending.add(transaction.getApplicationException());
            }
        }
        // 返回 `handleUnexpectedException(exception)`，作为当前方法的处理结果。
        return handleUnexpectedException(exception);
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(AuthorizationDeniedException.class)
    // 处理 `AuthorizationDenied` 对应的异常分支，生成统一错误响应。
    public ResponseEntity<ApiErrorResponse> handleAuthorizationDenied() {
        // 返回 `response(ErrorCode.ACCESS_DENIED, "Access is denied.", List.of())`，作为当前方法的处理结果。
        return response(ErrorCode.ACCESS_DENIED, "Access is denied.", List.of());
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(AsyncRequestNotUsableException.class)
    // 接收异步客户端断开异常；连接已不可写，不再尝试输出响应。
    public void handleDisconnectedAsyncRequest() {
        // The servlet transport is already unusable. SSE callbacks own cancellation;
        // attempting a JSON error here fails again on the closed event-stream response.
    }

    // 声明当前方法负责转换的异常类型。
    @ExceptionHandler(Exception.class)
    // 记录异常类型并返回统一内部错误，避免向客户端暴露内部异常消息。
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception exception) {
        // Exception messages and stack traces may contain request data or upstream credentials.
        // 通过 `log.error("Unhandled application exception type={}", exception.getClass().getSimpleName())` 完成当前依赖调用或数据转换。
        log.error("Unhandled application exception type={}", exception.getClass().getSimpleName());
        // 返回 `response(ErrorCode.INTERNAL_ERROR, "Unexpected server error.", List.of())`，作为当前方法的处理结果。
        return response(ErrorCode.INTERNAL_ERROR, "Unexpected server error.", List.of());
    }

    // 将字段校验错误映射为只含字段名和安全消息的响应项，缺失消息时使用通用文案。
    private FieldViolation toViolation(FieldError error) {
        // 计算消息（String）：`error.getDefaultMessage() == null ? "Invalid value." : error.getDefaultMessage()`。
        String message = error.getDefaultMessage() == null ? "Invalid value." : error.getDefaultMessage();
        // 创建并返回 FieldViolation 结果，字段值由当前表达式给出。
        return new FieldViolation(error.getField(), message);
    }

    // 构造统一错误响应，并按错误类型配置缓存和重试响应头。
    private ResponseEntity<ApiErrorResponse> response(
            // 接收业务错误码参数（ErrorCode），供当前方法处理。
            ErrorCode errorCode,
            // 接收消息参数（String），供当前方法处理。
            String message,
            // 接收违规列表参数（List<FieldViolation>），供当前方法处理。
            List<FieldViolation> violations) {
        // 计算HTTP响应（var）：`ResponseEntity.status(statusMapper.status(errorCode))`。
        var response = ResponseEntity.status(statusMapper.status(errorCode));
        // 根据 `errorCode == ErrorCode.DEPENDENCY_UNAVAILABLE` 决定是否执行此分支。
        if (errorCode == ErrorCode.DEPENDENCY_UNAVAILABLE) {
            // 通过 `response.header(HttpHeaders.RETRY_AFTER, "1")` 完成当前依赖调用或数据转换。
            response.header(HttpHeaders.RETRY_AFTER, "1")
                    // 通过 `.header(HttpHeaders.CACHE_CONTROL, "no-store")` 配置或转换当前链中的结果。
                    .header(HttpHeaders.CACHE_CONTROL, "no-store");
        }
        // 返回 `response.body(ApiErrorResponse.of(errorCode, message, violations))`，作为当前方法的处理结果。
        return response.body(ApiErrorResponse.of(errorCode, message, violations));
    }
}
