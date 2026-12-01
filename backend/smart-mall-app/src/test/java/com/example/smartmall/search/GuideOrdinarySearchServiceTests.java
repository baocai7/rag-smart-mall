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
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入 Duration 表达测试日期、UTC 时间或可控期限。
import java.time.Duration;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入并发执行器、门闩和原子时序工具。
import java.util.concurrent.*;
// 引入集合或可选值工具 IntStream，组织候选、查询条件和测试数据。
import java.util.stream.IntStream;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖或核对交互。
import org.mockito.ArgumentCaptor;

// 校验导购普通 BM25 搜索与当前商品目录的联合筛选和候选窗口边界。
class GuideOrdinarySearchServiceTests {
    // 把 store 设为 Mockito 替身，独立控制底层商品搜索端口的返回、故障和调用次数。
    final ProductSearchStore store=mock(ProductSearchStore.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 cards 设为 Mockito 替身，独立控制MySQL 公开卡片和硬约束复核服务的返回、故障和调用次数。
    final PublicProductCardQueryService cards=mock(PublicProductCardQueryService.class);
    // 把 catalog 设为 Mockito 替身，独立控制导购当前分类与规格目录确认入口的返回、故障和调用次数。
    final GuideCatalogConfirmationService catalog=mock(GuideCatalogConfirmationService.class);
    // 创建本测试专属的有界工作线程数量，供并发检索和取消行为验证。
    final ExecutorService executor=Executors.newFixedThreadPool(2);
    // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract contract=new ProductSearchIndexContract("guide-bm25",1,2);
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(contract);
        // 预设确认当前导购目录并计算指纹返回 Optional.of("synthetic")，使本例进入指定业务状态。
        when(catalog.fingerprint(any(),any(),any())).thenReturn(Optional.of("synthetic"));}
    // 释放本测试创建的 ES 连接或工作线程；并发用例按具体断言检查线程和中断状态。
    @AfterEach void close(){
        // 停止本测试创建的执行器并中断未结束任务，释放工作线程。
        executor.shutdownNow();}
    // 用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
    GuideOrdinarySearchService service(Duration timeout){
        // 返回构造GuideOrdinarySearchService得到的测试数据或业务结果。
        return new GuideOrdinarySearchService(store,indexes,cards,catalog,executor,new ProductSearchExecutionProperties(timeout,2,2));}
    // 生成导购查询，包含分类、预算、场景、规格、排除品牌和库存约束。
    GuideCandidateRequest input(){
        // 返回构造导购用户查询与目录硬约束输入得到的测试数据或业务结果。
        return new GuideCandidateRequest("headphones","7",new BigDecimal("80"),new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true);}
    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    ProductSearchHit hit(int id){
        // 返回构造ES 商品命中、价格、库存、状态、版本和分数得到的测试数据或业务结果。
        return new ProductSearchHit(""+id,"Synthetic","Allowed","7",new BigDecimal("50"),new BigDecimal("100"),false,"ON_SALE",1,1);}
    // 生成公开商品卡片，模拟 MySQL 复核后仍可展示的商品。
    GuideProductCard card(int id){
        // 返回构造通过导购硬约束的公开商品卡片与匹配 SKU 价格得到的测试数据或业务结果。
        return new GuideProductCard(new PublicProductCard(""+id,"Synthetic","Allowed","","7","Category","",""+(id+100)),new BigDecimal("100"));}
    // BM25 先召回有界候选，不用商品聚合价格或库存误删 SKU，全部硬约束交给 MySQL 复核。
    @Test void bm25DoesNotPrefilterAggregatePriceOrStockAndMysqlGetsEveryHardConstraint(){
        // 预设执行检索返回 new ProductSearchPage(List.of(hit(3),hit(1),hit(2)),3,true,1,100)，使本例进入指定业务状态。
        when(store.search(eq(contract),any())).thenReturn(new ProductSearchPage(List.of(hit(3),hit(1),hit(2)),3,true,1,100));
        // 保存 in：生成导购查询，包含分类、预算、场景、规格、排除品牌和库存约束。
        var in=input();
        // 预设按导购全部硬约束复核候选 SKU返回 List.of(card(2),card(3))，使本例进入指定业务状态。
        when(cards.findGuideEligible(List.of(3L,1L,2L),"7",in.budgetMin(),in.budgetMax(),in.specs(),in.excludeBrands(),true)).thenReturn(List.of(card(2),card(3)));
        // 保存 result：用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
        var result=service(Duration.ofSeconds(1)).search(in);
        // 断言展示商品（result.products()）所提取的 c->c.product().id()：按顺序恰好包含 "3", "2"。
        assertThat(result.products()).extracting(c->c.product().id()).containsExactly("3","2");
        // 断言有限窗口候选数（result.candidateCount()）：等于 2。
        assertThat(result.candidateCount()).isEqualTo(2);
        // 断言目录过滤标记（result.filtered()）：为真。
        assertThat(result.filtered()).isTrue();
        // 创建参数捕获器 query，稍后核对真正传给依赖的值，而非中间变量。
        var query=ArgumentCaptor.forClass(ProductSearchQuery.class);
        // 确认发生执行检索。
        verify(store).search(eq(contract),query.capture());
        // 断言向量（query.getValue().embedding()）：为空集合。
        assertThat(query.getValue().embedding()).isEmpty();
        // 断言最低价格过滤（query.getValue().minPrice()）：为空。
        assertThat(query.getValue().minPrice()).isNull();
        // 断言最高价格过滤（query.getValue().maxPrice()）：为空。
        assertThat(query.getValue().maxPrice()).isNull();
        // 断言仅有库存过滤（query.getValue().onlyInStock()）：为假。
        assertThat(query.getValue().onlyInStock()).isFalse();
        // 断言候选窗口大小（query.getValue().pageSize()）：等于 100。
        assertThat(query.getValue().pageSize()).isEqualTo(100);
    }
    // 一百条召回窗口最多展示十张卡片，候选数只统计该窗口。
    @Test void topHundredWindowProducesAtMostTenCardsWithoutClaimingCatalogTotal(){
        // 保存 hits：调用 IntStream.rangeClosed(1,100).mapToObj(this::hit).toList()。
        var hits=IntStream.rangeClosed(1,100).mapToObj(this::hit).toList();
        // 预设执行检索返回 new ProductSearchPage(hits,999,true,1,100)，使本例进入指定业务状态。
        when(store.search(eq(contract),any())).thenReturn(new ProductSearchPage(hits,999,true,1,100));
        // 预设按导购全部硬约束复核候选 SKU返回 IntStream.rangeClosed(1,100).mapToObj(this::card).toList()，使本例进入指定业务状态。
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean())).thenReturn(IntStream.rangeClosed(1,100).mapToObj(this::card).toList());
        // 保存 result：用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
        var result=service(Duration.ofSeconds(1)).search(input());
        // 断言有限窗口候选数（result.candidateCount()）：等于 100。
        assertThat(result.candidateCount()).isEqualTo(100);
        // 断言展示商品（result.products()）：数量为 10。
        assertThat(result.products()).hasSize(10);
        // 断言候选窗口已满标记（result.windowFull()）：为真。
        assertThat(result.windowFull()).isTrue();
    }
    // 合法零结果与索引不可用严格区分，后者必须返回依赖错误。
    @Test void validEmptyWindowIsDistinctFromMissingOrFailedIndex(){
        // 预设执行检索返回 new ProductSearchPage(List.of(),0,true,1,100)，使本例进入指定业务状态。
        when(store.search(eq(contract),any())).thenReturn(new ProductSearchPage(List.of(),0,true,1,100));
        // 断言有限窗口候选数（service(Duration.ofSeconds(1)).search(input()).candidateCount()）：为零。
        assertThat(service(Duration.ofSeconds(1)).search(input()).candidateCount()).isZero();
        // 预设执行检索抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(store.search(eq(contract),any())).thenThrow(new ProductSearchUnavailableException());
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出业务错误 依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(input())).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }
    // 普通搜索拒绝重复商品投影或向量路分页，防止错误数据被包装成 BM25 成功结果。
    @Test void duplicateOrVectorPagesNeverBecomeOrdinarySearchSuccess(){
        // 遍历 var page:List.of(new ProductSearchPage(List.of(hit(1),hit(1)),2,true,1,100),new ProductSearchPage(List.of(hit(1)),1,false,1,100))，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(var page:List.of(new ProductSearchPage(List.of(hit(1),hit(1)),2,true,1,100),new ProductSearchPage(List.of(hit(1)),1,false,1,100))){
            // 预设执行检索返回 page，使本例进入指定业务状态。
            when(store.search(eq(contract),any())).thenReturn(page);
            // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ApiException。
            assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(input())).isInstanceOf(ApiException.class);
        }
        // 确认 cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(cards);
    }
    // 当前目录指纹不存在时先报状态冲突，不访问搜索索引。
    @Test void missingCurrentCatalogIsAConflictBeforeAnyIndexCall(){
        // 预设确认当前导购目录并计算指纹返回 Optional.empty()，使本例进入指定业务状态。
        when(catalog.fingerprint(any(),any(),any())).thenReturn(Optional.empty());
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(input())).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认 store,cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(store,cards);
    }
    // BM25 超过有界执行时间后失败，不另行用 SQL 全目录检索补结果。
    @Test void boundedTimeoutDoesNotFallBackToSqlCatalogSearch(){
        // 拦截执行检索，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(store.search(eq(contract),any())).thenAnswer(call->{
            // 故意延长模拟依赖执行，使服务的有限截止时间先到达。
            Thread.sleep(5000);
            // 返回构造候选命中页及总量精确性得到的测试数据或业务结果。
            return new ProductSearchPage(List.of(),0,true,1,100);});
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ApiException。
        assertThatThrownBy(()->service(Duration.ofMillis(100)).search(input())).isInstanceOf(ApiException.class);
        // 确认 cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(cards);
    }
    // 超长查询直接校验失败，不能截断查询后继续访问任何检索依赖。
    @Test void unsupportedQueryIsRejectedWithoutTruncation(){
        // 保存 in：生成导购查询，包含分类、预算、场景、规格、排除品牌和库存约束。
        var in=input();
        // 构造 bad：导购用户查询与目录硬约束输入，数据由本用例固定。
        var bad=new GuideCandidateRequest("x".repeat(201),in.categoryId(),in.budgetMin(),in.budgetMax(),in.scenario(),in.specs(),in.excludeBrands(),true);
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出业务错误 输入校验失败（ErrorCode.VALIDATION_FAILED）。
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).search(bad)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认 store,cards,catalog 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(store,cards,catalog);
    }
}
