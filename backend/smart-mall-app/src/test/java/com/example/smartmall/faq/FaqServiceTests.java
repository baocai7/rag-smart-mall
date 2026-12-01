// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyInt：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 isNull：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.isNull;
// 引入 nullable：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.nullable;
// 引入 mock：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.mock;
// 引入 never：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.never;
// 引入 verify：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.when;

// 引入 FaqService：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.application.FaqService;
// 引入 FaqApprovalResult：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqApprovalResult;
// 引入 FaqDetail：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqDetail;
// 引入 FaqPage：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqPage;
// 引入 FaqRepository：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqRepository;
// 引入 FaqSummary：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqSummary;
// 引入 FaqVersionSummary：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqVersionSummary;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：处理业务时间、时区及有效期。
import java.time.Clock;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 AtomicBoolean：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong：控制测试中的并发状态或原子标记。
import java.util.concurrent.atomic.AtomicLong;
// 引入 BeforeEach：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessResourceFailureException;

// 覆盖FAQ 问答与审核流程的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class FaqServiceTests {
    // 创建FAQ 问答与审核流程数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    private final FaqRepository repository = mock(FaqRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 取得FAQ 问答与审核流程对象，保存为FAQ 问答与审核流程应用服务供后续使用。
    private final FaqService service = new FaqService(repository, Clock.systemUTC(), new TraceIdGenerator(), principals);

    // 每个用例运行前准备独立的测试前置条件。
    @BeforeEach
    // 准备FAQ 问答与审核流程测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void setUp() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true);
        // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
        when(repository.findPage(any(), any(), anyInt(), anyInt())).thenReturn(new FaqPage(List.of(), 0, 1, 20));
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 normalizesFiltersAndAppliesBoundedPaginationDefaults：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void normalizesFiltersAndAppliesBoundedPaginationDefaults() {
        // 读取FAQ 问答与审核流程列表。
        service.list(" 8 ", " enabled ", "2", "50");
        // 验证按筛选条件查询总数和当前页数据已按预期执行。
        verify(repository).findPage(8L, "ENABLED", 2, 50);
        // 读取FAQ 问答与审核流程列表。
        service.list(null, null, null, null);
        // 验证按筛选条件查询总数和当前页数据已按预期执行。
        verify(repository).findPage(null, null, 1, 20);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedFiltersAndOutOfBoundsPaginationBeforeQuery() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.list("0", null, null, null));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.list("not-id", null, null, null));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.list(null, "DELETED", null, null));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.list(null, null, "10001", null));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.list(null, null, null, "101"));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findPage(any(), any(), anyInt(), anyInt());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsBeforeQuery() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findPage(any(), any(), anyInt(), anyInt());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void listReadThenCurrentGrantRevocationWithholdsPage() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findPage(isNull(), isNull(), anyInt(), anyInt())).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 构造并返回FAQ 分页结果对象，字段按下方实参组织。
            return new FaqPage(List.of(), 1, 1, 20);
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void listReadThenIdentityChangeWithholdsPage() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findPage(isNull(), isNull(), anyInt(), anyInt())).thenAnswer(i -> {
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 构造并返回FAQ 分页结果对象，字段按下方实参组织。
            return new FaqPage(List.of(), 0, 1, 20);
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.list(null, null, null, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证按筛选条件查询总数和当前页数据已按预期执行。
        verify(repository).findPage(isNull(), isNull(), anyInt(), anyInt());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedDetailIdBeforeQuery() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.detail("0"));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.detail("not-id"));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findDetail(anyLong());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsDetailBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.detail("8"), ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findDetail(anyLong());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsDetailBeforeQuery() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.detail("8"), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, org.mockito.Mockito.never()).findDetail(anyLong());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void detailReadThenCurrentGrantRevocationWithholdsFaq() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findDetail(8)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回构造包含问答版本的 FAQ 详情夹具的结果。
            return detail(8);
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.detail("8"), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findDetail(9)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.detail("9"), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void detailReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对查询 FAQ 主记录及其问答、知识版本和索引任务详情的返回值，准备当前场景所需前提。
        when(repository.findDetail(8)).thenReturn(detail(8));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.detail("8"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证查询 FAQ 主记录及其问答、知识版本和索引任务详情已按预期执行。
        verify(repository).findDetail(8);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedCreateFieldsBeforeWrite() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.create("0", "Returns", "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.create(null, " ", "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.create(null, "Returns", "",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.create(null, "Returns", "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                " ", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.create(null, "Returns", "Can I return it?",
                // 传入约定的文本或状态常量、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", LocalDateTime.parse("2026-11-02T00:00:00"),
                // 传入按当前业务参数计算或拼接得到的值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                LocalDateTime.parse("2026-11-01T00:00:00"), actor()));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsCreateBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::create, ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).productExists(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsCreateBeforeWrite() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::create, ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).productExists(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void createWriteThenCurrentGrantRevocationWithholdsFaq() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对创建FAQ 问答与审核流程记录的返回值，准备当前场景所需前提。
        when(repository.create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(1);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::create, ErrorCode.ACCESS_DENIED);
        // 验证创建FAQ 问答与审核流程记录已按预期执行。
        verify(repository).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void createWriteThenIdentityChangeWithholdsFaq() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 设定模拟依赖对创建FAQ 问答与审核流程记录的返回值，准备当前场景所需前提。
        when(repository.create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向记录 ID更新测试状态或当前值。
                    id.set(8);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(1);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::create, ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingCreateProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.productExists(9)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回当前格式、状态、成员或数量检查的布尔判定。
            return false;
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> service.create("9", "Returns", "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void createWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对创建FAQ 问答与审核流程记录的返回值，准备当前场景所需前提。
        when(repository.create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(detail(1));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::create, ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证创建FAQ 问答与审核流程记录已按预期执行。
        verify(repository).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedDraftFieldsBeforeWrite() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> draft("0", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> draft("not-id", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.createDraftVersion("8", -1, "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.createDraftVersion("8", 0, " ",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.createDraftVersion("8", 0, "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.createDraftVersion("8", 0, "Can I return it?",
                // 传入约定的文本或状态常量、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", LocalDateTime.parse("2026-11-02T00:00:00"),
                // 传入按当前业务参数计算或拼接得到的值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                LocalDateTime.parse("2026-11-01T00:00:00"), actor()));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsDraftBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::draft, ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsDraftBeforeWrite() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::draft, ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void draftWriteThenCurrentGrantRevocationWithholdsFaq() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对校验 FAQ 预期版本并新增问答草稿版本的返回值，准备当前场景所需前提。
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::draft, ErrorCode.ACCESS_DENIED);
        // 验证校验 FAQ 预期版本并新增问答草稿版本已按预期执行。
        verify(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void draftWriteThenIdentityChangeWithholdsFaq() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 设定模拟依赖对校验 FAQ 预期版本并新增问答草稿版本的返回值，准备当前场景所需前提。
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向记录 ID更新测试状态或当前值。
                    id.set(8);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::draft, ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingDraftFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对校验 FAQ 预期版本并新增问答草稿版本的返回值，准备当前场景所需前提。
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                    throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> draft("9", 0), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void draftWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对校验 FAQ 预期版本并新增问答草稿版本的返回值，准备当前场景所需前提。
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(detail(8));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::draft, ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证校验 FAQ 预期版本并新增问答草稿版本已按预期执行。
        verify(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedUpdateDraftFieldsBeforeWrite() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> update("0", "9", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> update("8", "0", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.updateDraft("8", "9", -1, "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.updateDraft("8", "9", 0, " ",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.updateDraft("8", "9", 0, "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "", null, null, actor()));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> service.updateDraft("8", "9", 0, "Can I return it?",
                // 传入约定的文本或状态常量、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", LocalDateTime.parse("2026-11-02T00:00:00"),
                // 传入按当前业务参数计算或拼接得到的值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                LocalDateTime.parse("2026-11-01T00:00:00"), actor()));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsUpdateDraftBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::update, ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsUpdateDraftBeforeWrite() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::update, ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void updateDraftWriteThenCurrentGrantRevocationWithholdsFaq() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对仅允许更新仍为草稿且未审核关联知识的 FAQ 版本的返回值，准备当前场景所需前提。
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::update, ErrorCode.ACCESS_DENIED);
        // 验证仅允许更新仍为草稿且未审核关联知识的 FAQ 版本已按预期执行。
        verify(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void updateDraftWriteThenIdentityChangeWithholdsFaq() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 设定模拟依赖对仅允许更新仍为草稿且未审核关联知识的 FAQ 版本的返回值，准备当前场景所需前提。
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向记录 ID更新测试状态或当前值。
                    id.set(8);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::update, ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingUpdateDraftFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对仅允许更新仍为草稿且未审核关联知识的 FAQ 版本的返回值，准备当前场景所需前提。
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                    throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> update("9", "9", 0), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void updateDraftWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对仅允许更新仍为草稿且未审核关联知识的 FAQ 版本的返回值，准备当前场景所需前提。
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(detail(8));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::update, ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证仅允许更新仍为草稿且未审核关联知识的 FAQ 版本已按预期执行。
        verify(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedSubmitFieldsBeforeWrite() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> submit("0", "9", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> submit("8", "0", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> submit("8", "9", -1));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsSubmitBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::submit, ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsSubmitBeforeWrite() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::submit, ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void submitWriteThenCurrentGrantRevocationWithholdsFaq() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对将合法 FAQ 草稿提交审核，并递增主记录版本的返回值，准备当前场景所需前提。
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::submit, ErrorCode.ACCESS_DENIED);
        // 验证将合法 FAQ 草稿提交审核，并递增主记录版本已按预期执行。
        verify(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void submitWriteThenIdentityChangeWithholdsFaq() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 设定模拟依赖对将合法 FAQ 草稿提交审核，并递增主记录版本的返回值，准备当前场景所需前提。
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向记录 ID更新测试状态或当前值。
                    id.set(8);
                    // 返回构造包含问答版本的 FAQ 详情夹具的结果。
                    return detail(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::submit, ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingSubmitFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对将合法 FAQ 草稿提交审核，并递增主记录版本的返回值，准备当前场景所需前提。
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                    throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> submit("9", "9", 0), ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void submitWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对将合法 FAQ 草稿提交审核，并递增主记录版本的返回值，准备当前场景所需前提。
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(detail(8));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::submit, ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证将合法 FAQ 草稿提交审核，并递增主记录版本已按预期执行。
        verify(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void rejectsMalformedApproveFieldsBeforeWrite() {
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> approve("0", "9", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> approve("8", "0", 0));
        // 断言非法输入返回参数校验失败。
        assertValidation(() -> approve("8", "9", -1));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    void absentAuthenticationStopsApproveBeforeWrite() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::approve, ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findDetail(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void currentDatabaseRevocationStopsApproveBeforeWrite() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::approve, ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).findDetail(anyLong());
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void approveWriteThenCurrentGrantRevocationWithholdsResult() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 设定模拟依赖对查询 FAQ 主记录及其问答、知识版本和索引任务详情的返回值，准备当前场景所需前提。
        when(repository.findDetail(8)).thenReturn(pending(8, 9));
        // 设定模拟依赖对锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务的返回值，准备当前场景所需前提。
        when(repository.approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向变更后的状态更新测试状态或当前值。
                    after.set(true);
                    // 返回构造 FAQ 审核成功的合成结果的结果。
                    return approval(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::approve, ErrorCode.ACCESS_DENIED);
        // 验证锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务已按预期执行。
        verify(repository).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    void approveWriteThenIdentityChangeWithholdsResult() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id = new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 设定模拟依赖对查询 FAQ 主记录及其问答、知识版本和索引任务详情的返回值，准备当前场景所需前提。
        when(repository.findDetail(8)).thenReturn(pending(8, 9));
        // 设定模拟依赖对锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务的返回值，准备当前场景所需前提。
        when(repository.approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()))
                // 在模拟调用执行时更改身份或授权状态，复现操作中途撤权的场景。
                .thenAnswer(i -> {
                    // 向记录 ID更新测试状态或当前值。
                    id.set(8);
                    // 返回构造 FAQ 审核成功的合成结果的结果。
                    return approval(8);
                });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::approve, ErrorCode.ACCESS_DENIED);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    void missingApproveFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after = new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findDetail(9)).thenAnswer(i -> {
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
        });
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(() -> approve("9", "9", 0), ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository, never()).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    void approveWriteThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(7)).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 设定模拟依赖对查询 FAQ 主记录及其问答、知识版本和索引任务详情的返回值，准备当前场景所需前提。
        when(repository.findDetail(8)).thenReturn(pending(8, 9));
        // 设定模拟依赖对锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务的返回值，准备当前场景所需前提。
        when(repository.approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()))
                // 设置模拟依赖的返回记录或状态，为后续断言准备确定输入。
                .thenReturn(approval(8));
        // 执行被测操作，并断言抛出的 API 业务错误码。
        assertCode(this::approve, ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务已按预期执行。
        verify(repository).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                // 设置 Mockito 参数匹配规则，限定所配置或验证的依赖调用范围。
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    // 准备FAQ 问答与审核流程测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    private CurrentPrincipal actor() {
        // 构造并返回CurrentPrincipal对象，字段按下方实参组织。
        return new CurrentPrincipal(7, Set.of("CUSTOMER_SERVICE"), Set.of("faq:manage"));
    }

    // 创建FAQ 问答与审核流程记录。
    private void create() {
        // 创建FAQ 问答与审核流程记录。
        service.create(null, "Returns", "Can I return it?", "Yes within seven days.",
                // 传入空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                null, null, actor());
    }

    // 调用 FAQ 新建草稿版本入口。
    private void draft() {
        // 调用 FAQ 新建草稿版本入口。
        draft("8", 0);
    }

    // 调用 FAQ 新建草稿版本入口。
    private void draft(String faqId, int expectedFaqVersion) {
        // 校验 FAQ 预期版本并新增问答草稿版本。
        service.createDraftVersion(faqId, expectedFaqVersion, "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor());
    }

    // 更新FAQ 问答与审核流程记录。
    private void update() {
        // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
        update("8", "9", 0);
    }

    // 更新FAQ 问答与审核流程记录。
    private void update(String faqId, String versionId, int expectedFaqVersion) {
        // 仅允许更新仍为草稿且未审核关联知识的 FAQ 版本。
        service.updateDraft(faqId, versionId, expectedFaqVersion, "Can I return it?",
                // 传入约定的文本或状态常量、空值、空值、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                "Yes within seven days.", null, null, actor());
    }

    // 将合法 FAQ 草稿提交审核，并递增主记录版本。
    private void submit() {
        // 将合法 FAQ 草稿提交审核，并递增主记录版本。
        submit("8", "9", 0);
    }

    // 将合法 FAQ 草稿提交审核，并递增主记录版本。
    private void submit(String faqId, String versionId, int expectedFaqVersion) {
        // 将合法 FAQ 草稿提交审核，并递增主记录版本。
        service.submit(faqId, versionId, expectedFaqVersion, actor());
    }

    // 审核待审 FAQ，构造知识正文及幂等摘要，原子创建知识索引任务。
    private void approve() {
        // 审核待审 FAQ，构造知识正文及幂等摘要，原子创建知识索引任务。
        approve("8", "9", 0);
    }

    // 审核待审 FAQ，构造知识正文及幂等摘要，原子创建知识索引任务。
    private void approve(String faqId, String versionId, int expectedFaqVersion) {
        // 审核待审 FAQ，构造知识正文及幂等摘要，原子创建知识索引任务。
        service.approve(faqId, versionId, expectedFaqVersion, actor());
    }

    // pending。
    private FaqDetail pending(long faqId, long versionId) {
        // 构造并返回FAQ 详情及版本列表对象，字段按下方实参组织。
        return new FaqDetail(new FaqSummary(faqId, "FAQ-"+faqId, null, "Synthetic", "ENABLED", 0,
                // 传入空值、空值、空值、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                null, null, null, LocalDateTime.parse("2026-11-01T00:00:00")),
                // 传入FAQ 问答版本对象，对应上方调用或结果构造中的参数。
                List.of(new FaqVersionSummary(versionId, 1, "Can I return it?", "Yes within seven days.",
                        // 传入约定的文本或状态常量、空值、空值、空值、空值、空值，按上方方法或记录构造器的参数顺序绑定。
                        "PENDING_REVIEW", null, null, null, null, null, null, null, 8,
                        // 传入空值、空值、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                        null, null, LocalDateTime.parse("2026-11-01T00:00:00"))));
    }

    // 构造 FAQ 审核成功的合成结果。
    private FaqApprovalResult approval(long faqId) {
        // 构造并返回FAQ 审核与知识索引入队结果对象，字段按下方实参组织。
        return new FaqApprovalResult(detail(faqId), 1, 2, 3, "KB1");
    }

    // 构造包含问答版本的 FAQ 详情夹具。
    private FaqDetail detail(long id) {
        // 构造并返回FAQ 详情及版本列表对象，字段按下方实参组织。
        return new FaqDetail(new FaqSummary(id, "FAQ-"+id, null, "Synthetic", "ENABLED", 0,
                // 传入空值、空值、空值、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                null, null, null, LocalDateTime.parse("2026-11-01T00:00:00")), List.of());
    }

    // 执行被测操作，并断言抛出的 API 业务错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 断言实际值等于预期 code)，核对当前场景的业务结果。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    // 断言非法输入返回参数校验失败。
    private void assertValidation(Runnable action) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action::run)
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(ApiException.class)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值等于预期 ErrorCode.VALIDATION_FAILED)，核对当前场景的业务结果。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
