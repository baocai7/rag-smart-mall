// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入本目录共享的重建任务夹具。
import static com.example.smartmall.search.ProductRebuildFixtures.*;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖或核对交互。
import org.mockito.ArgumentCaptor;
// 校验重建租约、模型预算先行预留、商品数量上限与修复操作者权限。
class ProductRebuildLeaseServiceTests {
    // 把 repo 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    // 用本例的受控依赖组装 leases，测试重建租约、预算和检查点服务的实际实现。
    final ProductRebuildLeaseService leases=new ProductRebuildLeaseService(repo,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    // 执行领取独立拥有者令牌的任务并保存claim，后续核对真实返回字段与当前场景预期。
    final ProductRebuildClaim claim=claim();
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.of(claim.job())，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(claim.job()));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(true);}
    // 每次重建领取都生成独立规范 UUID，租期固定为六十秒。
    @Test void eachClaimUsesFreshTokenAndSixtySecondLease(){
        // 预设领取独立拥有者令牌的任务返回 Optional.of(claim)，使本例进入指定业务状态。
        when(repo.claim(eq(NS),eq("worker"),anyString(),eq(NOW),eq(NOW.plusSeconds(60)))).thenReturn(Optional.of(claim));
        // 触发领取独立拥有者令牌的任务，随后用真实返回值或依赖交互核对本用例规则。
        leases.claim(NS,"worker");
        // 触发领取独立拥有者令牌的任务，随后用真实返回值或依赖交互核对本用例规则。
        leases.claim(NS,"worker");
        // 创建参数捕获器 token，稍后核对真正传给依赖的值，而非中间变量。
        var token=ArgumentCaptor.forClass(String.class);
        // 确认发生领取独立拥有者令牌的任务，调用次数为 2。
        verify(repo,times(2)).claim(eq(NS),eq("worker"),token.capture(),eq(NOW),eq(NOW.plusSeconds(60)));
        // 断言token.getAllValues().get(0)：不等于 token.getAllValues().get(1)。
        assertThat(token.getAllValues().get(0)).isNotEqualTo(token.getAllValues().get(1));
        // 断言UUID.fromString(t).toString()：等于 t。
        token.getAllValues().forEach(t->assertThat(UUID.fromString(t).toString()).isEqualTo(t));}
    // 模型调用预算在进入远程边界前先持久预留，不提前推进检查点。
    @Test void callReservationCommitsBeforeRemoteBoundary(){
        // 断言leases.reserve(claim,100,3)：为真。
        assertThat(leases.reserve(claim,100,3)).isTrue();
        // 确认发生持久预留模型尝试额度。
        verify(repo).reserveEmbeddingCalls(10,3,NOW);
        // 确认没有发生保存已核验商品版本和扫描游标。
        verify(repo,never()).checkpoint(anyLong(),anyLong(),anyLong(),any());}
    // 模型预算不足时终止任务，不再预留新的调用额度。
    @Test void insufficientCallBudgetTerminatesWithoutAnotherReservation(){
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.of(job(0,1,0,10,3))，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(job(0,1,0,10,3)));
        // 断言leases.reserve(claim,100,3)：为假。
        assertThat(leases.reserve(claim,100,3)).isFalse();
        // 确认发生原子终止任务并释放构建绑定。
        verify(repo).terminate(NS,10,ProductRebuildFailure.EMBEDDING_LIMIT_REACHED,"FAILED",NOW);
        // 确认没有发生持久预留模型尝试额度。
        verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());}
    // 零模型成本的下架墓碑同样消耗商品处理数量上限。
    @Test void productLimitAlsoAppliesToZeroCostTombstone(){
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.of(job(1,0,100,1,3))，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(job(1,0,100,1,3)));
        // 断言leases.reserve(claim,200,0)：为假。
        assertThat(leases.reserve(claim,200,0)).isFalse();
        // 确认发生原子终止任务并释放构建绑定。
        verify(repo).terminate(NS,10,ProductRebuildFailure.PRODUCT_LIMIT_REACHED,"FAILED",NOW);}
    // 数量预算允许的墓碑处理不消耗向量模型调用额度。
    @Test void tombstoneWithinLimitSpendsNoEmbeddingReservation(){
        // 断言leases.reserve(claim,100,0)：为真。
        assertThat(leases.reserve(claim,100,0)).isTrue();
        // 确认没有发生持久预留模型尝试额度。
        verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());}
    // 发起者权限被撤销后禁止新增模型成本，也不能把任务推进 READY。
    @Test void permissionRevocationStopsBothNewCostAndReadyTransition(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 断言leases.reserve(claim,100,3)：为假。
        assertThat(leases.reserve(claim,100,3)).isFalse();
        // 断言leases.release(claim,true)：为假。
        assertThat(leases.release(claim,true)).isFalse();
        // 确认发生原子终止任务并释放构建绑定，调用次数为 2。
        verify(repo,times(2)).terminate(NS,10,ProductRebuildFailure.REQUESTOR_PERMISSION_REVOKED,"FAILED",NOW);
        // 确认没有发生持久预留模型尝试额度。
        verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());
        // 确认没有发生释放当前批次并决定继续构建或进入 READY。
        verify(repo,never()).release(anyLong(),anyBoolean(),any());}
    // 取消或过期租约不能推进检查点或终止别的持有者状态。
    @Test void canceledOrExpiredClaimCannotCheckpointOrFailAnotherState(){
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.empty());
        // 断言leases.checkpoint(claim,100,4)：为假。
        assertThat(leases.checkpoint(claim,100,4)).isFalse();
        // 断言leases.fail(claim,ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE)：为假。
        assertThat(leases.fail(claim,ProductRebuildFailure.INDEX_OR_MODEL_UNAVAILABLE)).isFalse();
        // 确认没有发生保存已核验商品版本和扫描游标。
        verify(repo,never()).checkpoint(anyLong(),anyLong(),anyLong(),any());
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());}
    // 扫描游标未前进时先报状态错误，不重复预留成本。
    @Test void nonAdvancingCursorFailsBeforeNewCost(){
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.of(job(1,3,100,10,12))，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(job(1,3,100,10,12)));
        // 断言原子检查租约与权限并预留本商品模型预算会抛出异常 IllegalStateException。
        assertThatThrownBy(()->leases.reserve(claim,100,3)).isInstanceOf(IllegalStateException.class);
        // 确认没有发生持久预留模型尝试额度。
        verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());}
    // 运营权限仅允许数据库中已标记的修复任务预留预算和进入 READY。
    @Test void operatorPermissionAllowsOnlyPersistedRepairReservationAndReady(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 断言leases.reserve(claim,100,3)：为假。
        assertThat(leases.reserve(claim,100,3)).isFalse();
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.of(repair(claim.job(),100))，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(repair(claim.job(),100)));
        // 断言leases.reserve(claim,100,3)：为真。
        assertThat(leases.reserve(claim,100,3)).isTrue();
        // 断言leases.release(claim,true)：为真。
        assertThat(leases.release(claim,true)).isTrue();
    }
    // 修复运营者权限被撤销后不得新增模型预算或推进 READY。
    @Test void revokedOperatorStopsRepairBeforeNewModelReservation(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 预设调用 repo.lockOwned(claim,NOW)返回 Optional.of(repair(claim.job(),100))，使本例进入指定业务状态。
        when(repo.lockOwned(claim,NOW)).thenReturn(Optional.of(repair(claim.job(),100)));
        // 断言leases.reserve(claim,100,3)：为假。
        assertThat(leases.reserve(claim,100,3)).isFalse();
        // 断言leases.release(claim,true)：为假。
        assertThat(leases.release(claim,true)).isFalse();
        // 确认没有发生持久预留模型尝试额度。
        verify(repo,never()).reserveEmbeddingCalls(anyLong(),anyInt(),any());
    }
}
