// 声明工作台待办任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 any：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 eq：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 DashboardTasksService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.DashboardTasksService;
// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 *：处理业务时间、时区及有效期。
import java.time.*;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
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

// 覆盖工作台待办任务的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class DashboardTasksServiceTests {
    // 创建工作台待办任务数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final DashboardTaskRepository repository=mock(DashboardTaskRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得按当前业务参数计算或拼接得到的值，保存为可注入时钟供后续使用。
    final Clock clock=Clock.fixed(Instant.parse("2026-10-25T00:00:00Z"),ZoneOffset.UTC);
    // 取得工作台待办任务对象，保存为工作台待办任务应用服务供后续使用。
    final DashboardTasksService service=new DashboardTasksService(repository,clock,principals);
    // 取得CurrentPrincipal对象，保存为product供后续使用。
    final CurrentPrincipal product=new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","knowledge:manage","index-job:manage"));
    // 构造并校验查询条件，限定筛选范围及读取上限。
    DashboardTaskQuery query(DashboardMetric metric) { return new DashboardTaskQuery(metric,1,10); }
    // row。
    DashboardTaskRepository.Row row(String type,String status,String error) { return new DashboardTaskRepository.Row("9","8",type,status,LocalDateTime.of(2026,10,25,0,0),error); }
    // 执行指定测试操作，核对 API 异常类型及业务错误码。
    void code(Runnable work,ErrorCode code) { assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(code)); }
    // currentGrant。
    @BeforeEach void currentGrant() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(product));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), any())).thenReturn(true);
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void unauthorizedActorsNeverReachTheTaskRepository() {
        // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.CATALOG_REVIEW);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(null,query),ErrorCode.UNAUTHORIZED);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),product.permissions()),query),ErrorCode.ACCESS_DENIED);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(new CurrentPrincipal(7,Set.of("CUSTOMER_SERVICE"),product.permissions()),query),ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void eachMetricRequiresItsOwnCompletePermissionSet() {
        // 取得CurrentPrincipal对象，保存为partial供后续使用。
        var partial=new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","knowledge:manage"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(partial,query(DashboardMetric.PRODUCT_INDEX_FAILURES)),ErrorCode.ACCESS_DENIED);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(partial,query(DashboardMetric.KNOWLEDGE_INDEX_FAILURES)),ErrorCode.ACCESS_DENIED);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("index-job:manage")),query(DashboardMetric.PRODUCT_INDEX_FAILURES)),ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void productReviewProjectsOnlyIdentifiersStatusAndFixedLocalRoute() {
        // 取得Page对象，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.CATALOG_REVIEW);when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null))));
        // 取得读取工作台待办任务并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result=service.read(product,query);assertThat(result.generatedAt()).isEqualTo(clock.instant());assertThat(result.total()).isEqualTo(1);
        // 断言实际值等于预期 "/catalog/products/8"，核对当前场景的业务结果。
        assertThat(result.items().getFirst().route()).isEqualTo("/catalog/products/8");assertThat(result.items().getFirst().errorCode()).isNull();
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void indexFailureRoutesRemainBoundedAndDoNotAuthorizeRetry() {
        // 逐项处理List经 of 处理得到的业务值，使每条记录遵循相同业务规则。
        for(var metric:List.of(DashboardMetric.PRODUCT_INDEX_FAILURES,DashboardMetric.KNOWLEDGE_INDEX_FAILURES)) {
            // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
            var query=query(metric);String type=metric==DashboardMetric.PRODUCT_INDEX_FAILURES?"PRODUCT_DELETE":"KNOWLEDGE_INDEX";
            // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row(type,"FAILED","INDEX_JOB_FAILED"))));
            // 取得读取工作台待办任务并组织返回快照的结果，保存为本次处理结果供后续使用。
            var result=service.read(product,query);assertThat(result.items().getFirst().route()).isEqualTo(metric==DashboardMetric.PRODUCT_INDEX_FAILURES?"/index-sync":"/knowledge/jobs");
            // 断言实际值等于预期 "INDEX_JOB_FAILED"，核对当前场景的业务结果。
            assertThat(result.items().getFirst().errorCode()).isEqualTo("INDEX_JOB_FAILED");
        }
    }
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void databaseFailureIs503WithoutInventingAnEmptyPage() {
        // 取得DataAccessResourceFailureException 异常对象，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.CATALOG_REVIEW);when(repository.findPage(query)).thenThrow(new DataAccessResourceFailureException("synthetic-private-db-body"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.read(product,query)).hasMessage("Dashboard tasks are temporarily unavailable.");
    }
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    @Test void invalidProjectionFailsClosedRatherThanLeakingForeignOrUnsafeRows() {
        // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.PRODUCT_INDEX_FAILURES);
        // 逐项处理按当前业务参数计算或拼接得到的值，使每条记录遵循相同业务规则。
        for(var invalid:List.of(row("KNOWLEDGE_INDEX","FAILED","INDEX_JOB_FAILED"),row("PRODUCT_UPSERT","RETRY_WAIT","INDEX_JOB_FAILED"),row("PRODUCT_UPSERT","FAILED","synthetic-private-error"))) {
            // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
            when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(invalid)));
            // 校验健康状态只使用允许的公开编码。
            code(()->service.read(product,query),ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
    }
    // 回归场景 queryBoundsAndBeyondLastPageAreExplicit：验证约定的异常类型。
    @Test void queryBoundsAndBeyondLastPageAreExplicit() {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->new DashboardTaskQuery(null,1,10)).isInstanceOf(IllegalArgumentException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->new DashboardTaskQuery(DashboardMetric.CATALOG_REVIEW,201,10)).isInstanceOf(IllegalArgumentException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->new DashboardTaskQuery(DashboardMetric.CATALOG_REVIEW,1,51)).isInstanceOf(IllegalArgumentException.class);
        // 取得DashboardTaskQuery对象，保存为已校验的查询条件供后续使用。
        var query=new DashboardTaskQuery(DashboardMetric.CATALOG_REVIEW,2,10);when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of()));
        // 取得读取工作台待办任务并组织返回快照的结果，保存为empty供后续使用。
        var empty=service.read(product,query);assertThat(empty.total()).isEqualTo(1);assertThat(empty.items()).isEmpty();
    }
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void currentDatabaseRevocationStopsTasksBeforeQuery() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), any())).thenReturn(false);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).findPage(any());
    }
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void pageThenCurrentGrantRevocationWithholdsTasks() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after=new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(eq(7L), any())).thenAnswer(i->!after.get());
        // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.CATALOG_REVIEW);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findPage(query)).thenAnswer(i->{
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 构造并返回Page对象，字段按下方实参组织。
            return new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null)));
        });
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query),ErrorCode.ACCESS_DENIED);
        // 验证按筛选条件查询总数和当前页数据已按预期执行。
        verify(repository).findPage(query);
    }
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void pageThenIdentityChangeWithholdsTasks() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id=new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),product.roles(),product.permissions())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
        // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.CATALOG_REVIEW);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.findPage(query)).thenAnswer(i->{
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 构造并返回Page对象，字段按下方实参组织。
            return new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null)));
        });
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query),ErrorCode.ACCESS_DENIED);
    }
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void currentAuthorizationDependencyFailureIsUnavailable() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.mayRead(eq(7L), any())).thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).findPage(any());
    }
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void pageThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), any())).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 取得构造并校验查询条件，限定筛选范围及读取上限的结果，保存为已校验的查询条件供后续使用。
        var query=query(DashboardMetric.CATALOG_REVIEW);
        // 设定模拟依赖对按筛选条件查询总数和当前页数据的返回值，准备当前场景所需前提。
        when(repository.findPage(query)).thenReturn(new DashboardTaskRepository.Page(1,List.of(row("PRODUCT_REVIEW","PENDING_REVIEW",null))));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证按筛选条件查询总数和当前页数据已按预期执行。
        verify(repository).findPage(query);
    }
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void absentAuthenticationDuringCurrentCheckStopsTasksBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).findPage(any());
    }
    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    @Test void actorIdentityMismatchStopsTasksBeforeQuery() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8,product.roles(),product.permissions())));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), any())).thenReturn(true);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(product,query(DashboardMetric.CATALOG_REVIEW)),ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).findPage(any());
    }
}
