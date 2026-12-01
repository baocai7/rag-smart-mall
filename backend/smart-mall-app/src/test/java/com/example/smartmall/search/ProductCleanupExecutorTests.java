// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入本目录共享的清理确认夹具。
import static com.example.smartmall.search.ProductCleanupTestData.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入并发执行器、门闩和原子时序工具。
import java.util.concurrent.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 校验清理执行前的租约、UUID 和权限复核，以及删除结果不确定时的恢复状态。
class ProductCleanupExecutorTests{
 // 把 tasks 设为 Mockito 替身，独立控制清理任务原子授权与租约管理的返回、故障和调用次数。
 final ProductCleanupTaskService tasks=mock(ProductCleanupTaskService.class);
    // 把 previews 设为 Mockito 替身，独立控制物理索引清理候选资格复核的返回、故障和调用次数。
    final ProductIndexCleanupService previews=mock(ProductIndexCleanupService.class);
    // 把 inventory 设为 Mockito 替身，独立控制ES 索引 UUID、别名与存在性观测端口的返回、故障和调用次数。
    final ProductIndexInventory inventory=mock(ProductIndexInventory.class);
    // 把 removal 设为 Mockito 替身，独立控制精确 UUID 的物理索引删除端口的返回、故障和调用次数。
    final ProductIndexRemoval removal=mock(ProductIndexRemoval.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 scheduler 设为 Mockito 替身，独立控制独立租约心跳定时执行器的返回、故障和调用次数。
    final ScheduledExecutorService scheduler=mock(ScheduledExecutorService.class);
    // 把 timer 设为 Mockito 替身，独立控制可取消的心跳定时任务句柄的返回、故障和调用次数。
    final ScheduledFuture<?> timer=mock(ScheduledFuture.class);
    // 构造 claim：绑定精确清理任务的执行租约，数据由本用例固定。
    final ProductCleanupClaim claim=new ProductCleanupClaim(task("DELETING",0),"owner","token");
 // 用本例的受控依赖组装 clock，测试可手动推进的 UTC 测试时钟的实际实现。
 final MutableClock clock=new MutableClock();
    // 声明 executor，由用例初始化为清理任务观测、许可及精确删除执行器。
    ProductCleanupExecutor executor;
 // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
 @BeforeEach void setup(){
        // 初始化 executor 为清理任务观测、许可及精确删除执行器，仅连接本测试的受控依赖。
        executor=new ProductCleanupExecutor(tasks,previews,inventory,removal,indexes,new ProductCleanupProperties(true,1000,0,1000,Duration.ofSeconds(5)),scheduler,clock);
        // 预设读取部署索引契约返回 new ProductSearchIndexContract(NS,1,2)，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));
        // 预设续期并确认当前租约返回 true，使本例进入指定业务状态。
        when(tasks.heartbeat(claim)).thenReturn(true);
        // 覆盖已有依赖桩的返回值，进入本用例下一组状态。
        doReturn(timer).when(scheduler).scheduleWithFixedDelay(any(Runnable.class),eq(1000L),eq(1000L),eq(TimeUnit.MILLISECONDS));
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(true,"uuid-2",false)，使本例进入指定业务状态。
        when(inventory.inspect(claim.task().index())).thenReturn(new ProductIndexInventory.Observation(true,"uuid-2",false));}
 // 准备当前候选仍可删除且任务已原子取得删除许可的路径。
 void allowed(){
        // 执行持久化人工复核原因并保存r，后续核对真实返回字段与当前场景预期。
        var r=review(true);
        // 预设按原授权者当前权限复核清理候选返回 r，使本例进入指定业务状态。
        when(previews.reviewForActor(7,20)).thenReturn(r);
        // 预设原子预留删除许可与尝试次数返回 true，使本例进入指定业务状态。
        when(tasks.permit(claim,r)).thenReturn(true);}
 // 已确认原物理索引缺失时可恢复完成，不重新授权删除或发送删除请求。
 @Test void absentRecoveryCompletesWithoutNewAuthorizationOrDelete(){
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(false,null,false)，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(new ProductIndexInventory.Observation(false,null,false));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生原子标记任务完成。
        verify(tasks).complete(claim,ProductIndexRemoval.Result.ABSENT_CONFIRMED);
        // 确认 previews,removal 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(previews,removal);}
 // 同名物理索引 UUID 已更换时转人工复核，不能删除替代索引。
 @Test void replacedUuidStopsWithoutDelete(){
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(true,"replacement",false)，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(new ProductIndexInventory.Observation(true,"replacement",false));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生转为人工复核状态。
        verify(tasks).reviewRequired(claim,ProductCleanupFailure.INDEX_IDENTITY_OR_ALIAS_CHANGED);
        // 确认 previews,removal 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(previews,removal);}
 // 候选在执行前变为受保护索引时转人工复核，不删除。
 @Test void newlyProtectedCandidateCannotDelete(){
        // 执行持久化人工复核原因并保存r，后续核对真实返回字段与当前场景预期。
        var r=review(false);
        // 预设按原授权者当前权限复核清理候选返回 r，使本例进入指定业务状态。
        when(previews.reviewForActor(7,20)).thenReturn(r);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生转为人工复核状态。
        verify(tasks).reviewRequired(claim,ProductCleanupFailure.CANDIDATE_NO_LONGER_ELIGIBLE);
        // 确认 removal 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(removal);}
 // 先重新确认候选并提交删除许可，再以精确 UUID 删除，最后确认完成。
 @Test void liveConfirmationAndPermitPrecedeExactDeletion(){
        // 复用测试准备步骤：准备当前候选仍可删除且任务已原子取得删除许可的路径。
        allowed();
        // 预设按精确 UUID 删除物理索引返回 ProductIndexRemoval.Result.DELETE_CONFIRMED，使本例进入指定业务状态。
        when(removal.remove(claim.task().index(),"uuid-2")).thenReturn(ProductIndexRemoval.Result.DELETE_CONFIRMED);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order=inOrder(tasks,removal);
        // 按顺序确认原子预留删除许可与尝试次数。
        order.verify(tasks).permit(eq(claim),any());
        // 按顺序确认按精确 UUID 删除物理索引。
        order.verify(removal).remove(claim.task().index(),"uuid-2");
        // 按顺序确认原子标记任务完成。
        order.verify(tasks).complete(claim,ProductIndexRemoval.Result.DELETE_CONFIRMED);}
 // 删除调用异常意味着结果未知，应延期恢复，不能误报完成。
 @Test void unknownDeleteResultDefersWithoutFalseCompletion(){
        // 复用测试准备步骤：准备当前候选仍可删除且任务已原子取得删除许可的路径。
        allowed();
        // 预设按精确 UUID 删除物理索引抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(removal.remove(any(),anyString())).thenThrow(new IllegalStateException("Synthetic upstream private detail"));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(tasks).defer(claim,ProductCleanupFailure.DELETE_OUTCOME_UNKNOWN);
        // 确认没有发生原子标记任务完成。
        verify(tasks,never()).complete(any(),any());}
 // 原授权者权限已撤销时转人工复核，禁止新的不可逆删除。
 @Test void revokedActorRequiresReviewWithoutIrreversibleAction(){
        // 预设按原授权者当前权限复核清理候选抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(previews.reviewForActor(7,20)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Synthetic revocation"));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生转为人工复核状态。
        verify(tasks).reviewRequired(claim,ProductCleanupFailure.PERMISSION_REVOKED);
        // 确认 removal 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(removal);}
 // 清理租约失效后停止所有远程观测和删除，也不以旧租约写延期状态。
 @Test void lostLeaseStopsAllRemoteWork(){
        // 预设续期并确认当前租约返回 false，使本例进入指定业务状态。
        when(tasks.heartbeat(claim)).thenReturn(false);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认 inventory,previews,removal 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(inventory,previews,removal);
        // 确认没有发生记录结果不确定或暂不可执行的恢复状态。
        verify(tasks,never()).defer(any(),any());}
 // 远程删除已返回但超过期限时记录可恢复超时，不误报完成并清理监控中断。
 @Test void deadlineAfterRemoteOutcomeRemainsRecoverable(){
        // 复用测试准备步骤：准备当前候选仍可删除且任务已原子取得删除许可的路径。
        allowed();
        // 拦截按精确 UUID 删除物理索引，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(removal.remove(any(),anyString())).thenAnswer(i->{
            // 手动推进测试时钟到运行期限之外，触发确定性的超时分支。
            clock.now=clock.now.plusSeconds(6);
            // 返回 ProductIndexRemoval.Result.DELETE_CONFIRMED，供调用者核对本例的状态或枚举结果。
            return ProductIndexRemoval.Result.DELETE_CONFIRMED;});
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(tasks).defer(claim,ProductCleanupFailure.WORKER_TIMEOUT);
        // 确认没有发生原子标记任务完成。
        verify(tasks,never()).complete(any(),any());
        // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为假。
        assertThat(Thread.currentThread().isInterrupted()).isFalse();}
 // 使用可手动推进的 UTC 时钟，确定性模拟删除或重建运行期限耗尽。
 static final class MutableClock extends Clock{
        // 保存 now：Instant，来自调用 NOW.toInstant(ZoneOffset.UTC)。
        Instant now=NOW.toInstant(ZoneOffset.UTC);
        // 固定测试时钟为 UTC，确保租约与截止时间断言不受机器时区影响。
        public ZoneId getZone(){
            // 返回 ZoneOffset.UTC，供调用者核对本例的状态或枚举结果。
            return ZoneOffset.UTC;}
        // 测试时钟保持同一受控实例，不在时区转换时引入系统时钟。
        public Clock withZone(ZoneId z){
            // 返回 this，供调用者核对本例的状态或枚举结果。
            return this;}
        // 返回测试可手动推进的时间点，确定性触发租约或运行期限边界。
        public Instant instant(){
            // 返回 now，供调用者核对本例的状态或枚举结果。
            return now;}}
}
