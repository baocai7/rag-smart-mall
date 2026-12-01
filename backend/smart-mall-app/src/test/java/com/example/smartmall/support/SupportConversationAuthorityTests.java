// 声明 com.example.smartmall.support 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.support;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.*;

// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 SupportConversationQueryService，用于项目内模块类型。
import com.example.smartmall.support.application.SupportConversationQueryService;
// 引入 SupportConversationPage，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationPage;
// 引入 SupportConversationQuery，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationQuery;
// 引入 SupportConversationRepository，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationRepository;
// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Optional，用于集合、空值包装或通用工具。
import java.util.Optional;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Stream，用于集合、空值包装或通用工具。
import java.util.stream.Stream;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest，用于JUnit 测试生命周期。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 Arguments，用于JUnit 测试生命周期。
import org.junit.jupiter.params.provider.Arguments;
// 引入 MethodSource，用于JUnit 测试生命周期。
import org.junit.jupiter.params.provider.MethodSource;
// 引入 ValueSource，用于JUnit 测试生命周期。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 DataAccessResourceFailureException，用于Spring 框架组件与集成接口。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 Isolation，用于Spring 框架组件与集成接口。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation，用于Spring 框架组件与集成接口。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional，用于Spring 框架组件与集成接口。
import org.springframework.transaction.annotation.Transactional;

// 验证 SupportConversationAuthority 的实现、边界和失败处理；下方用例给出具体场景。
class SupportConversationAuthorityTests {
    // 定义 ACTOR 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final long ACTOR = 959001;
    // 定义 DEFAULTS 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final SupportConversationQuery DEFAULTS = new SupportConversationQuery(
            // 传入 `null, null, null, null, null, null, null, 1, 20);`，用于当前表达式的数据或参数组合。
            null, null, null, null, null, null, null, 1, 20);
    // 定义 EMPTY 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final SupportConversationPage EMPTY = new SupportConversationPage(List.of(), 0, 1, 20);
    // 初始化数据访问接口（SupportConversationRepository），保存当前对象需要的状态。
    private final SupportConversationRepository repository = mock(SupportConversationRepository.class);
    // 初始化当前身份提供器（CurrentPrincipalProvider），保存当前对象需要的状态。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 初始化业务服务（SupportConversationQueryService），保存当前对象需要的状态。
    private final SupportConversationQueryService service = new SupportConversationQueryService(repository, principals);

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证缺少身份在访问数据库之前返回未认证。
    void missingIdentityIsUnauthorizedBeforeDatabaseAccess() {
        // 配置依赖桩返回指定结果：when(principals.current()).thenReturn(Optional.empty())。
        when(principals.current()).thenReturn(Optional.empty());

        // 传入方法引用 assertCode(this::list, ErrorCode.UNAUTHORIZED)，供当前回调或流操作调用。
        assertCode(this::list, ErrorCode.UNAUTHORIZED);

        // 断言相关依赖完全没有被调用，确认前置拒绝阻止了后续操作。
        verifyNoInteractions(repository);
    }

    // 按参数源多次执行当前测试场景。
    @ParameterizedTest
    // 使用 ValueSource 元数据，按注解参数配置当前类型、方法或字段。
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    // 验证无效身份在访问数据库之前返回未认证。
    void invalidIdentityIsUnauthorizedBeforeDatabaseAccess(long actor) {
        // 配置依赖桩返回指定结果：when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(actor,。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(actor,
                // 通过 `Set.of("ADMIN"), Set.of("cs-conversation:read"))))` 完成当前依赖调用或数据转换。
                Set.of("ADMIN"), Set.of("cs-conversation:read"))));

        // 传入方法引用 assertCode(this::list, ErrorCode.UNAUTHORIZED)，供当前回调或流操作调用。
        assertCode(this::list, ErrorCode.UNAUTHORIZED);

        // 断言相关依赖完全没有被调用，确认前置拒绝阻止了后续操作。
        verifyNoInteractions(repository);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证缓存中的管理员角色和权限不能代替当前数据库授权。
    void cachedAdministratorAndPermissionCannotReplaceCurrentDatabaseAuthority() {
        // 配置依赖桩返回指定结果：when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR,。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR,
                // 通过 `Set.of("ADMIN"), Set.of("cs-conversation:read"))))` 完成当前依赖调用或数据转换。
                Set.of("ADMIN"), Set.of("cs-conversation:read"))));
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(false)。
        when(repository.canReadCurrent(ACTOR)).thenReturn(false);

        // 传入方法引用 assertCode(this::list, ErrorCode.ACCESS_DENIED)，供当前回调或流操作调用。
        assertCode(this::list, ErrorCode.ACCESS_DENIED);

        // 核对模拟依赖的调用及次数：verify(repository).canReadCurrent(ACTOR)。
        verify(repository).canReadCurrent(ACTOR);
        // 核对模拟依赖的调用及次数：verify(repository, never()).findPage(any())。
        verify(repository, never()).findPage(any());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证查询前后对同一操作人读取数据库授权，不以缓存角色代替。
    void currentDatabaseAuthorityUsesSameActorBeforeAndAfterQueryWithoutCachedRoleGate() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of(), Set.of());
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(true)。
        when(repository.canReadCurrent(ACTOR)).thenReturn(true);
        // 计算预期值（var）：`populatedPage()`。
        var expected = populatedPage();
        // 配置依赖桩返回指定结果：when(repository.findPage(DEFAULTS)).thenReturn(expected)。
        when(repository.findPage(DEFAULTS)).thenReturn(expected);

        // 开始校验实际结果 list()).isSameAs(expected)，后续链式断言给出期望。
        assertThat(list()).isSameAs(expected);

        // 计算sequence（var）：`inOrder(principals, repository)`。
        var sequence = inOrder(principals, repository);
        // 核对模拟依赖的调用及次数：sequence.verify(principals).current()。
        sequence.verify(principals).current();
        // 核对模拟依赖的调用及次数：sequence.verify(repository).canReadCurrent(ACTOR)。
        sequence.verify(repository).canReadCurrent(ACTOR);
        // 核对模拟依赖的调用及次数：sequence.verify(repository).findPage(DEFAULTS)。
        sequence.verify(repository).findPage(DEFAULTS);
        // 核对模拟依赖的调用及次数：sequence.verify(repository).canReadCurrent(ACTOR)。
        sequence.verify(repository).canReadCurrent(ACTOR);
        // 断言依赖没有发生未预期的额外调用。
        sequence.verifyNoMoreInteractions();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证入口授权数据库故障返回脱敏依赖不可用。
    void entryAuthorityDatabaseFailureIsSanitizedDependencyUnavailable() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of("ADMIN"), Set.of("cs-conversation:read"));
        // 配置依赖桩抛出指定异常，用于验证故障分支。
        when(repository.canReadCurrent(ACTOR)).thenThrow(databaseFailure());

        // 传入方法引用 assertAuthorityUnavailable(this::list)，供当前回调或流操作调用。
        assertAuthorityUnavailable(this::list);

        // 核对模拟依赖的调用及次数：verify(repository).canReadCurrent(ACTOR)。
        verify(repository).canReadCurrent(ACTOR);
        // 核对模拟依赖的调用及次数：verify(repository, never()).findPage(any())。
        verify(repository, never()).findPage(any());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证读取到非空分页后发生撤权时，不再返回已读取内容。
    void revocationCommittedAfterReadPreventsReturningPopulatedPage() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of(), Set.of());
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(true, false)。
        when(repository.canReadCurrent(ACTOR)).thenReturn(true, false);
        // 配置依赖桩返回指定结果：when(repository.findPage(DEFAULTS)).thenReturn(populatedPage())。
        when(repository.findPage(DEFAULTS)).thenReturn(populatedPage());

        // 传入方法引用 assertCode(this::list, ErrorCode.ACCESS_DENIED)，供当前回调或流操作调用。
        assertCode(this::list, ErrorCode.ACCESS_DENIED);

        // 检查数据库授权读取与列表查询的先后顺序。
        verifyAuthorityReadSequence();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证最终授权检查故障时不会返回已读取的会话分页。
    void finalAuthorityDatabaseFailurePreventsReturningPopulatedPage() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of(), Set.of());
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(true).thenThrow(databaseFailure())。
        when(repository.canReadCurrent(ACTOR)).thenReturn(true).thenThrow(databaseFailure());
        // 配置依赖桩返回指定结果：when(repository.findPage(DEFAULTS)).thenReturn(populatedPage())。
        when(repository.findPage(DEFAULTS)).thenReturn(populatedPage());

        // 传入方法引用 assertAuthorityUnavailable(this::list)，供当前回调或流操作调用。
        assertAuthorityUnavailable(this::list);

        // 检查数据库授权读取与列表查询的先后顺序。
        verifyAuthorityReadSequence();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证空分页也执行最终授权复查。
    void emptyPageStillRechecksCurrentAuthority() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of(), Set.of());
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(true)。
        when(repository.canReadCurrent(ACTOR)).thenReturn(true);
        // 配置依赖桩返回指定结果：when(repository.findPage(DEFAULTS)).thenReturn(EMPTY)。
        when(repository.findPage(DEFAULTS)).thenReturn(EMPTY);

        // 开始校验实际结果 list()).isSameAs(EMPTY)，后续链式断言给出期望。
        assertThat(list()).isSameAs(EMPTY);

        // 检查数据库授权读取与列表查询的先后顺序。
        verifyAuthorityReadSequence();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证没有数据不代表可以绕过已撤销的权限。
    void emptyPageDoesNotBypassRevokedAuthority() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of(), Set.of());
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(true, false)。
        when(repository.canReadCurrent(ACTOR)).thenReturn(true, false);
        // 配置依赖桩返回指定结果：when(repository.findPage(DEFAULTS)).thenReturn(EMPTY)。
        when(repository.findPage(DEFAULTS)).thenReturn(EMPTY);

        // 传入方法引用 assertCode(this::list, ErrorCode.ACCESS_DENIED)，供当前回调或流操作调用。
        assertCode(this::list, ErrorCode.ACCESS_DENIED);

        // 检查数据库授权读取与列表查询的先后顺序。
        verifyAuthorityReadSequence();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证分页查询数据库故障继续交由既有全局异常策略处理。
    void pageQueryDatabaseFailureRetainsExistingGlobalErrorHandling() {
        // 将测试用户身份放入模拟身份提供器。
        signIn(Set.of(), Set.of());
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(ACTOR)).thenReturn(true)。
        when(repository.canReadCurrent(ACTOR)).thenReturn(true);
        // 计算failure（var）：`databaseFailure()`。
        var failure = databaseFailure();
        // 配置依赖桩抛出指定异常，用于验证故障分支。
        when(repository.findPage(DEFAULTS)).thenThrow(failure);

        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(this::list).isSameAs(failure);

        // 核对模拟依赖的调用及次数：verify(repository).canReadCurrent(ACTOR)。
        verify(repository).canReadCurrent(ACTOR);
        // 核对模拟依赖的调用及次数：verify(repository).findPage(DEFAULTS)。
        verify(repository).findPage(DEFAULTS);
        // 断言依赖没有发生未预期的额外调用。
        verifyNoMoreInteractions(repository);
    }

    // 按参数源多次执行当前测试场景。
    @ParameterizedTest(name = "validate {0} before identity or database access")
    // 使用指定方法生成参数化测试输入。
    @MethodSource("invalidParameters")
    // 验证所有原始筛选参数在任何授权读取前完成校验。
    void fullyValidatesOriginalParametersBeforeAnyAuthorityRead(String field, String[] parameters) {
        // 执行被测操作，断言抛出的业务异常携带预期错误码。
        assertCode(() -> service.list(parameters[0], parameters[1], parameters[2], parameters[3],
                // 将 `parameters[4], parameters[5], parameters[6], parameters[7], parameters[8])` 作为当前调用的后续参数传入。
                parameters[4], parameters[5], parameters[6], parameters[7], parameters[8]),
                // 将 `ErrorCode.VALIDATION_FAILED)` 作为当前调用的后续参数传入。
                ErrorCode.VALIDATION_FAILED);

        // 断言相关依赖完全没有被调用，确认前置拒绝阻止了后续操作。
        verifyNoInteractions(principals, repository);
    }

    // 生成非法会话筛选参数，供参数化校验测试使用。
    static Stream<Arguments> invalidParameters() {
        // 返回 `Stream.of(Arguments.of("from", new String[]{"yesterday", null, null, null, null, null, null, null, null}), Ar…`，作为当前方法的处理结果。
        return Stream.of(
                // 通过 `Arguments.of("from", new String[] {"yesterday", null, null, null, null, null, null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("from", new String[] {"yesterday", null, null, null, null, null, null, null, null}),
                // 通过 `Arguments.of("to", new String[] {null, "tomorrow", null, null, null, null, null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("to", new String[] {null, "tomorrow", null, null, null, null, null, null, null}),
                // 通过 `Arguments.of("range", new String[] {"2026-10-24T00:00:00", "2026-10-23T00:00:00", null, null, null, null, null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("range", new String[] {"2026-10-24T00:00:00", "2026-10-23T00:00:00", null, null, null, null, null, null, null}),
                // 通过 `Arguments.of("intent", new String[] {null, null, "NONE", null, null, null, null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("intent", new String[] {null, null, "NONE", null, null, null, null, null, null}),
                // 通过 `Arguments.of("satisfaction", new String[] {null, null, null, "NONE", null, null, null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("satisfaction", new String[] {null, null, null, "NONE", null, null, null, null, null}),
                // 通过 `Arguments.of("knowledgeHit", new String[] {null, null, null, null, "0", null, null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("knowledgeHit", new String[] {null, null, null, null, "0", null, null, null, null}),
                // 通过 `Arguments.of("toolFailed", new String[] {null, null, null, null, null, "1", null, null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("toolFailed", new String[] {null, null, null, null, null, "1", null, null, null}),
                // 通过 `Arguments.of("status", new String[] {null, null, null, null, null, null, "DELETED", null, null}),` 完成当前依赖调用或数据转换。
                Arguments.of("status", new String[] {null, null, null, null, null, null, "DELETED", null, null}),
                // 通过 `Arguments.of("page", new String[] {null, null, null, null, null, null, null, "10001", null}),` 完成当前依赖调用或数据转换。
                Arguments.of("page", new String[] {null, null, null, null, null, null, null, "10001", null}),
                // 通过 `Arguments.of("size", new String[] {null, null, null, null, null, null, null, null, "101"}))` 完成当前依赖调用或数据转换。
                Arguments.of("size", new String[] {null, null, null, null, null, null, null, null, "101"}));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证客服队列查询使用短超时、READ_COMMITTED 的独立只读事务。
    void queueReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        // 计算transaction（var）：`SupportConversationQueryService.class.getMethod("list", String.class, String.class, String.class, String.clas…`。
        var transaction = SupportConversationQueryService.class.getMethod("list", String.class, String.class,
                // 补充当前注解或调用需要的 Java 类型，具体处理范围由这些类型限定。
                String.class, String.class, String.class, String.class, String.class, String.class, String.class)
                // 通过 `.getAnnotation(Transactional.class)` 配置或转换当前链中的结果。
                .getAnnotation(Transactional.class);

        // 开始校验实际结果 transaction).isNotNull()，后续链式断言给出期望。
        assertThat(transaction).isNotNull();
        // 开始校验实际结果 transaction.readOnly()).isTrue()，后续链式断言给出期望。
        assertThat(transaction.readOnly()).isTrue();
        // 开始校验实际结果 transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW)，后续链式断言给出期望。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 开始校验实际结果 transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED)，后续链式断言给出期望。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 开始校验实际结果 transaction.timeout()).isEqualTo(5)，后续链式断言给出期望。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 将测试用户身份放入模拟身份提供器。
    private void signIn(Set<String> roles, Set<String> permissions) {
        // 配置依赖桩返回指定结果：when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR, roles, permissions)))。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR, roles, permissions)));
    }

    // 执行客服队列测试的统一列表调用，使用当前测试筛选参数。
    private SupportConversationPage list() {
        // 返回 `service.list(null, null, null, null, null, null, null, null, null)`，作为当前方法的处理结果。
        return service.list(null, null, null, null, null, null, null, null, null);
    }

    // 检查数据库授权读取与列表查询的先后顺序。
    private void verifyAuthorityReadSequence() {
        // 计算sequence（var）：`inOrder(repository)`。
        var sequence = inOrder(repository);
        // 核对模拟依赖的调用及次数：sequence.verify(repository).canReadCurrent(ACTOR)。
        sequence.verify(repository).canReadCurrent(ACTOR);
        // 核对模拟依赖的调用及次数：sequence.verify(repository).findPage(DEFAULTS)。
        sequence.verify(repository).findPage(DEFAULTS);
        // 核对模拟依赖的调用及次数：sequence.verify(repository).canReadCurrent(ACTOR)。
        sequence.verify(repository).canReadCurrent(ACTOR);
        // 断言依赖没有发生未预期的额外调用。
        sequence.verifyNoMoreInteractions();
    }

    // 构造含一条结构化会话摘要的分页测试结果。
    private static SupportConversationPage populatedPage() {
        // 创建并返回 SupportConversationPage 结果，字段值由当前表达式给出。
        return new SupportConversationPage(List.of(new SupportConversationPage.Item("SYNTHETIC-959010", "ACTIVE",
                // 通过 `false, LocalDateTime.parse("2026-10-29T01:00:00"), "KNOWLEDGE", "COMPLETED",` 完成当前依赖调用或数据转换。
                false, LocalDateTime.parse("2026-10-29T01:00:00"), "KNOWLEDGE", "COMPLETED",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "POSITIVE", true, false)), 1, 1, 20);
    }

    // 构造不会向客户端直接暴露的合成数据库异常。
    private static DataAccessResourceFailureException databaseFailure() {
        // 创建并返回 DataAccessResourceFailureException 结果，字段值由当前表达式给出。
        return new DataAccessResourceFailureException("synthetic SQL and connection detail must not escape authorization");
    }

    // 执行被测操作，断言抛出的业务异常携带预期错误码。
    private static void assertCode(Runnable action, ErrorCode code) {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 开始校验实际结果 exception.errorCode()).isEqualTo(code))，后续链式断言给出期望。
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }

    // 断言授权依赖故障被映射为统一不可用异常，并隐藏底层详情。
    private static void assertAuthorityUnavailable(Runnable action) {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class, exception -> {
            // 开始校验实际结果 exception.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE)，后续链式断言给出期望。
            assertThat(exception.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            // 开始校验实际结果 exception.getMessage())，后续链式断言给出期望。
            assertThat(exception.getMessage())
                    // 断言实际值等于期望值 "Conversation queue authorization is temporarily unavailable."。
                    .isEqualTo("Conversation queue authorization is temporarily unavailable.");
        });
    }
}
