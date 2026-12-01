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
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验发布清单、当前目录覆盖和实时授权，并恢复别名已切换的未完成发布。
class ProductPublicationExecutorTests {
    // 把 leases 设为 Mockito 替身，独立控制发布租约与目录版本确认服务的返回、故障和调用次数。
    final ProductPublicationLeaseService leases=mock(ProductPublicationLeaseService.class);
    // 把 publication 设为 Mockito 替身，独立控制ES 发布前覆盖检查与别名切换端口的返回、故障和调用次数。
    final ProductIndexPublication publication=mock(ProductIndexPublication.class);
    // 把 catalog 设为 Mockito 替身，独立控制当前 MySQL 商品投影和扫描入口的返回、故障和调用次数。
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 model 设为 Mockito 替身，独立控制模型维度和成本上限契约的返回、故障和调用次数。
    final EmbeddingContractDescriptor model=mock(EmbeddingContractDescriptor.class);
    // 保存 heartbeat：独立租约心跳定时执行器，来自调用 Executors.newSingleThreadScheduledExecutor()。
    final ScheduledExecutorService heartbeat=Executors.newSingleThreadScheduledExecutor();
    // 构造 claim：绑定授权发布者与拥有者令牌的发布租约，数据由本用例固定。
    final ProductPublicationClaim claim=new ProductPublicationClaim(status(job(1,3,1,10,12),"PUBLISHING",null),7,"owner","token");
    // 用本例的受控依赖组装 executor，测试ProductPublicationExecutor的实际实现。
    final ProductPublicationExecutor executor=new ProductPublicationExecutor(leases,publication,catalog,indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),model,new ProductRebuildProperties(true,2,1000,0,1000,Duration.ofSeconds(30)),heartbeat,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 预设读取部署索引契约返回 new ProductSearchIndexContract(NS,1,2)，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));
        // 预设续期并确认当前租约返回 true，使本例进入指定业务状态。
        when(leases.heartbeat(claim)).thenReturn(true);
        // 预设核对已保存清单是否完整返回 true，使本例进入指定业务状态。
        when(leases.manifestMatches(claim.job())).thenReturn(true);
        // 预设复核发布者当前授权与源代路由返回 true，使本例进入指定业务状态。
        when(leases.permitSwitch(claim)).thenReturn(true);
        // 预设将持久路由激活到已切换的目标代返回 true，使本例进入指定业务状态。
        when(leases.activate(claim)).thenReturn(true);
        // 预设分批确认发布清单和商品搜索版本返回 true，使本例进入指定业务状态。
        when(leases.acknowledgeBatch(claim)).thenReturn(true);
        // 预设读取尚未确认的发布清单返回 List.of(new ProductRebuildRepository.Item(1,2))，使本例进入指定业务状态。
        when(leases.items(10,0)).thenReturn(List.of(new ProductRebuildRepository.Item(1,2)));
        // 预设读取尚未确认的发布清单返回 List.of()，使本例进入指定业务状态。
        when(leases.items(10,1)).thenReturn(List.of());
        // 预设读取当前应由目标索引覆盖的商品版本返回 List.of(new CatalogProductIndexQueryService.PublicationRequirement(1,2,true))，使本例进入指定业务状态。
        when(catalog.publicationRequirements(0,20)).thenReturn(List.of(new CatalogProductIndexQueryService.PublicationRequirement(1,2,true)));
        // 预设读取当前应由目标索引覆盖的商品版本返回 List.of()，使本例进入指定业务状态。
        when(catalog.publicationRequirements(1,20)).thenReturn(List.of());
        // 预设核对目标索引覆盖当前要求版本返回 true，使本例进入指定业务状态。
        when(publication.covers(eq(claim.job()),anyList())).thenReturn(true);
        // 预设观测物理索引 UUID、别名或发布位置返回 ProductIndexPublication.AliasState.SOURCE, ProductIndexPublication.AliasState.TARGET，使本例进入指定业务状态。
        when(publication.inspect(claim.job())).thenReturn(ProductIndexPublication.AliasState.SOURCE,ProductIndexPublication.AliasState.TARGET);
        // 预设读取当前模型维度、指纹及重试成本契约返回 new EmbeddingContractDescriptor.Contract(HASH,2,3,true)，使本例进入指定业务状态。
        when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract(HASH,2,3,true));}
    // 释放本测试创建的 ES 连接或工作线程；并发用例按具体断言检查线程和中断状态。
    @AfterEach void close(){
        // 停止本测试创建的执行器并中断未结束任务，释放工作线程。
        heartbeat.shutdownNow();
        // 断言当前线程中断标记（Thread.currentThread().isInterrupted()）：为假。
        assertThat(Thread.currentThread().isInterrupted()).isFalse();}
    // 切换前校验目标清单与当前商品覆盖，取得许可后切别名，再激活路由并批量确认。
    @Test void validatesManifestAndCurrentCatalogBeforeSwitchThenAcknowledges(){
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order=inOrder(publication,leases);
        // 按顺序确认观测物理索引 UUID、别名或发布位置。
        order.verify(publication).inspect(claim.job());
        // 按顺序确认验证目标代 mapping 与物理索引。
        order.verify(publication).verifyTarget(claim.job());
        // 按顺序确认核对目标索引覆盖当前要求版本，调用次数为 2。
        order.verify(publication,times(2)).covers(eq(claim.job()),anyList());
        // 按顺序确认复核发布者当前授权与源代路由。
        order.verify(leases).permitSwitch(claim);
        // 按顺序确认执行已明确授权的源到目标别名切换。
        order.verify(publication).switchAlias(claim.job());
        // 按顺序确认观测物理索引 UUID、别名或发布位置。
        order.verify(publication).inspect(claim.job());
        // 按顺序确认将持久路由激活到已切换的目标代。
        order.verify(leases).activate(claim);
        // 按顺序确认分批确认发布清单和商品搜索版本。
        order.verify(leases).acknowledgeBatch(claim);}
    // 别名已经在目标代时继续恢复数据库确认，不依赖模型或重复发起新切换。
    @Test void alreadySwitchedAliasRecoversWithoutProviderContractOrPermission(){
        // 预设观测物理索引 UUID、别名或发布位置返回 ProductIndexPublication.AliasState.TARGET，使本例进入指定业务状态。
        when(publication.inspect(claim.job())).thenReturn(ProductIndexPublication.AliasState.TARGET);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认 model,catalog 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(model,catalog);
        // 确认没有发生执行已明确授权的源到目标别名切换。
        verify(publication,never()).switchAlias(any());
        // 确认没有发生复核发布者当前授权与源代路由。
        verify(leases,never()).permitSwitch(any());
        // 确认发生将持久路由激活到已切换的目标代。
        verify(leases).activate(claim);
        // 确认发生分批确认发布清单和商品搜索版本。
        verify(leases).acknowledgeBatch(claim);}
    // 别名不在预期源代或目标代时延期处理，不能擅自切换或激活路由。
    @Test void unexpectedAliasRemainsPublishingWithoutAnySwitch(){
        // 预设观测物理索引 UUID、别名或发布位置返回 ProductIndexPublication.AliasState.CONFLICT，使本例进入指定业务状态。
        when(publication.inspect(claim.job())).thenReturn(ProductIndexPublication.AliasState.CONFLICT);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);
        // 确认没有发生执行已明确授权的源到目标别名切换。
        verify(publication,never()).switchAlias(any());
        // 确认没有发生将持久路由激活到已切换的目标代。
        verify(leases,never()).activate(any());}
    // 即使清单数量相符，缺少当前应公开文档也不能发布。
    @Test void missingCurrentDocumentPreventsSwitchEvenWhenManifestCountMatches(){
        // 预设核对目标索引覆盖当前要求版本返回 true, false，使本例进入指定业务状态。
        when(publication.covers(eq(claim.job()),anyList())).thenReturn(true,false);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_COVERAGE_INCOMPLETE);
        // 确认没有发生执行已明确授权的源到目标别名切换。
        verify(publication,never()).switchAlias(any());}
    // 发布者实时权限被撤销时禁止新的别名变更。
    @Test void revokedPublisherCannotIssueNewAliasChange(){
        // 预设复核发布者当前授权与源代路由返回 false，使本例进入指定业务状态。
        when(leases.permitSwitch(claim)).thenReturn(false);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_PERMISSION_REVOKED);
        // 确认没有发生执行已明确授权的源到目标别名切换。
        verify(publication,never()).switchAlias(any());}
    // 发布租约失效后不得访问远程发布依赖，也不写虚假终态。
    @Test void lostLeaseStopsBeforeRemoteCallsOrFalseTerminalState(){
        // 预设续期并确认当前租约返回 false，使本例进入指定业务状态。
        when(leases.heartbeat(claim)).thenReturn(false);
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认 publication 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(publication);
        // 确认没有发生记录结果不确定或暂不可执行的恢复状态。
        verify(leases,never()).defer(any(),any());}
    // 别名切换结果未知时只延期恢复，不能直接激活数据库代际。
    @Test void unknownSwitchResultIsDeferredAndDoesNotActivateDatabase(){
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new IllegalStateException("SYNTHETIC_PRIVATE_BODY")).when(publication).switchAlias(claim.job());
        // 执行当前持有者的任务租约，按本例桩状态走续租、远程工作和最终确认分支。
        executor.execute(claim);
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_DEPENDENCY_UNAVAILABLE);
        // 确认没有发生将持久路由激活到已切换的目标代。
        verify(leases,never()).activate(any());}
    // 模型契约已变时不能发布，延期记录自身失败也不抛出无法恢复的外层错误。
    @Test void changedContractCannotPublishButDeferralFailureIsStillRecoverable(){
        // 预设读取当前模型维度、指纹及重试成本契约返回 new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true)，使本例进入指定业务状态。
        when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true));
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new IllegalStateException("Synthetic unavailable")).when(leases).defer(any(),any());
        // 断言调用 executor.execute(claim)不向调用方抛出异常，继续核对旁路失败时的可用性。
        assertThatCode(()->executor.execute(claim)).doesNotThrowAnyException();
        // 确认没有发生执行已明确授权的源到目标别名切换。
        verify(publication,never()).switchAlias(any());
        // 确认发生记录结果不确定或暂不可执行的恢复状态。
        verify(leases).defer(claim,ProductPublicationFailure.PUBLISH_CONTRACT_CHANGED);}
}
