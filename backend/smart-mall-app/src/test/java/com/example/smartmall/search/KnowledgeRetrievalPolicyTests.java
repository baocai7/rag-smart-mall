// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.rag.application.*;
// 引入知识双路候选融合与证据门槛评估。
import com.example.smartmall.search.application.KnowledgeHybridEvidenceService;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.shared.model.*;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验引用上限、检索 TopK 和相似度阈值组成的策略如何约束真实证据。
class KnowledgeRetrievalPolicyTests {
    // 用本例的受控依赖组装 evidence，测试知识双路候选融合与证据门槛评估的实际实现。
    final KnowledgeHybridEvidenceService evidence=new KnowledgeHybridEvidenceService(new KnowledgeEvidenceService());
    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    KnowledgeSearchHit hit(double score,KnowledgeSearchRetriever route){
        // 固定 text 的测试输入为 "Synthetic verified evidence"，保证边界条件可重复。
        String text="Synthetic verified evidence";
        // 返回构造知识来源、版本、分块、正文哈希、页码与检索路分数得到的测试数据或业务结果。
        return new KnowledgeSearchHit("1","2","2:1",null,1,1,KnowledgeIndexDocument.sha256(text),text,route==KnowledgeSearchRetriever.KNN?(1+score)/2:score,route);}
    // 显式快照阈值可以放宽或收紧真实证据门槛，决策随之允许或澄清。
    @Test void capturedThresholdCanRaiseOrLowerTheRealEvidenceGate(){
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var result=new KnowledgeHybridSearchResult(List.of(),List.of(hit(.6,KnowledgeSearchRetriever.KNN)),0,1,0,1,1,null);
        // 断言允许引用的证据（evidence.evaluate(result,5,.5).selected()）：数量为 1。
        assertThat(evidence.evaluate(result,5,.5).selected()).hasSize(1);
        // 断言决策类型（evidence.evaluate(result,5,.7).type()）：等于 KnowledgeEvidenceService.DecisionType.CLARIFY。
        assertThat(evidence.evaluate(result,5,.7).type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);}
    // 阈值为零可明确接受已验证的纯关键词证据，任意正阈值仍要求正语义强度。
    @Test void zeroThresholdExplicitlyAllowsVerifiedKeywordOnlyEvidence(){
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var result=new KnowledgeHybridSearchResult(List.of(hit(3.2,KnowledgeSearchRetriever.BM25)),List.of(),1,0,1,0,1,KnowledgeHybridSearchResult.Degradation.EMBEDDING_UNAVAILABLE);
        // 断言允许引用的证据（evidence.evaluate(result,5,0).selected()）：数量为 1。
        assertThat(evidence.evaluate(result,5,0).selected()).hasSize(1);
        // 断言允许引用的证据（evidence.evaluate(result,5,.000001).selected()）：为空集合。
        assertThat(evidence.evaluate(result,5,.000001).selected()).isEmpty();}
    // 策略阈值规范化小数表示，但拒绝越界或精度溢出，不能静默四舍五入。
    @Test void policyValuesAreCanonicalFiniteAndBoundedWithoutSilentlyRounding(){
        // 断言new KnowledgeRetrievalSettings(new BigDecimal("0.7200000"),1,10).similarityThreshold()：等于 new BigDecimal("0.72")。
        assertThat(new KnowledgeRetrievalSettings(new BigDecimal("0.7200000"),1,10).similarityThreshold()).isEqualTo(new BigDecimal("0.72"));
        // 断言构造相似度门槛及两路各自 TopK 的检索快照会抛出异常 IllegalArgumentException。
        for(String s:List.of("-0.1","1.1","0.12345600000000001","1e-1000"))assertThatThrownBy(()->new KnowledgeRetrievalSettings(new BigDecimal(s),1,10)).isInstanceOf(IllegalArgumentException.class);}
    // 端口默认策略适配按完整阈值与引用快照筛选，同时保留候选数和检索耗时。
    @Test void defaultPortFiltersUsingTheFullSnapshotAndRetainsTelemetry(){
        // 保存 low：构造Candidate。
        var low=new RagKnowledgeRetrievalPort.Candidate("1","2","3",1,1,"a".repeat(64),"Synthetic",.6,true);
        // 保存 port：RagKnowledgeRetrievalPort，来自构造RetrievalResult。
        RagKnowledgeRetrievalPort port=(text,id)->new RagKnowledgeRetrievalPort.RetrievalResult(9,33,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,List.of(low),null));
        // 构造 policy：引用条数与检索参数组成的完整回答策略快照，数据由本用例固定。
        var policy=new RagRetrievalPolicy(new AnswerCitationLimit(1),new KnowledgeRetrievalSettings(new BigDecimal("0.7"),2,3));
        // 执行取得经来源登记核验的 RAG 证据并保存result，后续核对真实返回字段与当前场景预期。
        var result=port.retrieve("synthetic",null,policy);
        // 断言证据决策的决策类型（result.decision().type()）：等于 RagKnowledgeRetrievalPort.DecisionType.CLARIFY。
        assertThat(result.decision().type()).isEqualTo(RagKnowledgeRetrievalPort.DecisionType.CLARIFY);
        // 断言证据决策的允许引用的证据（result.decision().selected()）：为空集合。
        assertThat(result.decision().selected()).isEmpty();
        // 断言有限窗口候选数（result.candidateCount()）：等于 9。
        assertThat(result.candidateCount()).isEqualTo(9);
        // 断言检索耗时（result.durationMs()）：等于 33。
        assertThat(result.durationMs()).isEqualTo(33);}
    // ES KNN 的 (1+cosine)/2 分数先还原为余弦，再与证据阈值比较。
    @Test void rawElasticScoreMustBeConvertedBeforeComparingTheCosineThreshold(){
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var result=new KnowledgeHybridSearchResult(List.of(),List.of(hit(.6,KnowledgeSearchRetriever.KNN)),0,1,0,1,1,null);
        // 断言语义候选的证据或召回分数（result.semanticHits().getFirst().score()）：等于 .8。
        assertThat(result.semanticHits().getFirst().score()).isEqualTo(.8);
        // 断言允许引用的证据（evidence.evaluate(result,5,.72).selected()）：为空集合。
        assertThat(evidence.evaluate(result,5,.72).selected()).isEmpty();
        // 断言允许引用的证据的证据或召回分数（evidence.evaluate(result,5,.5).selected().getFirst().score()）：在指定误差内接近 .6, org.assertj.core.data.Offset.offset(1e-12)。
        assertThat(evidence.evaluate(result,5,.5).selected().getFirst().score()).isCloseTo(.6,org.assertj.core.data.Offset.offset(1e-12));}
    // 负向对齐向量的证据强度归零，正门槛不能放行。
    @Test void negativelyAlignedVectorsHaveNoPositiveEvidenceStrength(){
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var result=new KnowledgeHybridSearchResult(List.of(),List.of(hit(-.6,KnowledgeSearchRetriever.KNN)),0,1,0,1,1,null);
        // 断言允许引用的证据（evidence.evaluate(result,5,.000001).selected()）：为空集合。
        assertThat(evidence.evaluate(result,5,.000001).selected()).isEmpty();
        // 断言允许引用的证据的证据或召回分数（evidence.evaluate(result,5,0).selected().getFirst().score()）：为零。
        assertThat(evidence.evaluate(result,5,0).selected().getFirst().score()).isZero();}
}
