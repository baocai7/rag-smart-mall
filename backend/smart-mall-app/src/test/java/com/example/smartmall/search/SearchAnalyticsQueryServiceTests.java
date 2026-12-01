// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyLong，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入脱敏搜索日志查询服务。
import com.example.smartmall.search.application.SearchAnalyticsQueryService;
// 引入脱敏搜索日志的有界分页结果。
import com.example.smartmall.search.domain.SearchAnalyticsPage;
// 引入日期、查询指纹、结果/模式过滤和分页。
import com.example.smartmall.search.domain.SearchAnalyticsQuery;
// 引入脱敏搜索日志分页仓储。
import com.example.smartmall.search.domain.SearchAnalyticsRepository;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入用户 ID 与令牌声明中的角色/权限集合。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入当前登录身份提供器。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入集合或可选值工具 Optional，组织候选、查询条件和测试数据。
import java.util.Optional;
// 引入集合或可选值工具 Set，组织候选、查询条件和测试数据。
import java.util.Set;
// 引入跨线程或回调间共享的状态切换标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入用于模拟请求中途身份切换的原子用户 ID。
import java.util.concurrent.atomic.AtomicLong;
// 引入 JUnit 的 BeforeEach，用于注册测试或表达预期结果。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验脱敏搜索日志过滤、分页和数据库实时权限在返回前的复核。
class SearchAnalyticsQueryServiceTests {
    // 把 repository 设为 Mockito 替身，独立控制脱敏搜索日志分页仓储的返回、故障和调用次数。
    private final SearchAnalyticsRepository repository = mock(SearchAnalyticsRepository.class);
    // 把 principals 设为 Mockito 替身，独立控制当前登录身份提供器的返回、故障和调用次数。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 用本例的受控依赖组装 service，测试脱敏搜索日志查询服务的实际实现。
    private final SearchAnalyticsQueryService service = new SearchAnalyticsQueryService(repository, principals);

    // 每个用例执行前重新准备合法桩状态，防止相互污染。
    @BeforeEach
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    void setUp() {
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7, Set.of(), Set.of()))，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(true);
        // 预设读取有界筛选分页返回 new SearchAnalyticsPage(List.of(), 0, 1, 20)，使本例进入指定业务状态。
        when(repository.findPage(any())).thenReturn(new SearchAnalyticsPage(List.of(), 0, 1, 20));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 查询指纹、结果类型和模式去空格规范化，分页保持有界并准确转交仓储。
    void normalizesFiltersAndAppliesBoundedPaginationDefaults() {
        // 触发读取有界历史分页，随后用真实返回值或依赖交互核对本用例规则。
        service.list("2026-10-20T00:00:00", "2026-10-20T23:59:59",
                " hmac:v1:" + "a".repeat(64) + " ", " no_results ", " bm25_fallback ", "2", "50");

        // 确认发生读取有界筛选分页。
        verify(repository).findPage(new SearchAnalyticsQuery(
                LocalDateTime.parse("2026-10-20T00:00:00"),
                LocalDateTime.parse("2026-10-20T23:59:59"), "hmac:v1:" + "a".repeat(64),
                "NO_RESULTS", "BM25_FALLBACK", 2, 50));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 错误日期、反向范围、明文查询指纹、未知枚举或越界分页在查询前拒绝。
    void rejectsMalformedFiltersReversedRangeAndOutOfBoundsPaginationBeforeQuery() {
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list("not-a-date", null, null, null, null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list("2026-10-21T00:00:00", "2026-10-20T00:00:00",
                null, null, null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, "plain search text", null, null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, "UNKNOWN", null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, null, "VECTOR", null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, null, null, "10001", null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, null, null, null, "101"));
        // 确认 repository 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(repository);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 没有当前登录身份时不执行分析查询。
    void absentAuthenticationStopsBeforeQuery() {
        // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行读取有界历史分页并核对未认证（ErrorCode.UNAUTHORIZED）。
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.UNAUTHORIZED);
        // 确认没有发生读取有界筛选分页。
        verify(repository, org.mockito.Mockito.never()).findPage(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 当前数据库权限已撤销时不执行分析查询。
    void currentDatabaseRevocationStopsBeforeQuery() {
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取有界筛选分页。
        verify(repository, org.mockito.Mockito.never()).findPage(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 在列表读取过程中撤销数据库当前权限，返回前复核必须扣留分页结果，不能使用读取前的旧授权。
    void listReadThenCurrentGrantRevocationWithholdsPage() {
        // 构造 after：跨线程或回调间共享的状态切换标记，数据由本用例固定。
        var after = new AtomicBoolean();
        // 拦截查询数据库当前维护/管理权限，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 拦截读取有界筛选分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findPage(any())).thenAnswer(i -> {
            // 把状态切换为“业务数据已读”，使接下来的授权复核看到撤权。
            after.set(true);
            // 返回构造脱敏搜索日志的有界分页结果得到的测试数据或业务结果。
            return new SearchAnalyticsPage(List.of(), 1, 1, 20);
        });
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 在列表读取期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回分页结果。
    void listReadThenIdentityChangeWithholdsPage() {
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id = new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 拦截读取有界筛选分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findPage(any())).thenAnswer(i -> {
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回构造脱敏搜索日志的有界分页结果得到的测试数据或业务结果。
            return new SearchAnalyticsPage(List.of(), 0, 1, 20);
        });
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 执行读取有界历史分页并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertCode(() -> service.list(null, null, null, null, null, null, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生读取有界筛选分页。
        verify(repository).findPage(any());
    }

    // 运行给定动作并同时核对 ApiException 类型和约定业务错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 断言执行传入的测试动作会抛出异常 ApiException。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    // 统一断言该动作因 VALIDATION_FAILED 拒绝，而不是访问后端依赖失败。
    private void assertValidation(Runnable action) {
        // 断言执行传入的测试动作会抛出业务错误 输入校验失败（ErrorCode.VALIDATION_FAILED）。
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
