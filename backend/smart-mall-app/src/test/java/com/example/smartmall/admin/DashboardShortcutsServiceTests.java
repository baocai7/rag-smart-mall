// 声明工作台快捷入口所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 anyLong：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 anySet：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.anySet;
// 引入 eq：提供模拟依赖、行为配置及调用验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 DashboardShortcutsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.DashboardShortcutsService;
// 引入 DashboardShortcutRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardShortcutRepository;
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

// 覆盖工作台快捷入口的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class DashboardShortcutsServiceTests {
    // 取得按当前业务参数计算或拼接得到的值，保存为可注入时钟供后续使用。
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T15:00:00Z"),ZoneOffset.UTC);
    // 创建工作台快捷入口数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final DashboardShortcutRepository repository=mock(DashboardShortcutRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得工作台快捷入口对象，保存为工作台快捷入口应用服务供后续使用。
    final DashboardShortcutsService service=new DashboardShortcutsService(clock,repository,principals);
    // 读取工作台快捷入口并组织返回快照。
    DashboardShortcutsService.Snapshot read(Set<String> roles,String... permissions) { return service.read(new CurrentPrincipal(7,roles,Set.of(permissions))); }
    // 执行指定测试操作，核对 API 异常类型及业务错误码。
    void code(Runnable work,ErrorCode expected) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(expected));
    }
    // currentGrant。
    @BeforeEach void currentGrant() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true);
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void missingIdentityAndRolesWithoutAnyAuthorizedWorkAreaAreDenied() {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->service.read(null)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->read(Set.of("CUSTOMER"),"catalog:manage","health:read")).isInstanceOf(ApiException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->read(Set.of("PRODUCT_OPERATOR"))).isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).mayRead(anyLong(), anySet());
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void productIndexNeedsBothPermissionsAndKnowledgeDoesNotBorrowCatalogAuthority() {
        // 取得Set经 of 处理得到的业务值，保存为onlyCatalog供后续使用。
        var onlyCatalog=read(Set.of("PRODUCT_OPERATOR"),"catalog:manage");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(onlyCatalog.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS");
        // 取得按当前业务参数计算或拼接得到的值，保存为knowledge供后续使用。
        var knowledge=read(Set.of("PRODUCT_OPERATOR"),"knowledge:manage","index-job:manage");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(knowledge.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("KNOWLEDGE_SOURCES","KNOWLEDGE_JOBS");
        // 取得按当前业务参数计算或拼接得到的值，保存为index供后续使用。
        var index=read(Set.of("PRODUCT_OPERATOR"),"catalog:manage","index-job:manage");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(index.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS","PRODUCT_INDEX_JOBS");
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void supportAndFulfillmentShowOnlyIndividuallyAuthorizedLinks() {
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(read(Set.of("CUSTOMER_SERVICE"),"faq:manage").items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("FAQ_REVIEW");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(read(Set.of("FULFILLMENT_OPERATOR"),"inventory:manage").items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("INVENTORY_ADJUSTMENTS");
    }
    // 回归场景 platformRoleDoesNotImplicitlyTakeOtherWorkRoleShortcuts：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    @Test void platformRoleDoesNotImplicitlyTakeOtherWorkRoleShortcuts() {
        // 取得Set经 of 处理得到的业务值，保存为本次处理结果供后续使用。
        var result=read(Set.of("PLATFORM_ADMIN"),"health:read","audit:read","rbac:manage","catalog:manage","fulfillment:manage","faq:manage");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("PLATFORM_HEALTH","AUDIT_LOGS","RBAC_ASSIGNMENTS");
    }
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void multipleRolesHaveStableUniqueUnionAndPermissionRemovalTakesEffectOnNextProjection() {
        // 取得Set经 of 处理得到的业务值，保存为角色集合供后续使用。
        var roles=Set.of("PRODUCT_OPERATOR","CUSTOMER_SERVICE");
        // 取得按当前业务参数计算或拼接得到的值，保存为combined供后续使用。
        var combined=read(roles,"catalog:manage","cs-conversation:read","faq:manage");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(combined.items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS","SUPPORT_CONVERSATIONS","FAQ_REVIEW");
        // 断言实际值等于预期 clock.instant()，核对当前场景的业务结果。
        assertThat(combined.generatedAt()).isEqualTo(clock.instant());
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(read(roles,"catalog:manage").items()).extracting(DashboardShortcutsService.Shortcut::code).containsExactly("CATALOG_PRODUCTS");
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->combined.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void destinationsAreFixedLocalPathsAndP1CapabilitiesAreNotSuggested() {
        // 取得按当前业务参数计算或拼接得到的值，保存为本次处理结果供后续使用。
        var result=read(Set.of("PRODUCT_OPERATOR","CUSTOMER_SERVICE","FULFILLMENT_OPERATOR","PLATFORM_ADMIN"),"catalog:manage","index-job:manage","knowledge:manage","cs-conversation:read","faq:manage","fulfillment:manage","inventory:manage","health:read","audit:read","rbac:manage","mcp-tool:manage","cs-conversation:takeover","ai-quality:read");
        // 断言集合条数符合当前分页、历史或过滤场景。
        assertThat(result.items()).hasSize(11);
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(result.items()).allMatch(i->i.route().startsWith("/") && !i.route().startsWith("//") && !i.route().contains("?") && !i.route().contains(":"));
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(result.items()).extracting(DashboardShortcutsService.Shortcut::route).doesNotContain("/cs/takeover","/cs/quality","/cs/golden-set","/governance/mcp");
    }
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void currentDatabaseRevocationStopsShortcutsBeforeReturn() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), anySet())).thenReturn(false);
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
        // 验证核实当前数据库授权是否允许读取已按预期执行。
        verify(repository).mayRead(eq(7L), eq(Set.of("CATALOG_PRODUCTS")));
    }
    // 验证操作期间数据库权限被撤销时拒绝返回数据或成功结果，并保持授权错误优先级。
    @Test void projectionThenCurrentGrantRevocationWithholdsShortcuts() {
        // 取得AtomicBoolean对象，保存为变更后的状态供后续使用。
        var after=new AtomicBoolean();
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(i->{
            // 取得变更后的状态经 get 处理得到的业务值，保存为经数据库当前授权筛出的指标供后续使用。
            boolean allowed=!after.get();
            // 向变更后的状态更新测试状态或当前值。
            after.set(true);
            // 返回经数据库当前授权筛出的指标。
            return allowed;
        });
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
        // 核对依赖的调用次数，验证前置授权与返回前复核等流程均已执行。
        verify(repository,times(2)).mayRead(eq(7L), eq(Set.of("CATALOG_PRODUCTS")));
    }
    // 验证操作途中当前用户身份变化时拒绝返回原身份的数据或成功结果。
    @Test void projectionThenIdentityChangeWithholdsShortcuts() {
        // 取得AtomicLong对象，保存为记录 ID供后续使用。
        var id=new AtomicLong(7);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        // 通过回调模拟依赖执行期间的状态变化或权限撤销。
        when(repository.mayRead(eq(7L), anySet())).thenAnswer(i->{
            // 向记录 ID更新测试状态或当前值。
            id.set(8);
            // 返回当前格式、状态、成员或数量检查的布尔判定。
            return true;
        });
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
    }
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void currentAuthorizationDependencyFailureIsUnavailable() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.mayRead(eq(7L), anySet())).thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void projectionThenAuthorizationDependencyFailureIsUnavailable() {
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(eq(7L), anySet())).thenReturn(true)
                // 让模拟依赖抛出合成故障，验证失败时不返回数据或成功。
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核对依赖的调用次数，验证前置授权与返回前复核等流程均已执行。
        verify(repository,times(2)).mayRead(eq(7L), eq(Set.of("CATALOG_PRODUCTS")));
    }
    // 验证当前请求没有有效登录身份时立即返回未认证，且不执行后续查询或写入。
    @Test void absentAuthenticationDuringCurrentCheckStopsShortcutsBeforeReturn() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).mayRead(anyLong(), anySet());
    }
    // 验证传入操作者与当前认证身份不一致时立即拒绝。
    @Test void actorIdentityMismatchStopsShortcutsBeforeReturn() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage"))));
        // 设定模拟依赖对核实当前数据库授权是否允许读取的返回值，准备当前场景所需前提。
        when(repository.mayRead(anyLong(), anySet())).thenReturn(true);
        // 校验健康状态只使用允许的公开编码。
        code(()->read(Set.of("PRODUCT_OPERATOR"),"catalog:manage"),ErrorCode.ACCESS_DENIED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).mayRead(anyLong(), anySet());
    }
}
