// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入目录领域类型 *，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入并发工具 CancellationException，控制异步任务顺序并观察取消结果。
import java.util.concurrent.CancellationException;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.model.*;

// 逐商品知识摘录、引用上限及证据质量复核的测试。
class GuideRecommendationEvidenceServiceTests {
    // 模拟知识检索端口，支持限定商品及固定当轮检索策略，隔离外部调用。
    final RagKnowledgeRetrievalPort port=mock(RagKnowledgeRetrievalPort.class);
    // 创建商品证据解释服务，逐商品读取可核验摘录并分配引用，注入当前测试的模拟协作者。
    final GuideRecommendationEvidenceService service=new GuideRecommendationEvidenceService(port);
    // 让带策略快照的检索重载转发到测试端口，保留真实调用使用的引用策略。
    @BeforeEach void explicitSnapshotDelegatesToSyntheticPort(){
        // 准备模拟行为：按查询、商品范围与当轮检索策略获取知识候选，不访问真实外部服务。
        doCallRealMethod().when(port).retrieve(anyString(),anyString(),any(AnswerCitationLimit.class));
        // 在按查询、商品范围与当轮检索策略获取知识候选时执行回调，精确安排状态变化、异步输出或返回结果。
        doAnswer(inv->port.retrieve(inv.getArgument(0),inv.getArgument(1),((RagRetrievalPolicy)inv.getArgument(2)).citations()))
                // 把上述模拟返回或回调绑定到指定依赖调用。
                .when(port).retrieve(anyString(),anyString(),any(RagRetrievalPolicy.class));
    }
    // 根据参数 n 构造当轮引用上限，其他检索设置使用默认快照。 参数：n 表示合成商品编号或当前引用上限。
    RagRetrievalPolicy policy(int n){return new RagRetrievalPolicy(new AnswerCitationLimit(n),KnowledgeRetrievalSettings.defaults());}
    // 创建带匹配 SKU 与精确金额的合成商品卡片，编号由参数指定。 参数：id 表示合成编号或当前要模拟的账号标识。
    GuideProductCard card(String id){return new GuideProductCard(new PublicProductCard(id,"Synthetic title","Brand","","7","Category","",id+"1"),new BigDecimal("100.00"));}
    // 创建带来源、内容哈希与有效性信息的合成证据；参数控制摘录、分数或商品归属。 参数：product 表示知识检索必须绑定的商品编号。
    RagKnowledgeRetrievalPort.Candidate evidence(String product){return evidence(product,"Synthetic product-specific excerpt",.9,true);}
    // 创建带来源、内容哈希与有效性信息的合成证据；参数控制摘录、分数或商品归属。 参数：product 表示知识检索必须绑定的商品编号；quote 表示必须能核对到原文的摘录文本；score 表示语义证据得分；active 表示证据是否属于已校验的活动版本。
    RagKnowledgeRetrievalPort.Candidate evidence(String product,String quote,double score,boolean active){
        // 准备知识证据原文，供摘录与摘要一致性校验。
        String content="Synthetic product-specific excerpt";
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new RagKnowledgeRetrievalPort.Candidate("10","20","30",1,1,hash(content),quote,score,active,product,content,"Synthetic source",2);
    }
    // 将传入候选包装为 ALLOW 检索结果，便于单独验证解释服务仍会重新校验证据。 参数：cs 表示模拟策略允许返回的证据候选。
    RagKnowledgeRetrievalPort.RetrievalResult allowed(RagKnowledgeRetrievalPort.Candidate... cs){return new RagKnowledgeRetrievalPort.RetrievalResult(cs.length,1,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,List.of(cs),"ok"));}
    // 对传入文本按 UTF-8 计算 SHA-256 十六进制摘要；算法异常直接使测试失败。 参数：content 表示待计算摘要或保存的证据原文。
    static String hash(String content){try{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}catch(Exception e){throw new AssertionError(e);}}
    // 验证商品专属摘录生成匹配商品的推荐、检索记录和引用，且结果列表不可变。
    @Test void exactProductEvidenceCreatesImmutableMatchingQuoteHitAndCitation(){
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 allowed(evidence("9"))。
        when(port.retrieve("Synthetic title","9")).thenReturn(allowed(evidence("9")));
        // 保存 r：为每张候选卡读取商品专属证据并分配连续引用，供后续比较真实结果。 检查已绑定消息的引用列表应数量为 1。 检查通过门槛的证据或商品候选应数量为 1。
        var r=service.explain(List.of(card("9")),()->{});assertThat(r.citations()).hasSize(1);assertThat(r.candidates()).hasSize(1);
        // 检查保持业务顺序的商品卡片中的可追溯的商品推荐理由应等于 明确指定的证据可用性、原因、原文及引用序号。
        assertThat(r.products().getFirst().recommendation()).isEqualTo(new GuidePlanSnapshot.Recommendation("AVAILABLE","EXACT_PRODUCT_QUOTE","Synthetic product-specific excerpt",1));
        // 检查已绑定消息的引用列表中的限定的商品编号应等于 9。 检查通过门槛的证据或商品候选中的知识片段编号应等于 30。
        assertThat(r.citations().getFirst().productId()).isEqualTo(9);assertThat(r.candidates().getFirst().hit().chunkId()).isEqualTo(30);
        // 检查通过门槛的证据或商品候选中的是否实际注入模型上下文应为假。
        assertThat(r.candidates().getFirst().hit().selectedForPrompt()).isFalse();
        // 验证当前代码中的非法输入或失败调用必须抛出异常，且异常类型为 UnsupportedOperationException.class。
        assertThatThrownBy(()->r.products().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 验证通用知识与其他商品的知识均不能作为当前商品的推荐理由。
    @Test void generalAndOtherProductEvidenceCannotBecomeProductReasons(){
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 allowed(evidence(null),evidence("8"))。
        when(port.retrieve("Synthetic title","9")).thenReturn(allowed(evidence(null),evidence("8")));
        // 保存 r：为每张候选卡读取商品专属证据并分配连续引用，供后续比较真实结果。 检查已绑定消息的引用列表应为空集合。
        var r=service.explain(List.of(card("9")),()->{});assertThat(r.citations()).isEmpty();
        // 检查可追溯的商品推荐理由中的固定的业务原因码应等于 "NO_PRODUCT_EVIDENCE"。
        assertThat(r.products().getFirst().recommendation().reason()).isEqualTo("NO_PRODUCT_EVIDENCE");
    }
    // 验证虚构摘录、低分、失效或内容哈希不匹配的资料绝不生成引用。
    @Test void invalidLowScoreInactiveOrNonExcerptEvidenceIsNeverCited(){
        // 对列表中的每个样例重复本用例校验：虚构摘录、低分、失效或内容哈希不匹配的资料绝不生成引用。
        for(var c:List.of(evidence("9","Invented",.9,true),evidence("9","Synthetic",.71,true),evidence("9","Synthetic",.9,false),
                new RagKnowledgeRetrievalPort.Candidate("10","20","30",1,1,"0".repeat(64),"Synthetic",.9,true,"9","Synthetic","Synthetic source",1))){
            // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 allowed(c)。 保存 r：为每张候选卡读取商品专属证据并分配连续引用，供后续比较真实结果。
            when(port.retrieve("Synthetic title","9")).thenReturn(allowed(c));var r=service.explain(List.of(card("9")),()->{});
            // 检查已绑定消息的引用列表应为空集合。 检查可追溯的商品推荐理由中的固定的业务原因码应等于 "INVALID_EVIDENCE"。
            assertThat(r.citations()).isEmpty();assertThat(r.products().getFirst().recommendation().reason()).isEqualTo("INVALID_EVIDENCE");
        }
    }
    // 验证部分商品检索失败不改变商品顺序，剩余有效证据的引用仍从一连续编号。
    @Test void unavailableKnowledgeKeepsOriginalProductOrderAndContiguousEvidenceOrdinals(){
        // 使按查询、商品范围与当轮检索策略获取知识候选抛出本场景指定异常，观察错误传播与后续调用边界。
        when(port.retrieve("Synthetic title","8")).thenThrow(new IllegalStateException("synthetic private dependency detail"));
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 allowed(evidence("9"))。
        when(port.retrieve("Synthetic title","9")).thenReturn(allowed(evidence("9")));
        // 保存 r：为每张候选卡读取商品专属证据并分配连续引用，供后续比较真实结果。
        var r=service.explain(List.of(card("8"),card("9")),()->{});
        // 检查保持业务顺序的商品卡片应逐项且按顺序等于 "8","9"。
        assertThat(r.products()).extracting(p->p.product().id()).containsExactly("8","9");
        // 检查可追溯的商品推荐理由中的固定的业务原因码应等于 "RETRIEVAL_UNAVAILABLE"。 检查已绑定消息的引用列表中的连续引用序号应等于 1。
        assertThat(r.products().getFirst().recommendation().reason()).isEqualTo("RETRIEVAL_UNAVAILABLE");assertThat(r.citations().getFirst().ordinal()).isEqualTo(1);
    }
    // 验证检索策略拒绝时，即使适配器返回候选也不能使用其证据。
    @Test void refusedEvidenceIsNotUsedEvenWithSelectedCandidates(){
        // 设置按查询、商品范围与当轮检索策略获取知识候选时返回 显式构造的 RetrievalResult 业务基准。
        when(port.retrieve("Synthetic title","9")).thenReturn(new RagKnowledgeRetrievalPort.RetrievalResult(1,1,
                new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.REFUSED,List.of(evidence("9")),"refused")));
        // 检查已绑定消息的引用列表应为空集合。
        assertThat(service.explain(List.of(card("9")),()->{}).citations()).isEmpty();
    }
    // 验证取消可在检索前或检索过程中传播，后续商品不再发起检索。
    @Test void cancellationBeforeOrAfterRetrievalStopsWithoutFurtherCalls(){
        // 验证为每张候选卡读取商品专属证据并分配连续引用必须抛出异常，且异常类型为 CancellationException.class。 确认知识检索端口未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(()->service.explain(List.of(card("9")),()->{throw new CancellationException();})).isInstanceOf(CancellationException.class);verifyNoInteractions(port);
        // 使按查询、商品范围与当轮检索策略获取知识候选抛出本场景指定异常，观察错误传播与后续调用边界。
        when(port.retrieve("Synthetic title","9")).thenThrow(new CancellationException());
        // 验证为每张候选卡读取商品专属证据并分配连续引用必须抛出异常，且异常类型为 CancellationException.class。
        assertThatThrownBy(()->service.explain(List.of(card("9"),card("8")),()->{})).isInstanceOf(CancellationException.class);
        // 确认不会按查询、商品范围与当轮检索策略获取知识候选；该分支必须在此副作用前停止。
        verify(port,never()).retrieve("Synthetic title","8");
    }
    // 验证一次解释超过三个商品时在读取知识前即被拒绝。
    @Test void moreThanThreeProductsAreRejectedBeforeRetrieval(){
        // 验证为每张候选卡读取商品专属证据并分配连续引用必须抛出异常，且异常类型为 IllegalArgumentException.class。 确认知识检索端口未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(()->service.explain(Collections.nCopies(4,card("9")),()->{})).isInstanceOf(IllegalArgumentException.class);verifyNoInteractions(port);
    }
    // 验证整轮使用同一份已发布引用策略，达到上限后保留商品卡片但停止继续检索。
    @Test void onePublishedSnapshotCapsTheWholeAnswerAndRetainsAllCards(){
        // 模拟动态检索策略提供器，每轮读取一次阈值和引用上限快照，隔离外部调用。
        var limits=mock(RagRetrievalPolicyProvider.class);
        // 设置读取当前发布的得分阈值、窗口及引用上限快照时返回 policy(1),policy(3)。
        when(limits.current()).thenReturn(policy(1),policy(3));
        // 准备模拟行为：按查询、商品范围与当轮检索策略获取知识候选，不访问真实外部服务。
        doReturn(allowed(evidence("9"))).when(port).retrieve("Synthetic title","9",policy(1));
        // 创建商品证据解释服务，逐商品读取可核验摘录并分配引用，注入当前测试的模拟协作者。
        var configured=new GuideRecommendationEvidenceService(port,limits);
        // 保存 result：为每张候选卡读取商品专属证据并分配连续引用，供后续比较真实结果。
        var result=configured.explain(List.of(card("9"),card("8"),card("7")),()->{});
        // 检查已绑定消息的引用列表应数量为 1。 检查保持业务顺序的商品卡片应数量为 3。
        assertThat(result.citations()).hasSize(1);assertThat(result.products()).hasSize(3);
        // 检查保持业务顺序的商品卡片应等于 明确指定的证据可用性、原因、原文及引用序号。
        assertThat(result.products().subList(1,3)).allSatisfy(p->assertThat(p.recommendation()).isEqualTo(new GuidePlanSnapshot.Recommendation("UNAVAILABLE","CITATION_LIMIT_REACHED",null,null)));
        // 核对确实读取当前发布的得分阈值、窗口及引用上限快照，使用断言中给定的所有者、状态和业务参数。 确认不会按查询、商品范围与当轮检索策略获取知识候选；该分支必须在此副作用前停止。
        verify(limits).current();verify(port,never()).retrieve(eq("Synthetic title"),eq("8"),any(RagRetrievalPolicy.class));verify(port,never()).retrieve(eq("Synthetic title"),eq("7"),any(RagRetrievalPolicy.class));
    }
    // 验证没有证据的商品不消耗引用额度，额度留给后续有证据商品。
    @Test void unavailableProductDoesNotSpendAnOtherwiseAvailableCitation(){
        // 准备或捕获 limits，作为当前场景的输入、基准或后续断言对象。
        var limits=(RagRetrievalPolicyProvider)()->policy(1);
        // 准备模拟行为：按查询、商品范围与当轮检索策略获取知识候选，不访问真实外部服务。
        doReturn(new RagKnowledgeRetrievalPort.RetrievalResult(0,1,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.REFUSED,List.of(),"none"))).when(port).retrieve("Synthetic title","8",policy(1));
        // 准备模拟行为：按查询、商品范围与当轮检索策略获取知识候选，不访问真实外部服务。
        doReturn(allowed(evidence("9"))).when(port).retrieve("Synthetic title","9",policy(1));
        // 创建商品证据解释服务，逐商品读取可核验摘录并分配引用，注入当前测试的模拟协作者。
        var result=new GuideRecommendationEvidenceService(port,limits).explain(List.of(card("8"),card("9"),card("7")),()->{});
        // 检查已绑定消息的引用列表应数量为 1。 检查已绑定消息的引用列表中的连续引用序号应等于 1。 检查已绑定消息的引用列表中的限定的商品编号应等于 9。
        assertThat(result.citations()).hasSize(1);assertThat(result.citations().getFirst().ordinal()).isEqualTo(1);assertThat(result.citations().getFirst().productId()).isEqualTo(9);
        // 检查可追溯的商品推荐理由中的固定的业务原因码应等于 "NO_PRODUCT_EVIDENCE"。 检查可追溯的商品推荐理由中的固定的业务原因码应等于 "CITATION_LIMIT_REACHED"。
        assertThat(result.products().getFirst().recommendation().reason()).isEqualTo("NO_PRODUCT_EVIDENCE");assertThat(result.products().get(2).recommendation().reason()).isEqualTo("CITATION_LIMIT_REACHED");
    }
    // 验证策略读取失败直接报告依赖异常，不能伪装成所有商品均无摘录。
    @Test void failedConfigurationDoesNotBecomeASetOfUnavailableExcerpts(){
        // 模拟动态检索策略提供器，每轮读取一次阈值和引用上限快照，隔离外部调用。
        var limits=mock(RagRetrievalPolicyProvider.class);
        // 使读取当前发布的得分阈值、窗口及引用上限快照抛出本场景指定异常，观察错误传播与后续调用边界。
        when(limits.current()).thenThrow(new com.example.smartmall.shared.error.ApiException(com.example.smartmall.shared.error.ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        // 验证非法参数不能构造领域类型 GuideRecommendationEvidenceService，且异常类型为 com.example.smartmall.shared.error.ApiException.class。 确认知识检索端口未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(()->new GuideRecommendationEvidenceService(port,limits).explain(List.of(card("9")),()->{})).isInstanceOf(com.example.smartmall.shared.error.ApiException.class);verifyNoInteractions(port);
    }
    // 验证即使引用配置允许十条，每个商品最多取一条且最多处理三个商品。
    @Test void maximumTenStillUsesOneScopedExcerptPerProductAtMostThree(){
        // 模拟动态检索策略提供器，每轮读取一次阈值和引用上限快照，隔离外部调用。 设置读取当前发布的得分阈值、窗口及引用上限快照时返回 policy(10)。
        var limits=mock(RagRetrievalPolicyProvider.class);when(limits.current()).thenReturn(policy(10));
        // 对列表中的每个样例重复本用例校验：即使引用配置允许十条，每个商品最多取一条且最多处理三个商品。
        for(String id:List.of("7","8","9"))doReturn(allowed(evidence(id))).when(port).retrieve("Synthetic title",id,policy(10));
        // 创建商品证据解释服务，逐商品读取可核验摘录并分配引用，注入当前测试的模拟协作者。 检查已绑定消息的引用列表应数量为 3。 核对确实读取当前发布的得分阈值、窗口及引用上限快照，使用断言中给定的所有者、状态和业务参数。
        var result=new GuideRecommendationEvidenceService(port,limits).explain(List.of(card("7"),card("8"),card("9")),()->{});assertThat(result.citations()).hasSize(3);verify(limits).current();
    }
    // 验证降低阈值的当轮快照真实生效，并在多个商品之间保持一致。
    @Test void lowerCapturedThresholdActuallyAllowsVerifiedProductExcerptsAndStaysFixedAcrossProducts(){
        // 模拟动态检索策略提供器，每轮读取一次阈值和引用上限快照，隔离外部调用。
        var provider=mock(RagRetrievalPolicyProvider.class);
        // 准备降低得分阈值后的当轮检索策略快照。
        var low=new RagRetrievalPolicy(new AnswerCitationLimit(3),new KnowledgeRetrievalSettings(new BigDecimal("0.5"),2,7));
        // 设置读取当前发布的得分阈值、窗口及引用上限快照时返回 low,RagRetrievalPolicy.defaults()。
        when(provider.current()).thenReturn(low,RagRetrievalPolicy.defaults());
        // 对列表中的每个样例重复本用例校验：降低阈值的当轮快照真实生效，并在多个商品之间保持一致。
        for(String id:List.of("8","9"))doReturn(allowed(evidence(id,"Synthetic",.6,true))).when(port).retrieve("Synthetic title",id,low);
        // 创建商品证据解释服务，逐商品读取可核验摘录并分配引用，注入当前测试的模拟协作者。
        var result=new GuideRecommendationEvidenceService(port,provider).explain(List.of(card("8"),card("9")),()->{});
        // 检查已绑定消息的引用列表应数量为 2。 核对确实读取当前发布的得分阈值、窗口及引用上限快照，使用断言中给定的所有者、状态和业务参数。
        assertThat(result.citations()).hasSize(2);verify(provider).current();
    }
    // 验证服务端较高阈值不能被适配器声称“已选中”的低分证据绕过。
    @Test void higherCapturedThresholdStillRejectsASelectedCandidateFromAnUntrustedAdapter(){
        // 准备提高得分阈值后的当轮检索策略快照。
        var high=new RagRetrievalPolicy(new AnswerCitationLimit(5),new KnowledgeRetrievalSettings(new BigDecimal("0.95"),10,10));
        // 准备模拟行为：按查询、商品范围与当轮检索策略获取知识候选，不访问真实外部服务。
        doReturn(allowed(evidence("9"))).when(port).retrieve("Synthetic title","9",high);
        // 创建商品证据解释服务，逐商品读取可核验摘录并分配引用，注入当前测试的模拟协作者。
        var result=new GuideRecommendationEvidenceService(port,()->high).explain(List.of(card("9")),()->{});
        // 检查已绑定消息的引用列表应为空集合。 检查可追溯的商品推荐理由中的固定的业务原因码应等于 "INVALID_EVIDENCE"。
        assertThat(result.citations()).isEmpty();assertThat(result.products().getFirst().recommendation().reason()).isEqualTo("INVALID_EVIDENCE");
    }
}
