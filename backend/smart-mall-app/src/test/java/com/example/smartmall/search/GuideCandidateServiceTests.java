// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;

// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.catalog.application.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.embedding.domain.*;
// 引入 GuideCandidateService，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.GuideCandidateService;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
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

// 校验导购向量候选的硬约束复核、排序保留、超时和有限候选窗口。
class GuideCandidateServiceTests {
    // 把 embedding 设为 Mockito 替身，独立控制向量模型客户端的返回、故障和调用次数。
    final EmbeddingClient embedding=mock(EmbeddingClient.class);
    // 把 store 设为 Mockito 替身，独立控制导购有限窗口向量召回端口的返回、故障和调用次数。
    final GuideVectorCandidateStore store=mock(GuideVectorCandidateStore.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 cards 设为 Mockito 替身，独立控制MySQL 公开卡片和硬约束复核服务的返回、故障和调用次数。
    final PublicProductCardQueryService cards=mock(PublicProductCardQueryService.class);
    // 创建本测试专属的有界工作线程数量，供并发检索和取消行为验证。
    final ExecutorService executor=Executors.newFixedThreadPool(2);
    // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract contract=new ProductSearchIndexContract("guide-unit",1,2);
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(contract);
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0,List.of(1.0,0.0)))，使本例进入指定业务状态。
        when(embedding.embed(anyList())).thenReturn(List.of(new EmbeddingVector(0,List.of(1.0,0.0))));}
    // 释放本测试创建的 ES 连接或工作线程；并发用例按具体断言检查线程和中断状态。
    @AfterEach void close(){
        // 停止本测试创建的执行器并中断未结束任务，释放工作线程。
        executor.shutdownNow();}
    // 用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
    GuideCandidateService service(Duration timeout){
        // 返回构造GuideCandidateService得到的测试数据或业务结果。
        return new GuideCandidateService(embedding,store,indexes,cards,executor,new ProductSearchExecutionProperties(timeout,2,2));}
    // 生成包含文字、过滤和分页的合法查询条件，供用例修改其中一个边界。
    GuideCandidateCriteria criteria(){
        // 返回构造导购文本、分类、预算、规格、排除品牌与库存硬约束得到的测试数据或业务结果。
        return new GuideCandidateCriteria("耳机","7",new BigDecimal("80"),new BigDecimal("120"),"通勤",Map.of("color","black"),List.of("Excluded"),true);}
    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    ProductSearchHit hit(int id){
        // 返回构造ES 商品命中、价格、库存、状态、版本和分数得到的测试数据或业务结果。
        return new ProductSearchHit(""+id,"Synthetic","Allowed","7",new BigDecimal("50"),new BigDecimal("100"),true,"ON_SALE",1,1.0);}
    // 生成公开商品卡片，模拟 MySQL 复核后仍可展示的商品。
    GuideProductCard card(int id){
        // 返回构造通过导购硬约束的公开商品卡片与匹配 SKU 价格得到的测试数据或业务结果。
        return new GuideProductCard(new PublicProductCard(""+id,"Synthetic","Allowed","","7","Synthetic","",""+(id+100)),new BigDecimal("100"));}

    // MySQL 按预算、规格、排除品牌和库存复核候选，过滤陈旧商品后保留向量顺序。
    @Test void retainsVectorRankWhileRevalidatingEveryHardConstraintAndFilteringStaleCandidates(){
        // 保存 criteria：生成包含文字、过滤和分页的合法查询条件，供用例修改其中一个边界。
        var criteria=criteria();
        // 预设执行检索返回 List.of(hit(3),hit(1),hit(2))，使本例进入指定业务状态。
        when(store.search(contract,criteria,List.of(1.0,0.0))).thenReturn(List.of(hit(3),hit(1),hit(2)));
        // 预设按导购全部硬约束复核候选 SKU返回 List.of(card(2),card(3))，使本例进入指定业务状态。
        when(cards.findGuideEligible(List.of(3L,1L,2L),"7",criteria.budgetMin(),criteria.budgetMax(),criteria.specs(),criteria.excludeBrands(),true)).thenReturn(List.of(card(2),card(3)));
        // 保存 result：用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
        var result=service(Duration.ofSeconds(1)).find(criteria);
        // 断言导购候选（result.candidates()）所提取的 c->c.product().id()：按顺序恰好包含 "3", "2"。
        assertThat(result.candidates()).extracting(c->c.product().id()).containsExactly("3","2");
        // 断言有限窗口候选数（result.candidateCount()）：等于 2。
        assertThat(result.candidateCount()).isEqualTo(2);
        // 断言索引陈旧标记（result.indexStale()）：为真。
        assertThat(result.indexStale()).isTrue();
        // 断言候选窗口已满标记（result.windowFull()）：为假。
        assertThat(result.windowFull()).isFalse();
        // 断言检索结果分类（result.outcome()）：等于 "CANDIDATES"。
        assertThat(result.outcome()).isEqualTo("CANDIDATES");
        // 确认发生为查询或商品正文生成向量。
        verify(embedding).embed(List.of("耳机\n通勤"));
    }

    // 导购向量生成失败必须报依赖不可用，不能解释为空候选或普通关键词回退。
    @Test void embeddingFailureCannotBecomeEmptyResultsOrKeywordFallback(){
        // 预设为查询或商品正文生成向量抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(embedding.embed(anyList())).thenThrow(new EmbeddingUnavailableException());
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ProductSearchUnavailableException。
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.");
        // 确认 store,cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(store,cards);
    }

    // 向量索引和目录读取失败均保留依赖失败语义，并清除上游私有错误内容。
    @Test void searchAndCatalogFailuresRemainDependencyFailures(){
        // 预设执行检索抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(store.search(any(),any(),anyList())).thenThrow(new ProductSearchUnavailableException());
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ProductSearchUnavailableException。
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class);
        // 确认 cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(cards);
        // 覆盖已有依赖桩的返回值，进入本用例下一组状态。
        doReturn(List.of(hit(1))).when(store).search(any(),any(),anyList());
        // 预设按导购全部硬约束复核候选 SKU抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("synthetic private address"));
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ProductSearchUnavailableException。
        assertThatThrownBy(()->service(Duration.ofSeconds(1)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessageNotContaining("private");
    }

    // 共享截止时间在向量生成阶段耗尽后取消任务，后续检索与目录读取不得发生。
    @Test void sharedDeadlineCancelsEmbeddingBeforeAnySearchOrCatalogRead(){
        // 拦截为查询或商品正文生成向量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(embedding.embed(anyList())).thenAnswer(invocation->{
            // 故意延长模拟依赖执行，使服务的有限截止时间先到达。
            Thread.sleep(10000);
            // 返回构造输入批次位置与合成浮点向量得到的测试数据或业务结果。
            return List.of(new EmbeddingVector(0,List.of(1.0,0.0)));});
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ProductSearchUnavailableException。
        assertThatThrownBy(()->service(Duration.ofMillis(100)).find(criteria())).isInstanceOf(ProductSearchUnavailableException.class);
        // 确认 store,cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(store,cards);
    }

    // 拒绝空查询、非法分类、倒置预算、价格精度和规格键/排除品牌数量越界，并复制输入规格防修改。
    @Test void schemaRejectsUnboundedOrAmbiguousHardConstraints(){
        // 断言构造导购文本、分类、预算、规格、排除品牌与库存硬约束会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new GuideCandidateCriteria("",null,null,null,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造导购文本、分类、预算、规格、排除品牌与库存硬约束会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new GuideCandidateCriteria("q","0",null,null,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造导购文本、分类、预算、规格、排除品牌与库存硬约束会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,new BigDecimal("2"),BigDecimal.ONE,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造导购文本、分类、预算、规格、排除品牌与库存硬约束会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,null,new BigDecimal("1.001"),null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造导购文本、分类、预算、规格、排除品牌与库存硬约束会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,null,null,null,Map.of("a.b","x"),null,false)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造导购文本、分类、预算、规格、排除品牌与库存硬约束会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new GuideCandidateCriteria("q",null,null,null,null,null,Collections.nCopies(11,"x"),false)).isInstanceOf(IllegalArgumentException.class);
        // 构造 spec：可修改测试映射，数据由本用例固定。
        var spec=new HashMap<String,String>();
        // 修改测试状态 spec.put("color","black");，准备下一条断言所需的投影或观测条件。
        spec.put("color","black");
        // 构造 request：导购文本、分类、预算、规格、排除品牌与库存硬约束，数据由本用例固定。
        var request=new GuideCandidateCriteria("q",null,null,null,null,spec,null,false);
        // 清空调用方持有的可变测试容器，验证查询已防御性复制或复用下一组输入。
        spec.clear();
        // 断言规格硬约束（request.specs()）：包含映射 "color", "black"。
        assertThat(request.specs()).containsEntry("color","black");
    }

    // 满一百条窗口提示缩小范围；合法空窗口只说明窗口内没有候选，不声称全目录精确总量。
    @Test void reportsBoundedWindowAndNarrowingWithoutClaimingAnExactCatalogTotal(){
        // 保存 hits：调用 IntStream.rangeClosed(1,100).mapToObj(this::hit).toList()。
        var hits=IntStream.rangeClosed(1,100).mapToObj(this::hit).toList();
        // 预设执行检索返回 hits，使本例进入指定业务状态。
        when(store.search(any(),any(),anyList())).thenReturn(hits);
        // 预设按导购全部硬约束复核候选 SKU返回 IntStream.rangeClosed(1,100).mapToObj(this::card).toList()，使本例进入指定业务状态。
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean()))
                .thenReturn(IntStream.rangeClosed(1,100).mapToObj(this::card).toList());
        // 保存 result：用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
        var result=service(Duration.ofSeconds(1)).find(criteria());
        // 断言有限窗口候选数（result.candidateCount()）：等于 100。
        assertThat(result.candidateCount()).isEqualTo(100);
        // 断言候选窗口已满标记（result.windowFull()）：为真。
        assertThat(result.windowFull()).isTrue();
        // 断言检索结果分类（result.outcome()）：等于 "NEEDS_NARROWING"。
        assertThat(result.outcome()).isEqualTo("NEEDS_NARROWING");
        // 预设执行检索返回 List.of()，使本例进入指定业务状态。
        when(store.search(any(),any(),anyList())).thenReturn(List.of());
        // 预设按导购全部硬约束复核候选 SKU返回 List.of()，使本例进入指定业务状态。
        when(cards.findGuideEligible(anyList(),any(),any(),any(),anyMap(),anyList(),anyBoolean())).thenReturn(List.of());
        // 断言检索结果分类（service(Duration.ofSeconds(1)).find(criteria()).outcome()）：等于 "NO_CANDIDATES_IN_WINDOW"。
        assertThat(service(Duration.ofSeconds(1)).find(criteria()).outcome()).isEqualTo("NO_CANDIDATES_IN_WINDOW");
    }
}
