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
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验索引清理资格：保留活跃代、回滚代、近期索引和未决发布所涉及索引。
class ProductIndexCleanupServiceTests {
    // 把 snapshots 设为 Mockito 替身，独立控制清理候选的数据库快照与实时授权的返回、故障和调用次数。
    final ProductIndexCleanupSnapshotService snapshots=mock(ProductIndexCleanupSnapshotService.class);
    // 把 inventory 设为 Mockito 替身，独立控制ES 索引 UUID、别名与存在性观测端口的返回、故障和调用次数。
    final ProductIndexInventory inventory=mock(ProductIndexInventory.class);
    // 用本例的受控依赖组装 service，测试物理索引清理候选资格复核的实际实现。
    final ProductIndexCleanupService service=new ProductIndexCleanupService(snapshots,inventory);
    // 构造 configured：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract configured=new ProductSearchIndexContract(NS,1,2);
    // 生成具有指定代际、状态和完成时间的重建历史，供清理保留规则判断。
    ProductRebuildJob row(int gen,String status,LocalDateTime finished){
        // 返回构造重建来源/目标代际、预算、检查点、状态、租约与修复来源得到的测试数据或业务结果。
        return new ProductRebuildJob(gen,"PR-"+gen,NS,7,HASH,1,gen,2,HASH,10,3,1,1,100,status,null,null,null,null,NOW.minusDays(9),NOW.minusDays(9),finished);}
    // 生成数据库商品或清理路由快照，包含实际版本及可选公开投影。
    ProductIndexCleanupSnapshotService.Snapshot snapshot(List<ProductRebuildJob> rows,ProductIndexCleanupSnapshotService.Intent intent){
        // 构造 route：活跃代、向量维度、构建代绑定与路由修订号，数据由本用例固定。
        var route=new ProductIndexRoute(6,2,intent!=null&&intent.targetGeneration()>6?intent.targetGeneration():null,intent!=null&&intent.targetGeneration()>6?intent.jobId():null,9);
        // 返回构造Snapshot得到的测试数据或业务结果。
        return new ProductIndexCleanupSnapshotService.Snapshot(7,configured,route,intent,3,rows,NOW);}
    // 预设清理数据库快照、读别名代际和按物理代变化的 UUID 观测。
    void rows(ProductIndexCleanupSnapshotService.Snapshot s){
        // 预设读取数据库状态快照返回 s，使本例进入指定业务状态。
        when(snapshots.load(null,10)).thenReturn(s);
        // 预设读取实际读别名代际返回 6，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(6);
        // 拦截观测物理索引 UUID、别名或发布位置，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(inventory.inspect(any())).thenAnswer(i->new ProductIndexInventory.Observation(true,"uuid-"+((ProductSearchIndexContract)i.getArgument(0)).version(),false));}
    // 只允许过保留期、无别名的终态旧代候选；活跃、回滚、近期和未知完成时间均受保护。
    @Test void oldUnaliasedTerminalTargetsAreCandidatesWhileActiveRollbackAndRecentAreProtected(){
        // 复用测试准备步骤：预设清理数据库快照、读别名代际和按物理代变化的 UUID 观测。
        rows(snapshot(List.of(row(2,"PUBLISHED",NOW.minusDays(7)),row(3,"PUBLISHED",NOW.minusDays(8)),row(6,"PUBLISHED",NOW.minusDays(8)),row(8,"FAILED",NOW.minusDays(6)),row(9,"CANCELLED",null)),null));
        // 执行生成不触发执行的确认预览并保存page，后续核对真实返回字段与当前场景预期。
        var page=service.preview(null,10);
        // 断言结果条目的清理候选资格（page.items().get(0).eligible()）：为真。
        assertThat(page.items().get(0).eligible()).isTrue();
        // 断言结果条目的精确候选指纹（page.items().get(0).candidateFingerprint()）：符合 "[a-f0-9]{64}"。
        assertThat(page.items().get(0).candidateFingerprint()).matches("[a-f0-9]{64}");
        // 断言结果条目的不可删除的保护原因（page.items().get(1).protections()）：包含 ProductIndexCleanupService.Protection.ROLLBACK_GENERATION。
        assertThat(page.items().get(1).protections()).contains(ProductIndexCleanupService.Protection.ROLLBACK_GENERATION);
        // 断言结果条目的不可删除的保护原因（page.items().get(2).protections()）：包含 ProductIndexCleanupService.Protection.ACTIVE_GENERATION。
        assertThat(page.items().get(2).protections()).contains(ProductIndexCleanupService.Protection.ACTIVE_GENERATION);
        // 断言结果条目的不可删除的保护原因（page.items().get(3).protections()）：包含 ProductIndexCleanupService.Protection.RETENTION_PERIOD。
        assertThat(page.items().get(3).protections()).contains(ProductIndexCleanupService.Protection.RETENTION_PERIOD);
        // 断言结果条目的不可删除的保护原因（page.items().get(4).protections()）：包含 ProductIndexCleanupService.Protection.COMPLETION_TIME_UNKNOWN。
        assertThat(page.items().get(4).protections()).contains(ProductIndexCleanupService.Protection.COMPLETION_TIME_UNKNOWN);
        // 确认发生复核快照或确认写入结果。
        verify(snapshots).confirm(any());}
    // 物理索引缺失或拥有任意别名时都不能作为可删除候选。
    @Test void missingAndAnyAliasTargetsAreNeverEligible(){
        // 复用测试准备步骤：预设清理数据库快照、读别名代际和按物理代变化的 UUID 观测。
        rows(snapshot(List.of(row(2,"FAILED",NOW.minusDays(8)),row(4,"CANCELLED",NOW.minusDays(8))),null));
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(false,null,false)，使本例进入指定业务状态。
        when(inventory.inspect(new ProductSearchIndexContract(NS,2,2))).thenReturn(new ProductIndexInventory.Observation(false,null,false));
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(true,"uuid-4",true)，使本例进入指定业务状态。
        when(inventory.inspect(new ProductSearchIndexContract(NS,4,2))).thenReturn(new ProductIndexInventory.Observation(true,"uuid-4",true));
        // 执行生成不触发执行的确认预览并保存page，后续核对真实返回字段与当前场景预期。
        var page=service.preview(null,10);
        // 断言结果条目（page.items()）：没有条目满足 ProductIndexCleanupService.CleanupCandidate::eligible。
        assertThat(page.items()).noneMatch(ProductIndexCleanupService.CleanupCandidate::eligible);
        // 断言结果条目的物理索引存在标记（page.items().get(0).indexPresent()）：为假。
        assertThat(page.items().get(0).indexPresent()).isFalse();
        // 断言结果条目的不可删除的保护原因（page.items().get(1).protections()）：包含 ProductIndexCleanupService.Protection.INDEX_HAS_ALIASES。
        assertThat(page.items().get(1).protections()).contains(ProductIndexCleanupService.Protection.INDEX_HAS_ALIASES);}
    // 发布结果未决时保护源代和目标代，允许 ES 已先切换目标而数据库尚未激活的恢复窗口。
    @Test void publishingUnknownOutcomeProtectsSourceAndTargetAndAcceptsActualTargetBeforeSqlActivation(){
        // 保存 intent：构造Intent。
        var intent=new ProductIndexCleanupSnapshotService.Intent(8,"PUBLISHING",6,8);
        // 复用测试准备步骤：预设清理数据库快照、读别名代际和按物理代变化的 UUID 观测。
        rows(snapshot(List.of(row(8,"PUBLISHING",null),row(6,"PUBLISHED",NOW.minusDays(8))),intent));
        // 预设读取实际读别名代际返回 8，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(8);
        // 执行生成不触发执行的确认预览并保存page，后续核对真实返回字段与当前场景预期。
        var page=service.preview(null,10);
        // 断言实际读别名代际（page.observedReadGeneration()）：等于 8。
        assertThat(page.observedReadGeneration()).isEqualTo(8);
        // 断言结果条目（page.items()）：每个条目均满足后续断言。
        assertThat(page.items()).allSatisfy(item->{
            // 断言清理候选资格（item.eligible()）：为假。
            assertThat(item.eligible()).isFalse();
            // 断言不可删除的保护原因（item.protections()）：包含 ProductIndexCleanupService.Protection.UNRESOLVED_PUBLICATION。
            assertThat(item.protections()).contains(ProductIndexCleanupService.Protection.UNRESOLVED_PUBLICATION);});}
    // 稳定别名与路由冲突时报依赖失败；预览期间别名移动时报状态冲突。
    @Test void aliasConflictFailsClosedAndMovingAliasReturnsConflict(){
        // 复用测试准备步骤：预设清理数据库快照、读别名代际和按物理代变化的 UUID 观测。
        rows(snapshot(List.of(),null));
        // 预设读取实际读别名代际返回 5，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(5);
        // 断言生成不触发执行的确认预览会抛出业务错误 依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertThatThrownBy(()->service.preview(null,10)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 预设读取实际读别名代际返回 6, 7，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(6,7);
        // 断言生成不触发执行的确认预览会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.preview(null,10)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认没有发生复核快照或确认写入结果。
        verify(snapshots,never()).confirm(any());}
    // 清单读取失败不能当作索引不存在，返回前撤权也必须保留拒绝语义。
    @Test void inventoryFailureCannotMasqueradeAsMissingAndRevocationAtReturnIsPreserved(){
        // 复用测试准备步骤：预设清理数据库快照、读别名代际和按物理代变化的 UUID 观测。
        rows(snapshot(List.of(row(2,"FAILED",NOW.minusDays(8))),null));
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new IllegalStateException("Synthetic upstream private detail")).when(inventory).inspect(any());
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->service.preview(null,10)).isInstanceOf(ApiException.class).hasMessage("Product index cleanup preview is temporarily unavailable.");
        // 覆盖已有依赖桩的返回值，进入本用例下一组状态。
        doReturn(new ProductIndexInventory.Observation(true,"uuid-2",false)).when(inventory).inspect(any());
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current permission revoked.")).when(snapshots).confirm(any());
        // 断言生成不触发执行的确认预览会抛出业务错误 当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertThatThrownBy(()->service.preview(null,10)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));}
}
