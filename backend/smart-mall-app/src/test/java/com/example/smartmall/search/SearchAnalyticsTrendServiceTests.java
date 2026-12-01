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

// 引入按日搜索趋势服务。
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
// 引入单日请求、空结果、降级、失败计数和平均耗时。
import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
// 引入每日脱敏搜索统计仓储。
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入用户 ID 与令牌声明中的角色/权限集合。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入当前登录身份提供器。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 LocalDate 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDate;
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

// 校验搜索趋势日期范围、缺失日期补零和读取前后的实时权限。
class SearchAnalyticsTrendServiceTests {
    // 把 repository 设为 Mockito 替身，独立控制每日脱敏搜索统计仓储的返回、故障和调用次数。
    private final SearchAnalyticsTrendRepository repository = mock(SearchAnalyticsTrendRepository.class);
    // 把 principals 设为 Mockito 替身，独立控制当前登录身份提供器的返回、故障和调用次数。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 用本例的受控依赖组装 service，测试按日搜索趋势服务的实际实现。
    private final SearchAnalyticsTrendService service = new SearchAnalyticsTrendService(repository, principals);

    // 每个用例执行前重新准备合法桩状态，防止相互污染。
    @BeforeEach
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    void setUp() {
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7, Set.of(), Set.of()))，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(true);
        // 预设按日期读取脱敏搜索趋势聚合返回 List.of()，使本例进入指定业务状态。
        when(repository.findDailyTrends(any(), any())).thenReturn(List.of());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 日期范围内缺失的天补零，有数据的天完整保留仓储聚合值。
    void fillsMissingDaysAndPreservesRepositoryAggregates() {
        // 保存 from：LocalDate，来自调用 LocalDate.parse("2026-10-01")。
        LocalDate from = LocalDate.parse("2026-10-01");
        // 保存 to：LocalDate，来自调用 LocalDate.parse("2026-10-03")。
        LocalDate to = LocalDate.parse("2026-10-03");
        // 预设按日期读取脱敏搜索趋势聚合返回 List.of( new SearchAnalyticsTrendPoint(from, 4, 1, 0, 0, 12.5))，使本例进入指定业务状态。
        when(repository.findDailyTrends(from, to)).thenReturn(List.of(
                new SearchAnalyticsTrendPoint(from, 4, 1, 0, 0, 12.5)));

        // 执行校验范围并补齐每日搜索趋势并保存points，后续核对真实返回字段与当前场景预期。
        var points = service.daily(" 2026-10-01 ", "2026-10-03");

        // 断言points：按顺序恰好包含 new SearchAnalyticsTrendPoint(from, 4, 1, 0, 0, 12.5), new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10…。
        assertThat(points).containsExactly(
                new SearchAnalyticsTrendPoint(from, 4, 1, 0, 0, 12.5),
                new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10-02"), 0, 0, 0, 0, 0),
                new SearchAnalyticsTrendPoint(to, 0, 0, 0, 0, 0));
        // 确认发生按日期读取脱敏搜索趋势聚合。
        verify(repository).findDailyTrends(from, to);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 缺失、格式错误、反向或超过允许长度的日期范围不进入趋势查询。
    void rejectsMissingMalformedReversedAndOverlongRangesBeforeQuery() {
        // 执行校验范围并补齐每日搜索趋势并核对约定的安全异常。
        assertValidation(() -> service.daily(null, "2026-10-03"));
        // 执行校验范围并补齐每日搜索趋势并核对约定的安全异常。
        assertValidation(() -> service.daily("2026/10/01", "2026-10-03"));
        // 执行校验范围并补齐每日搜索趋势并核对约定的安全异常。
        assertValidation(() -> service.daily("2026-10-04", "2026-10-03"));
        // 执行校验范围并补齐每日搜索趋势并核对约定的安全异常。
        assertValidation(() -> service.daily("2026-01-01", "2026-04-01"));
        // 确认 repository 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(repository);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 没有当前登录身份时不执行分析查询。
    void absentAuthenticationStopsBeforeQuery() {
        // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行校验范围并补齐每日搜索趋势并核对未认证（ErrorCode.UNAUTHORIZED）。
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.UNAUTHORIZED);
        // 确认没有发生按日期读取脱敏搜索趋势聚合。
        verify(repository, org.mockito.Mockito.never()).findDailyTrends(any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 当前数据库权限已撤销时不执行分析查询。
    void currentDatabaseRevocationStopsBeforeQuery() {
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行校验范围并补齐每日搜索趋势并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.ACCESS_DENIED);
        // 确认没有发生按日期读取脱敏搜索趋势聚合。
        verify(repository, org.mockito.Mockito.never()).findDailyTrends(any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 在趋势读取过程中撤销数据库当前权限，返回前复核必须扣留趋势点，不能使用读取前的旧授权。
    void trendsReadThenCurrentGrantRevocationWithholdsPoints() {
        // 构造 after：跨线程或回调间共享的状态切换标记，数据由本用例固定。
        var after = new AtomicBoolean();
        // 拦截查询数据库当前维护/管理权限，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 拦截按日期读取脱敏搜索趋势聚合，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findDailyTrends(any(), any())).thenAnswer(i -> {
            // 把状态切换为“业务数据已读”，使接下来的授权复核看到撤权。
            after.set(true);
            // 返回构造单日请求、空结果、降级、失败计数和平均耗时得到的测试数据或业务结果。
            return List.of(new SearchAnalyticsTrendPoint(LocalDate.parse("2026-10-01"), 4, 1, 0, 0, 12.5));
        });
        // 执行校验范围并补齐每日搜索趋势并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.ACCESS_DENIED);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 在趋势读取期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回趋势点。
    void trendsReadThenIdentityChangeWithholdsPoints() {
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id = new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 拦截按日期读取脱敏搜索趋势聚合，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findDailyTrends(any(), any())).thenAnswer(i -> {
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();
        });
        // 执行校验范围并补齐每日搜索趋势并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.ACCESS_DENIED);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    void trendsReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 执行校验范围并补齐每日搜索趋势并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertCode(() -> service.daily("2026-10-01", "2026-10-03"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生按日期读取脱敏搜索趋势聚合。
        verify(repository).findDailyTrends(any(), any());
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
