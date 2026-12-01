// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.catalog.application.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入当前身份与授权类型。
import com.example.smartmall.shared.security.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入用于模拟请求中途身份切换的原子用户 ID。
import java.util.concurrent.atomic.AtomicLong;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 DataAccessResourceFailureException，模拟或核对失败分支的异常语义。
import org.springframework.dao.DataAccessResourceFailureException;

// 校验诊断快照读取的数据库实时授权与版本一致性，而非依赖令牌角色声明。
class ProductIndexDiagnosticSnapshotServiceTests {
    // 把 repository 设为 Mockito 替身，独立控制ProductIndexDiagnosticRepository的返回、故障和调用次数。
    final ProductIndexDiagnosticRepository repository=mock(ProductIndexDiagnosticRepository.class);
    // 把 catalog 设为 Mockito 替身，独立控制当前 MySQL 商品投影和扫描入口的返回、故障和调用次数。
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    // 把 routing 设为 Mockito 替身，独立控制持久化索引代际路由的返回、故障和调用次数。
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 principals 设为 Mockito 替身，独立控制当前登录身份提供器的返回、故障和调用次数。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 用本例的受控依赖组装 service，测试ProductIndexDiagnosticSnapshotService的实际实现。
    final ProductIndexDiagnosticSnapshotService service=new ProductIndexDiagnosticSnapshotService(repository,catalog,routing,indexes,principals);
    // 构造 configured：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract configured=new ProductSearchIndexContract("diagnostic-tests",1,2);
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup() {
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7,Set.of(),Set.of()))，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        // 预设调用 repository.mayRead(7)返回 true，使本例进入指定业务状态。
        when(repository.mayRead(7)).thenReturn(true);
        // 预设生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图返回 Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,4,2,"OFF_SALE",false))，使本例进入指定业务状态。
        when(repository.product(12)).thenReturn(Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,4,2,"OFF_SALE",false)));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new CatalogProductProjectionSnapshot(12,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,4,Optional.empty())));
        // 预设读取部署索引契约返回 configured，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(configured);
        // 预设读取当前持久化代际路由返回 new ProductIndexRoute(3,2,null,null,8)，使本例进入指定业务状态。
        when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(3,2,null,null,8));
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void loadUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductIndexDiagnosticSnapshotService.class.getMethod("load", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 即使身份声明含角色，也必须用当前数据库权限授权诊断。
    @Test void signedClaimsAreNotUsedInsteadOfFreshDatabaseAuthorization() {
        // 断言service.load(12).indexable()：为假。
        assertThat(service.load(12).indexable()).isFalse();
        // 确认发生调用 mayRead(7);，调用次数为 2。
        verify(repository,times(2)).mayRead(7);
    }
    // 身份缺失时在所有 SQL 与目录读取之前拒绝。
    @Test void missingAuthenticationStopsBeforeSql() {
        // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对未认证（ErrorCode.UNAUTHORIZED）。
        error(ErrorCode.UNAUTHORIZED);
        // 确认 repository 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(repository);
    }
    // 当前角色或权限已撤销时不读取商品目录。
    @Test void currentRoleOrPermissionRevocationStopsBeforeCatalog() {
        // 预设调用 repository.mayRead(7)返回 false，使本例进入指定业务状态。
        when(repository.mayRead(7)).thenReturn(false);
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        error(ErrorCode.ACCESS_DENIED);
        // 确认 catalog,routing 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(catalog,routing);
    }
    // 商品在 SQL 不存在属于资源不存在，不能当成 ES 缺文档。
    @Test void missingProductIsNotIndexDocumentAbsence() {
        // 预设生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图返回 Optional.empty()，使本例进入指定业务状态。
        when(repository.product(12)).thenReturn(Optional.empty());
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        error(ErrorCode.RESOURCE_NOT_FOUND);
    }
    // 商品投影版本互相矛盾时不输出索引差异结论。
    @Test void inconsistentCatalogVersionCannotBeCompared() {
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty())));
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        error(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 非法诊断商品标识先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidDiagnosticIdentityIsRejectedBeforeAuthorization() {
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        error(0,ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取当前身份或配置快照。
        verify(principals,never()).current();
        // 确认没有发生调用 mayRead(anyLong());。
        verify(repository,never()).mayRead(anyLong());
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsDiagnosticBeforeProductRead() {
        // 预设调用 repository.mayRead(7)返回 false，使本例进入指定业务状态。
        when(repository.mayRead(7)).thenReturn(false);
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        error(ErrorCode.ACCESS_DENIED);
        // 确认没有发生生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图。
        verify(repository,never()).product(anyLong());
    }
    // 在索引诊断快照过程中撤销数据库当前权限，返回前复核必须扣留快照，不能使用读取前的旧授权。
    @Test void diagnosticThenCurrentGrantRevocationWithholdsSnapshot() {
        // 拦截调用 repository.lastIncrementalSuccessAt(12)，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{
            // 预设调用 repository.mayRead(7)返回 false，使本例进入指定业务状态。
            when(repository.mayRead(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;});
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        error(ErrorCode.ACCESS_DENIED);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingDiagnosticThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 拦截生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.product(12)).thenAnswer(i->{
            // 预设调用 repository.mayRead(7)返回 false，使本例进入指定业务状态。
            when(repository.mayRead(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        error(ErrorCode.ACCESS_DENIED);
    }
    // 在索引诊断快照期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回快照。
    @Test void diagnosticThenIdentityChangeWithholdsSnapshot() {
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of(),Set.of())));
        // 预设调用 repository.mayRead(anyLong())返回 true，使本例进入指定业务状态。
        when(repository.mayRead(anyLong())).thenReturn(true);
        // 拦截调用 repository.lastIncrementalSuccessAt(12)，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;});
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        error(ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void diagnosticThenAuthorizationDependencyFailureIsUnavailable() {
        // 拦截调用 repository.lastIncrementalSuccessAt(12)，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{
            // 预设调用 repository.mayRead(7)抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repository.mayRead(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;});
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        error(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在索引诊断快照后的权限复核中移除身份，必须报未认证并扣留快照。
    @Test void absentAuthenticationDuringDiagnosticRecheckStopsSnapshot() {
        // 拦截调用 repository.lastIncrementalSuccessAt(12)，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.lastIncrementalSuccessAt(12)).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principals.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;});
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对未认证（ErrorCode.UNAUTHORIZED）。
        error(ErrorCode.UNAUTHORIZED);
    }
    // 诊断远程读取后再次读 SQL，发现版本变化即拒绝旧结论。
    @Test void finalFreshSqlReadDetectsVersionChange() {
        // 执行读取数据库状态快照并保存observed，后续核对真实返回字段与当前场景预期。
        var observed=service.load(12);
        // 预设生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图返回 Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,5,2,"OFF_SALE",false))，使本例进入指定业务状态。
        when(repository.product(12)).thenReturn(Optional.of(new ProductIndexDiagnosticRepository.ProductState(12,5,2,"OFF_SALE",false)));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(12)).thenReturn(Optional.of(new CatalogProductProjectionSnapshot(12,5,Optional.empty())));
        // 断言复核快照或确认写入结果会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.confirm(observed)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    // 执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言。
    private void error(ErrorCode code) {
        // 执行执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言并核对约定的安全异常。
        error(12,code);}
    // 执行诊断并核对预期 ApiException 错误码，复用各失败分支的断言。
    private void error(long productId,ErrorCode code) {
        // 断言读取数据库状态快照会抛出异常 ApiException。
        assertThatThrownBy(()->service.load(productId)).isInstanceOf(ApiException.class)
            .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
}
