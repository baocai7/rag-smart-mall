// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入本目录共享的重建任务夹具。
import static com.example.smartmall.search.ProductRebuildFixtures.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入当前身份与授权类型。
import com.example.smartmall.shared.security.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入用于模拟请求中途身份切换的原子用户 ID。
import java.util.concurrent.atomic.AtomicLong;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 DataAccessResourceFailureException，模拟或核对失败分支的异常语义。
import org.springframework.dao.DataAccessResourceFailureException;

// 校验清理快照事务与路由一致性，防止权限或身份在读取过程中变化后泄露结果。
class ProductIndexCleanupSnapshotServiceTests {
    // 把 repo 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    // 把 routing 设为 Mockito 替身，独立控制持久化索引代际路由的返回、故障和调用次数。
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 principals 设为 Mockito 替身，独立控制当前登录身份提供器的返回、故障和调用次数。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 构造 configured：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract configured=new ProductSearchIndexContract(NS,1,2);
    // 用本例的受控依赖组装 service，测试清理候选的数据库快照与实时授权的实际实现。
    final ProductIndexCleanupSnapshotService service=new ProductIndexCleanupSnapshotService(repo,routing,indexes,principals,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage")))，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(true);
        // 预设读取部署索引契约返回 configured，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(configured);
        // 预设读取当前持久化代际路由返回 new ProductIndexRoute(2,2,null,null,1)，使本例进入指定业务状态。
        when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(2,2,null,null,1));
        // 预设查询当前命名空间未决任务返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.activeJob(NS)).thenReturn(Optional.empty());
        // 预设读取该代际已发布任务证明返回 Optional.of(status(job(2,3,100,10,3),"PUBLISHED",null))，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,2)).thenReturn(Optional.of(status(job(2,3,100,10,3),"PUBLISHED",null)));
        // 预设读取有界历史分页返回 List.of()，使本例进入指定业务状态。
        when(repo.list(NS,null,11)).thenReturn(List.of());}
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void loadUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductIndexCleanupSnapshotService.class.getMethod("load", Long.class, int.class)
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
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void confirmUsesShortRepeatableReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductIndexCleanupSnapshotService.class.getMethod("confirm", ProductIndexCleanupSnapshotService.Snapshot.class)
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
    // 路由核对后权限被撤销时扣留清理预览，不能返回先前快照。
    @Test void confirmThenCurrentGrantRevocationAfterRouteCheckWithholdsPreview(){
        // 执行读取数据库状态快照并保存snapshot，后续核对真实返回字段与当前场景预期。
        var snapshot=service.load(null,10);
        // 拦截查询当前命名空间未决任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.activeJob(NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 断言复核快照或确认写入结果会抛出业务错误 当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertThatThrownBy(()->service.confirm(snapshot)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 远程观测前后都重新读取当前权限，已撤销授权不得确认预览。
    @Test void currentPermissionIsRequiredBothBeforeAndAfterRemoteObservation(){
        // 执行读取数据库状态快照并保存snapshot，后续核对真实返回字段与当前场景预期。
        var snapshot=service.load(null,10);
        // 断言受保护回滚代际（snapshot.rollbackGeneration()）：等于 1。
        assertThat(snapshot.rollbackGeneration()).isEqualTo(1);
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 断言复核快照或确认写入结果会抛出业务错误 当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertThatThrownBy(()->service.confirm(snapshot)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));}
    // 构建代绑定缺少对应任务时不能生成可信清理快照。
    @Test void orphanBuildingBindingFailsClosed(){
        // 预设读取当前持久化代际路由返回 new ProductIndexRoute(1,2,2,10L,1)，使本例进入指定业务状态。
        when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(1,2,2,10L,1));
        // 执行读取数据库状态快照并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.load(null,10),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 路由修订号变化使旧预览失效，防止基于陈旧代际清理。
    @Test void changedRoutingRevisionInvalidatesPreview(){
        // 执行读取数据库状态快照并保存s，后续核对真实返回字段与当前场景预期。
        var s=service.load(null,10);
        // 预设读取当前持久化代际路由返回 new ProductIndexRoute(2,2,null,null,2)，使本例进入指定业务状态。
        when(routing.resolve(configured)).thenReturn(new ProductIndexRoute(2,2,null,null,2));
        // 断言复核快照或确认写入结果会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.confirm(s)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
    // 未认证或输入边界不合法时不读取清理历史。
    @Test void authenticationAndBoundsAreCheckedBeforeCatalogReads(){
        // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.empty());
        // 断言读取数据库状态快照会抛出业务错误 未认证（ErrorCode.UNAUTHORIZED）。
        assertThatThrownBy(()->service.load(null,10)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),any(),anyInt());}
    // 非法清理快照分页边界先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidCleanupSnapshotBoundsAreRejectedBeforeAuthorization(){
        // 执行读取数据库状态快照并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.load(0L,10),ErrorCode.VALIDATION_FAILED);
        // 执行读取数据库状态快照并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.load(null,21),ErrorCode.VALIDATION_FAILED);
        // 执行读取精确清理任务快照并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.loadTarget(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取当前身份或配置快照。
        verify(principals,never()).current();
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),any(),anyInt());
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());}
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsCleanupSnapshotBeforeRead(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行读取数据库状态快照并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.load(null,10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),any(),anyInt());}
    // 在清理候选快照过程中撤销数据库当前权限，返回前复核必须扣留分页结果，不能使用读取前的旧授权。
    @Test void cleanupSnapshotThenCurrentGrantRevocationWithholdsPage(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(NS,null,11)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取数据库状态快照并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.load(null,10),ErrorCode.ACCESS_DENIED);
        // 确认发生读取有界历史分页。
        verify(repo).list(NS,null,11);}
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingCleanupTargetThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行读取精确清理任务快照并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.loadTarget(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生查询当前命名空间未决任务。
        verify(repo,never()).activeJob(anyString());}
    // 在清理候选快照期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回分页结果。
    @Test void cleanupSnapshotThenIdentityChangeWithholdsPage(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(NS,null,11)).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取数据库状态快照并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.load(null,10),ErrorCode.ACCESS_DENIED);}
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的快照。
    @Test void cleanupSnapshotThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(NS,null,11)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取数据库状态快照并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.load(null,10),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 在清理候选快照后的权限复核中移除身份，必须报未认证并扣留分页结果。
    @Test void absentAuthenticationDuringCleanupSnapshotRecheckStopsPage(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(NS,null,11)).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principals.current()).thenReturn(Optional.empty());
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取数据库状态快照并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.load(null,10),ErrorCode.UNAUTHORIZED);}
    // 非法清理工作者目标先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidCleanupWorkerTargetIsRejectedBeforeAuthorization(){
        // 执行按指定授权者读取精确清理目标并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.loadTargetForActor(7,0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());}
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingCleanupWorkerTargetThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行按指定授权者读取精确清理目标并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.loadTargetForActor(7,100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生查询当前命名空间未决任务。
        verify(repo,never()).activeJob(anyString());}
    // 在清理工作者目标过程中撤销数据库当前权限，返回前复核必须扣留快照，不能使用读取前的旧授权。
    @Test void foundCleanupWorkerTargetThenCurrentGrantRevocationWithholdsSnapshot(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回读取任务或商品状态得到的测试数据或业务结果。
            return Optional.of(status(job(1,1,1,10,3),"PUBLISHED",null));});
        // 执行按指定授权者读取精确清理目标并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.loadTargetForActor(7,100),ErrorCode.ACCESS_DENIED);}
    // 工作者仍有当前权限但任务确实缺失时才返回资源不存在。
    @Test void missingCleanupWorkerTargetWhenStillAuthorizedIsNotFound(){
        // 预设读取当前命名空间内的任务返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.find(100,NS)).thenReturn(Optional.empty());
        // 执行按指定授权者读取精确清理目标并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.loadTargetForActor(7,100),ErrorCode.RESOURCE_NOT_FOUND);
        // 确认没有发生查询当前命名空间未决任务。
        verify(repo,never()).activeJob(anyString());}
    // 工作者身份和当前权限保持有效时返回精确目标任务快照。
    @Test void foundCleanupWorkerTargetWhenStillAuthorizedReturnsSnapshot(){
        // 预设读取当前命名空间内的任务返回 Optional.of(status(job(1,1,1,10,3),"PUBLISHED",null))，使本例进入指定业务状态。
        when(repo.find(100,NS)).thenReturn(Optional.of(status(job(1,1,1,10,3),"PUBLISHED",null)));
        // 断言service.loadTargetForActor(7,100).jobs()：数量为 1。
        assertThat(service.loadTargetForActor(7,100).jobs()).hasSize(1);}
    // 工作者目标已读取后，实时授权复核若数据库异常，必须扣留快照并返回依赖不可用。
    @Test void cleanupWorkerTargetThenAuthorizationLookupFailureIsUnavailable(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行按指定授权者读取精确清理目标并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.loadTargetForActor(7,100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 工作者指定的授权者当前已无权限时，在查任务前拒绝。
    @Test void cleanupWorkerTargetActorWithoutCurrentGrantIsDeniedBeforeFind(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(8)).thenReturn(false);
        // 执行按指定授权者读取精确清理目标并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.loadTargetForActor(8,100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());}
    // 运行给定动作并同时核对 ApiException 类型和约定业务错误码。
    void code(Runnable operation,ErrorCode expected){
        // 断言执行传入的测试动作会抛出异常 ApiException。
        assertThatThrownBy(operation::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}
}
