// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入本目录共享的重建任务夹具。
import static com.example.smartmall.search.ProductRebuildFixtures.*;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.catalog.application.*;
// 引入模型维度和成本上限契约。
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入并发执行器、门闩和原子时序工具。
import java.util.concurrent.*;
// 引入跨回调保存观测值、任务或可推进时间的原子容器。
import java.util.concurrent.atomic.AtomicReference;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验重建批次预算预留、检查点、租约监控和修复时的向量复用。
class ProductRebuildExecutorTests {
    // 把 leases 设为 Mockito 替身，独立控制重建租约、预算和检查点服务的返回、故障和调用次数。
    final ProductRebuildLeaseService leases=mock(ProductRebuildLeaseService.class);
    // 把 catalog 设为 Mockito 替身，独立控制当前 MySQL 商品投影和扫描入口的返回、故障和调用次数。
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    // 把 indexing 设为 Mockito 替身，独立控制指定代际的商品索引写入与核验服务的返回、故障和调用次数。
    final ProductIndexingService indexing=mock(ProductIndexingService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 models 设为 Mockito 替身，独立控制模型维度和成本上限契约的返回、故障和调用次数。
    final EmbeddingContractDescriptor models=mock(EmbeddingContractDescriptor.class);
    // 把 heartbeat 设为 Mockito 替身，独立控制独立租约心跳定时执行器的返回、故障和调用次数。
    final ScheduledExecutorService heartbeat=mock(ScheduledExecutorService.class);
    // 把 task 设为 Mockito 替身，独立控制可取消的心跳定时任务句柄的返回、故障和调用次数。
    final ScheduledFuture<?> task=mock(ScheduledFuture.class);
    // 构造 tick：跨回调保存观测值、任务或可推进时间的原子容器，数据由本用例固定。
    final AtomicReference<Runnable> tick=new AtomicReference<>();
    // 用本例的受控依赖组装 clock，测试可手动推进的 UTC 测试时钟的实际实现。
    final MutableClock clock=new MutableClock();
    // 执行领取独立拥有者令牌的任务并保存claim，后续核对真实返回字段与当前场景预期。
    final ProductRebuildClaim claim=claim();
    // 声明 executor，由用例初始化为重建批次扫描、预算预留与检查点执行器。
    ProductRebuildExecutor executor;
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 初始化 executor 为重建批次扫描、预算预留与检查点执行器，仅连接本测试的受控依赖。
        executor=new ProductRebuildExecutor(leases,catalog,indexing,indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),models,new ProductRebuildProperties(true,2,1000,0,1000,Duration.ofSeconds(5)),heartbeat,clock);
        // 预设读取部署索引契约返回 new ProductSearchIndexContract(NS,1,2)，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));
        // 预设读取当前模型维度、指纹及重试成本契约返回 new EmbeddingContractDescriptor.Contract(HASH,2,3,true)，使本例进入指定业务状态。
        when(models.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract(HASH,2,3,true));
        // 预设续期并确认当前租约返回 true，使本例进入指定业务状态。
        when(leases.heartbeat(claim)).thenReturn(true);
        // 预设原子检查租约与权限并预留本商品模型预算返回 true，使本例进入指定业务状态。
        when(leases.reserve(eq(claim),anyLong(),anyInt())).thenReturn(true);
        // 预设保存已核验商品版本和扫描游标返回 true，使本例进入指定业务状态。
        when(leases.checkpoint(eq(claim),anyLong(),anyLong())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 捕获心跳回调，供用例在远程工作中手动触发租约或超时监控。
            tick.set(i.getArgument(0));
            // 返回 task，供调用者核对本例的状态或枚举结果。
            return task;}).when(heartbeat).scheduleWithFixedDelay(any(Runnable.class),eq(1000L),eq(1000L),eq(TimeUnit.MILLISECONDS));
    }
    // 生成包含公开商品投影的指定 ID 快照，业务版本固定供检查点核对。
    CatalogProductProjectionSnapshot onSale(long id){
        // 把 p 设为 Mockito 替身，独立控制当前 SQL 商品公开字段、SKU 与属性投影的返回、故障和调用次数。
        var p=mock(CatalogProductIndexView.class);
        // 预设读取对外标识返回 id，使本例进入指定业务状态。
        when(p.id()).thenReturn(id);
        // 预设读取业务版本返回 4L，使本例进入指定业务状态。
        when(p.version()).thenReturn(4L);
        // 返回构造SQL 投影版本及可选公开商品视图得到的测试数据或业务结果。
        return new CatalogProductProjectionSnapshot(id,4,Optional.of(p));}
    // 准备扫描只返回一个商品且下一页为空的构建路径。
    void oneProduct(){
        // 保存 p：生成包含公开商品投影的指定 ID 快照，业务版本固定供检查点核对。
        var p=onSale(100);
        // 预设按游标扫描下一批商品 ID返回 List.of(100L)，使本例进入指定业务状态。
        when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L));
        // 预设按游标扫描下一批商品 ID返回 List.of()，使本例进入指定业务状态。
        when(catalog.scanProductIds(100,1)).thenReturn(List.of());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(p)，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(p));
        // 预设只向指定重建代际写入商品返回 new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.writeInto(p,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));}
    // 逐商品先预留模型成本、写目标代、持久化检查点，再释放租约供下一页继续。
    @Test void batchCheckpointsEachItemAndReleasesForNextPage(){
        // 保存 p：生成包含公开商品投影的指定 ID 快照，业务版本固定供检查点核对。
        var p=onSale(100);
        // 构造 deleted：SQL 投影版本及可选公开商品视图，数据由本用例固定。
        var deleted=new CatalogProductProjectionSnapshot(200,5,Optional.empty());
        // 预设按游标扫描下一批商品 ID返回 List.of(100L,200L,300L)，使本例进入指定业务状态。
        when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L,200L,300L));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(p)，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(p));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(deleted)，使本例进入指定业务状态。
        when(catalog.snapshot(200)).thenReturn(Optional.of(deleted));
        // 预设只向指定重建代际写入商品返回 new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.writeInto(p,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));
        // 预设只向指定重建代际写入商品返回 new ProductIndexingService.VerifiedWrite(5,ProductIndexStore.WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.writeInto(deleted,2)).thenReturn(new ProductIndexingService.VerifiedWrite(5,ProductIndexStore.WriteOutcome.APPLIED));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order=inOrder(leases,indexing);
        // 按顺序确认原子检查租约与权限并预留本商品模型预算。
        order.verify(leases).reserve(claim,100,3);
        // 按顺序确认只向指定重建代际写入商品。
        order.verify(indexing).writeInto(p,2);
        // 按顺序确认保存已核验商品版本和扫描游标。
        order.verify(leases).checkpoint(claim,100,4);
        // 按顺序确认原子检查租约与权限并预留本商品模型预算。
        order.verify(leases).reserve(claim,200,0);
        // 按顺序确认只向指定重建代际写入商品。
        order.verify(indexing).writeInto(deleted,2);
        // 按顺序确认保存已核验商品版本和扫描游标。
        order.verify(leases).checkpoint(claim,200,5);
        // 确认发生释放当前批次并决定继续构建或进入 READY。
        verify(leases).release(claim,false);
        // 确认发生取消尚未不可逆执行的任务。
        verify(task).cancel(false);}
    // 扫描完成只进入 READY，不在构建阶段切读别名或确认商品搜索版本。
    @Test void finalPageBecomesReadyWithoutAliasOrSqlVersionMutation(){
        // 复用测试准备步骤：准备扫描只返回一个商品且下一页为空的构建路径。
        oneProduct();
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生释放当前批次并决定继续构建或进入 READY。
        verify(leases).release(claim,true);
        // 确认发生准备指定物理代。
        verify(indexes).provisionVersion(2);
        // 确认没有发生切换已验证索引的读别名。
        verify(indexes,never()).switchReadAlias(any());}
    // 预算预留未成功时立即停止，不调用模型索引、不推进检查点或释放为成功状态。
    @Test void failedReservationStopsBeforeProviderAndCheckpoint(){
        // 复用测试准备步骤：准备扫描只返回一个商品且下一页为空的构建路径。
        oneProduct();
        // 预设原子检查租约与权限并预留本商品模型预算返回 false，使本例进入指定业务状态。
        when(leases.reserve(claim,100,3)).thenReturn(false);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认 indexing 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(indexing);
        // 确认没有发生保存已核验商品版本和扫描游标。
        verify(leases,never()).checkpoint(any(),anyLong(),anyLong());
        // 确认没有发生释放当前批次并决定继续构建或进入 READY。
        verify(leases,never()).release(any(),anyBoolean());}
    // 捕获契约与部署契约已不一致时，在准备索引和扫描目录之前失败。
    @Test void changedContractFailsBeforeProvisionOrCatalogRead(){
        // 预设读取当前模型维度、指纹及重试成本契约返回 new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true)，使本例进入指定业务状态。
        when(models.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(claim,ProductRebuildFailure.CONTRACT_CHANGED);
        // 确认没有发生准备指定物理代。
        verify(indexes,never()).provisionVersion(anyInt());
        // 确认 catalog,indexing 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(catalog,indexing);}
    // 模型配额耗尽映射固定重建失败码，不推进商品检查点。
    @Test void providerQuotaUsesOnlyFixedFailureCode(){
        // 复用测试准备步骤：准备扫描只返回一个商品且下一页为空的构建路径。
        oneProduct();
        // 预设只向指定重建代际写入商品抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(indexing.writeInto(any(),eq(2))).thenThrow(new ProductIndexExecutionException(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(claim,ProductRebuildFailure.MODEL_QUOTA_EXHAUSTED);
        // 确认没有发生保存已核验商品版本和扫描游标。
        verify(leases,never()).checkpoint(any(),anyLong(),anyLong());}
    // 构建租约失效后不再读目录、调用模型或准备索引，也不以旧租约写终态。
    @Test void lostLeasePreventsAnyFurtherRemoteWork(){
        // 预设续期并确认当前租约返回 false，使本例进入指定业务状态。
        when(leases.heartbeat(claim)).thenReturn(false);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认 catalog,indexing,models 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(catalog,indexing,models);
        // 确认没有发生记录固定失败码与重试/终态。
        verify(leases,never()).fail(any(),any());
        // 确认没有发生准备指定物理代。
        verify(indexes,never()).provisionVersion(anyInt());}
    // 重建单批超时只清理监控产生的中断，记录批次超时且不写检查点。
    @Test void timeoutClearsOnlyMonitorInterruptAndRecordsTerminalBound(){
        // 复用测试准备步骤：准备扫描只返回一个商品且下一页为空的构建路径。
        oneProduct();
        // 拦截只向指定重建代际写入商品，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(indexing.writeInto(any(),eq(2))).thenAnswer(i->{
            // 手动推进测试时钟到运行期限之外，触发确定性的超时分支。
            clock.value=clock.value.plusSeconds(6);
            // 手动触发已捕获的独立心跳回调，模拟处理期间续租或运行时限检查。
            tick.get().run();
            // 返回构造VerifiedWrite得到的测试数据或业务结果。
            return new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED);});
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为假。
        assertThat(Thread.currentThread().isInterrupted()).isFalse();
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(claim,ProductRebuildFailure.BUILD_BATCH_TIMEOUT);
        // 确认没有发生保存已核验商品版本和扫描游标。
        verify(leases,never()).checkpoint(any(),anyLong(),anyLong());}
    // 命名空间不一致直接拒绝，不能触碰外部命名空间租约或依赖。
    @Test void namespaceMismatchDoesNotTouchForeignLease(){
        // 把 job 设为 Mockito 替身，独立控制重建来源/目标代际、预算、检查点、状态、租约与修复来源的返回、故障和调用次数。
        var job=mock(ProductRebuildJob.class);
        // 预设调用 job.namespace()返回 "other-namespace"，使本例进入指定业务状态。
        when(job.namespace()).thenReturn("other-namespace");
        // 断言构造带任务与拥有者令牌的重建租约会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->executor.execute(new ProductRebuildClaim(job,"owner","token"))).isInstanceOf(IllegalArgumentException.class);
        // 确认 leases,catalog,indexing,heartbeat 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(leases,catalog,indexing,heartbeat);}
    // 生成只为指定商品重算向量的修复租约，同时保留已发布来源任务。
    ProductRebuildClaim repairClaim(){
        // 保存 j：按处理数量、预算和游标生成 BUILDING 重建任务，便于构造边界状态。
        var j=claim.job();
        // 返回构造带任务与拥有者令牌的重建租约得到的测试数据或业务结果。
        return new ProductRebuildClaim(new ProductRebuildJob(j.id(),j.jobNo(),j.namespace(),j.requestedBy(),j.requestHash(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint(),j.maxProducts(),3,0,0,0,j.status(),null,j.leaseOwner(),j.leaseToken(),j.leaseUntil(),j.createdAt(),j.startedAt(),null,200L,5L),"owner","token");}
    // 预设修复租约心跳、预算预留、检查点和来源核验均有效。
    void repairLease(ProductRebuildClaim repair){
        // 预设续期并确认当前租约返回 true，使本例进入指定业务状态。
        when(leases.heartbeat(repair)).thenReturn(true);
        // 预设原子检查租约与权限并预留本商品模型预算返回 true，使本例进入指定业务状态。
        when(leases.reserve(eq(repair),anyLong(),anyInt())).thenReturn(true);
        // 预设保存已核验商品版本和扫描游标返回 true，使本例进入指定业务状态。
        when(leases.checkpoint(eq(repair),anyLong(),anyLong())).thenReturn(true);
        // 预设核对修复来源仍有发布证明返回 true，使本例进入指定业务状态。
        when(leases.repairSourceVerified(repair.job())).thenReturn(true);}
    // 修复只为目标商品预留模型额度，其他商品复用已验证向量。
    @Test void repairReservesOnlySelectedProductAndCopiesOtherVectors(){
        // 保存 repair：生成只为指定商品重算向量的修复租约，同时保留已发布来源任务。
        var repair=repairClaim();
        // 复用测试准备步骤：预设修复租约心跳、预算预留、检查点和来源核验均有效。
        repairLease(repair);
        // 预设核对目标商品已被本次扫描处理返回 true，使本例进入指定业务状态。
        when(leases.repairTargetSeen(repair.job())).thenReturn(true);
        // 保存 a：生成包含公开商品投影的指定 ID 快照，业务版本固定供检查点核对。
        var a=onSale(100);
        // 保存 b：生成包含公开商品投影的指定 ID 快照，业务版本固定供检查点核对。
        var b=onSale(200);
        // 预设按游标扫描下一批商品 ID返回 List.of(100L,200L)，使本例进入指定业务状态。
        when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L,200L));
        // 预设按游标扫描下一批商品 ID返回 List.of()，使本例进入指定业务状态。
        when(catalog.scanProductIds(200,1)).thenReturn(List.of());
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(a)，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(a));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(b)，使本例进入指定业务状态。
        when(catalog.snapshot(200)).thenReturn(Optional.of(b));
        // 预设核验并复用已发布旧向量写入新代返回 new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.reuseInto(a,1,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));
        // 预设只向指定重建代际写入商品返回 new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED)，使本例进入指定业务状态。
        when(indexing.writeInto(b,2)).thenReturn(new ProductIndexingService.VerifiedWrite(4,ProductIndexStore.WriteOutcome.APPLIED));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(repair);
        // 确认发生原子检查租约与权限并预留本商品模型预算。
        verify(leases).reserve(repair,100,0);
        // 确认发生原子检查租约与权限并预留本商品模型预算。
        verify(leases).reserve(repair,200,3);
        // 确认没有发生只向指定重建代际写入商品。
        verify(indexing,never()).writeInto(a,2);
        // 确认发生释放当前批次并决定继续构建或进入 READY。
        verify(leases).release(repair,true);}
    // 修复目标在扫描中物理消失则失败，不能错误进入 READY。
    @Test void repairNeverBecomesReadyIfTargetPhysicallyDisappeared(){
        // 保存 repair：生成只为指定商品重算向量的修复租约，同时保留已发布来源任务。
        var repair=repairClaim();
        // 复用测试准备步骤：预设修复租约心跳、预算预留、检查点和来源核验均有效。
        repairLease(repair);
        // 预设按游标扫描下一批商品 ID返回 List.of()，使本例进入指定业务状态。
        when(catalog.scanProductIds(0,3)).thenReturn(List.of());
        // 预设按游标扫描下一批商品 ID返回 List.of()，使本例进入指定业务状态。
        when(catalog.scanProductIds(0,1)).thenReturn(List.of());
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(repair);
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(repair,ProductRebuildFailure.REPAIR_TARGET_DISAPPEARED);
        // 确认没有发生释放当前批次并决定继续构建或进入 READY。
        verify(leases,never()).release(eq(repair),anyBoolean());
        // 确认 indexing 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(indexing);}
    // 复用来源不再可信时终止修复，不能扩大为全量模型重算。
    @Test void repairSourceFailureNeverFallsBackToFullEmbedding(){
        // 保存 repair：生成只为指定商品重算向量的修复租约，同时保留已发布来源任务。
        var repair=repairClaim();
        // 复用测试准备步骤：预设修复租约心跳、预算预留、检查点和来源核验均有效。
        repairLease(repair);
        // 保存 a：生成包含公开商品投影的指定 ID 快照，业务版本固定供检查点核对。
        var a=onSale(100);
        // 预设按游标扫描下一批商品 ID返回 List.of(100L)，使本例进入指定业务状态。
        when(catalog.scanProductIds(0,3)).thenReturn(List.of(100L));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(a)，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(a));
        // 预设核验并复用已发布旧向量写入新代抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(indexing.reuseInto(a,1,2)).thenThrow(new ProductIndexReuseException(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT));
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(repair);
        // 确认发生记录固定失败码与重试/终态。
        verify(leases).fail(repair,ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        // 确认没有发生只向指定重建代际写入商品。
        verify(indexing,never()).writeInto(any(),anyInt());
        // 确认没有发生释放当前批次并决定继续构建或进入 READY。
        verify(leases,never()).release(eq(repair),anyBoolean());}
    // 使用可手动推进的 UTC 时钟，确定性模拟删除或重建运行期限耗尽。
    static final class MutableClock extends Clock {
        // 保存 value：值，来自调用 NOW.toInstant(ZoneOffset.UTC)。
        Instant value=NOW.toInstant(ZoneOffset.UTC);
        // 实现可控测试时钟的标准接口方法。
        @Override public ZoneId getZone(){
            // 返回 ZoneOffset.UTC，供调用者核对本例的状态或枚举结果。
            return ZoneOffset.UTC;}
        // 实现可控测试时钟的标准接口方法。
        @Override public Clock withZone(ZoneId zone){
            // 返回 this，供调用者核对本例的状态或枚举结果。
            return this;}
        // 实现可控测试时钟的标准接口方法。
        @Override public Instant instant(){
            // 返回 value，供调用者核对本例的状态或枚举结果。
            return value;}}
}
