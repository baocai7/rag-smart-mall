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
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入审计或遥测的安全追踪 ID 生成器。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验发布租约、切换许可、分批商品版本确认及单商品修复权限范围。
class ProductPublicationLeaseServiceTests {
    // 把 repo 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    // 把 versions 设为 Mockito 替身，独立控制MySQL 商品搜索版本确认入口的返回、故障和调用次数。
    final ProductSearchVersionService versions=mock(ProductSearchVersionService.class);
    // 把 catalog 设为 Mockito 替身，独立控制当前 MySQL 商品投影和扫描入口的返回、故障和调用次数。
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    // 构造 claim：绑定授权发布者与拥有者令牌的发布租约，数据由本用例固定。
    final ProductPublicationClaim claim=new ProductPublicationClaim(status(job(1,3,1,10,12),"PUBLISHING",null),7,"owner","token");
    // 用本例的受控依赖组装 leases，测试发布租约与目录版本确认服务的实际实现。
    final ProductPublicationLeaseService leases=new ProductPublicationLeaseService(repo,versions,catalog,new TraceIdGenerator(),Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 预设锁定有效发布租约与当前路由返回 Optional.of(new ProductRebuildRepository.State(2,2,2,null))，使本例进入指定业务状态。
        when(repo.lockPublication(claim,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(2,2,2,null)));}
    // 发布领取使用新 UUID 令牌和一分钟租期。
    @Test void claimUsesNewTokenAndOneMinuteLease(){
        // 触发领取独立拥有者令牌的任务，随后用真实返回值或依赖交互核对本用例规则。
        leases.claim(NS,"worker");
        // 确认发生领取一分钟发布租约。
        verify(repo).claimPublication(eq(NS),eq("worker"),argThat(t->UUID.fromString(t)!=null),eq(NOW),eq(NOW.plusSeconds(60)));}
    // 数据库路由已在目标代时允许对账恢复，不要求再次授予新的切换权限。
    @Test void alreadySwitchedRouteCanReconcileWithoutCurrentPublisherPermission(){
        // 断言leases.activate(claim)：为真。
        assertThat(leases.activate(claim)).isTrue();
        // 确认没有发生调用 activatePublication(any(),any());。
        verify(repo,never()).activatePublication(any(),any());
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());}
    // 发起新别名切换前必须仍在源路由且发布者当前具备权限。
    @Test void preSwitchMustHaveSourceRouteAndCurrentPermission(){
        // 预设锁定有效发布租约与当前路由返回 Optional.of(new ProductRebuildRepository.State(1,2,2,10L))，使本例进入指定业务状态。
        when(repo.lockPublication(claim,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(1,2,2,10L)));
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 断言leases.permitSwitch(claim)：为假。
        assertThat(leases.permitSwitch(claim)).isFalse();
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(true);
        // 断言leases.permitSwitch(claim)：为真。
        assertThat(leases.permitSwitch(claim)).isTrue();}
    // 找不到有效发布租约时不得确认条目或写延期。
    @Test void missingClaimCannotAcknowledgeOrDefer(){
        // 预设锁定有效发布租约与当前路由返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.lockPublication(claim,NOW)).thenReturn(Optional.empty());
        // 断言leases.acknowledgeBatch(claim)：为假。
        assertThat(leases.acknowledgeBatch(claim)).isFalse();
        // 触发记录结果不确定或暂不可执行的恢复状态，随后用真实返回值或依赖交互核对本用例规则。
        leases.defer(claim,ProductPublicationFailure.PUBLISH_ALIAS_CONFLICT);
        // 确认没有发生读取尚未确认的发布清单。
        verify(repo,never()).items(anyLong(),anyLong(),anyInt(),anyBoolean());
        // 确认没有发生保存发布恢复原因和下次重试时间。
        verify(repo,never()).deferPublication(any(),any(),any(),any());}
    // 目录搜索版本确认失败时不得确认清单条目或完成发布。
    @Test void rejectedVersionNeverAcknowledgesItemOrPublishes(){
        // 预设读取尚未确认的发布清单返回 List.of(new ProductRebuildRepository.Item(1,2))，使本例进入指定业务状态。
        when(repo.items(10,0,20,true)).thenReturn(List.of(new ProductRebuildRepository.Item(1,2)));
        // 预设查询商品实际投影版本返回 Optional.of(2L)，使本例进入指定业务状态。
        when(catalog.projectionVersion(1)).thenReturn(Optional.of(2L));
        // 预设确认 MySQL 商品搜索版本返回 false，使本例进入指定业务状态。
        when(versions.acknowledge(1,2)).thenReturn(false);
        // 断言分批确认发布清单和商品搜索版本会抛出异常 IllegalStateException。
        assertThatThrownBy(()->leases.acknowledgeBatch(claim)).isInstanceOf(IllegalStateException.class);
        // 确认没有发生确认指定商品发布清单项。
        verify(repo,never()).acknowledgeItem(anyLong(),anyLong(),any());
        // 确认没有发生结束全部清单确认并标记已发布。
        verify(repo,never()).finishPublication(any(),any());}
    // 目录条目物理缺失时记录缺失审计并推进清单，不虚构其搜索版本。
    @Test void physicallyAbsentCatalogItemIsAuditedAndDoesNotInventSearchVersion(){
        // 预设读取尚未确认的发布清单返回 List.of(new ProductRebuildRepository.Item(1,2))，使本例进入指定业务状态。
        when(repo.items(10,0,20,true)).thenReturn(List.of(new ProductRebuildRepository.Item(1,2)));
        // 预设读取尚未确认的发布清单返回 List.of()，使本例进入指定业务状态。
        when(repo.items(10,0,1,true)).thenReturn(List.of());
        // 预设查询商品实际投影版本返回 Optional.empty()，使本例进入指定业务状态。
        when(catalog.projectionVersion(1)).thenReturn(Optional.empty());
        // 断言leases.acknowledgeBatch(claim)：为真。
        assertThat(leases.acknowledgeBatch(claim)).isTrue();
        // 确认 versions 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(versions);
        // 确认发生写入任务审计。
        verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_ITEM_ABSENT"),contains("productId"));
        // 确认发生确认指定商品发布清单项。
        verify(repo).acknowledgeItem(10,1,NOW);
        // 确认发生结束全部清单确认并标记已发布。
        verify(repo).finishPublication(claim,NOW);}
    // 运营修复权限只能切换持久化的单商品修复任务，不能发布全量重建。
    @Test void operatorPermissionCannotSwitchFullJobButCanSwitchItsPersistedRepair(){
        // 预设锁定有效发布租约与当前路由返回 Optional.of(new ProductRebuildRepository.State(1,2,2,10L))，使本例进入指定业务状态。
        when(repo.lockPublication(claim,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(1,2,2,10L)));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 断言leases.permitSwitch(claim)：为假。
        assertThat(leases.permitSwitch(claim)).isFalse();
        // 构造 scoped：绑定授权发布者与拥有者令牌的发布租约，数据由本用例固定。
        var scoped=new ProductPublicationClaim(repair(claim.job(),100),7,"owner","token");
        // 预设锁定有效发布租约与当前路由返回 Optional.of(new ProductRebuildRepository.State(1,2,2,10L))，使本例进入指定业务状态。
        when(repo.lockPublication(scoped,NOW)).thenReturn(Optional.of(new ProductRebuildRepository.State(1,2,2,10L)));
        // 断言leases.permitSwitch(scoped)：为真。
        assertThat(leases.permitSwitch(scoped)).isTrue();
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 断言leases.permitSwitch(scoped)：为假。
        assertThat(leases.permitSwitch(scoped)).isFalse();
    }
}
