// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.rag.application.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.shared.model.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入集合或可选值工具 IntStream，组织候选、查询条件和测试数据。
import java.util.stream.IntStream;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验引用条数与完整检索策略在一次回答中的快照语义及证据门槛。
class AnswerCitationRetrievalTests {
    // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
    final KnowledgeSearchIndexProvisioner provisioner=mock(KnowledgeSearchIndexProvisioner.class);
    // 把 search 设为 Mockito 替身，独立控制已验证范围内的知识双路检索编排的返回、故障和调用次数。
    final KnowledgeHybridSearchService search=mock(KnowledgeHybridSearchService.class);
    // 把 metadata 设为 Mockito 替身，独立控制当前生效来源与分块登记端口的返回、故障和调用次数。
    final RagKnowledgeSourceMetadataPort metadata=mock(RagKnowledgeSourceMetadataPort.class);
    // 把 limits 设为 Mockito 替身，独立控制当前引用条数配置提供器的返回、故障和调用次数。
    final AnswerCitationLimitProvider limits=mock(AnswerCitationLimitProvider.class);
    // 用本例的受控依赖组装 evidence，测试知识双路候选融合与证据门槛评估的实际实现。
    final KnowledgeHybridEvidenceService evidence=new KnowledgeHybridEvidenceService(new KnowledgeEvidenceService());
    // 用本例的受控依赖组装 adapter，测试RagKnowledgeRetrievalAdapter的实际实现。
    final RagKnowledgeRetrievalAdapter adapter=new RagKnowledgeRetrievalAdapter(provisioner,search,evidence,metadata,limits);
    // 准备十条带一致来源、分块登记和哈希的双路候选，供引用上限与策略快照用例复用。
    void prepare(){
        // 构造 keyword：知识来源、版本、分块、正文哈希、页码与检索路分数，数据由本用例固定。
        var keyword=IntStream.rangeClosed(1,10).mapToObj(n->new KnowledgeSearchHit("10","20","20:"+n,null,1,1,KnowledgeIndexDocument.sha256("Synthetic evidence "+n),"Synthetic evidence "+n,.99-n*.005,KnowledgeSearchRetriever.BM25)).toList();
        // 构造 semantic：知识来源、版本、分块、正文哈希、页码与检索路分数，数据由本用例固定。
        var semantic=keyword.stream().map(h->new KnowledgeSearchHit(h.sourceId(),h.versionId(),h.chunkId(),h.productId(),h.pageFrom(),h.pageTo(),h.contentHash(),h.content(),(1+h.score())/2,KnowledgeSearchRetriever.KNN)).toList();
        // 预设读取部署索引契约返回 new KnowledgeSearchIndexContract("knowledge",1,3,"ik_smart")，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge",1,3,"ik_smart"));
        // 预设执行检索返回 new KnowledgeHybridSearchResult(keyword,semantic,10,10,1,1,2,null)，使本例进入指定业务状态。
        when(search.search(any(),any(),any())).thenReturn(new KnowledgeHybridSearchResult(keyword,semantic,10,10,1,1,2,null));
        // 预设读取当前生效知识来源返回 Map.of("20",new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Synthetic source",1))，使本例进入指定业务状态。
        when(metadata.findActiveByVersionIds(any())).thenReturn(Map.of("20",new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Synthetic source",1)));
        // 构造 chunks：可修改测试映射，数据由本用例固定。
        var chunks=new HashMap<String,RagKnowledgeSourceMetadataPort.ChunkMetadata>();
        // 遍历 int n=1;n<=10;n++，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(int n=1;n<=10;n++)chunks.put("20:"+n,new RagKnowledgeSourceMetadataPort.ChunkMetadata(100+n,"20:"+n,"10","20",KnowledgeIndexDocument.sha256("Synthetic evidence "+n),1,1));
        // 预设读取当前生效分块登记与哈希页码返回 chunks，使本例进入指定业务状态。
        when(metadata.findActiveChunksByDocumentIds(any())).thenReturn(chunks);
    }
    // 引用上限在每次请求开始读取：第一次允许十条，第二次改为一条且不反向修改第一次结果。
    @Test void liveLimitTenExpandsTheRealEvidenceWindowAndNextRequestUsesOne(){
        // 复用测试准备步骤：准备十条带一致来源、分块登记和哈希的双路候选，供引用上限与策略快照用例复用。
        prepare();
        // 预设读取当前身份或配置快照返回 new AnswerCitationLimit(10), new AnswerCitationLimit(1)，使本例进入指定业务状态。
        when(limits.current()).thenReturn(new AnswerCitationLimit(10),new AnswerCitationLimit(1));
        // 执行取得经来源登记核验的 RAG 证据并保存first，后续核对真实返回字段与当前场景预期。
        var first=adapter.retrieve("synthetic",null);
        // 断言证据决策的允许引用的证据（first.decision().selected()）：数量为 10。
        assertThat(first.decision().selected()).hasSize(10);
        // 断言有限窗口候选数（first.candidateCount()）：等于 10。
        assertThat(first.candidateCount()).isEqualTo(10);
        // 断言证据决策的允许引用的证据（adapter.retrieve("synthetic",null).decision().selected()）：数量为 1。
        assertThat(adapter.retrieve("synthetic",null).decision().selected()).hasSize(1);
        // 确认发生读取当前身份或配置快照，调用次数为 2。
        verify(limits,times(2)).current();
        // 断言证据决策的允许引用的证据（first.decision().selected()）：数量为 10。
        assertThat(first.decision().selected()).hasSize(10);
    }
    // 显式引用上限快照直接约束证据选择，不再读取当前配置。
    @Test void explicitAnswerSnapshotNeverRereadsCurrentSettings(){
        // 复用测试准备步骤：准备十条带一致来源、分块登记和哈希的双路候选，供引用上限与策略快照用例复用。
        prepare();
        // 执行取得经来源登记核验的 RAG 证据并保存result，后续核对真实返回字段与当前场景预期。
        var result=adapter.retrieve("synthetic",null,new AnswerCitationLimit(9));
        // 断言证据决策的允许引用的证据（result.decision().selected()）：数量为 9。
        assertThat(result.decision().selected()).hasSize(9);
        // 确认 limits 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(limits);
    }
    // 策略读取失败时立即中止，不访问搜索、索引契约或来源元数据。
    @Test void unavailableSettingsStopBeforeRetrievalOrMetadataReads(){
        // 预设读取当前身份或配置快照抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(limits.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        // 断言取得经来源登记核验的 RAG 证据会抛出异常 ApiException。
        assertThatThrownBy(()->adapter.retrieve("synthetic",null)).isInstanceOf(ApiException.class);
        // 确认 provisioner,search,metadata 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(provisioner,search,metadata);
    }
    // 扩大引用上限不能放行低于相似度门槛的证据，仍返回澄清决策。
    @Test void aLargerLimitDoesNotAdmitUnverifiedOrBelowThresholdEvidence(){
        // 构造 low：知识来源、版本、分块、正文哈希、页码与检索路分数，数据由本用例固定。
        var low=new KnowledgeSearchHit("10","20","20:1",null,1,1,KnowledgeIndexDocument.sha256("Synthetic"),"Synthetic",.71,KnowledgeSearchRetriever.KNN);
        // 执行融合知识候选并按阈值与引用上限作证据决策并保存result，后续核对真实返回字段与当前场景预期。
        var result=evidence.evaluate(new KnowledgeHybridSearchResult(List.of(),List.of(low),0,1,0,1,1,null),10);
        // 断言决策类型（result.type()）：等于 KnowledgeEvidenceService.DecisionType.CLARIFY。
        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);
        // 断言允许引用的证据（result.selected()）：为空集合。
        assertThat(result.selected()).isEmpty();
    }
    // 端口默认快照适配只裁剪选中证据，保留原始候选数量与检索耗时。
    @Test void explicitPortDefaultAppliesTheLimitWithoutChangingRetrievalTelemetry(){
        // 保存 candidate：构造Candidate。
        var candidate=new RagKnowledgeRetrievalPort.Candidate("1","2","3",1,1,"a".repeat(64),"Synthetic",.9,true);
        // 保存 port：RagKnowledgeRetrievalPort，来自构造RetrievalResult。
        RagKnowledgeRetrievalPort port=(text,product)->new RagKnowledgeRetrievalPort.RetrievalResult(15,37,new RagKnowledgeRetrievalPort.Decision(RagKnowledgeRetrievalPort.DecisionType.ALLOW,Collections.nCopies(5,candidate),null));
        // 执行取得经来源登记核验的 RAG 证据并保存result，后续核对真实返回字段与当前场景预期。
        var result=port.retrieve("synthetic",null,new AnswerCitationLimit(2));
        // 断言有限窗口候选数（result.candidateCount()）：等于 15。
        assertThat(result.candidateCount()).isEqualTo(15);
        // 断言检索耗时（result.durationMs()）：等于 37。
        assertThat(result.durationMs()).isEqualTo(37);
        // 断言证据决策的允许引用的证据（result.decision().selected()）：数量为 2。
        assertThat(result.decision().selected()).hasSize(2);
    }
    // 一次回答只读取一次完整策略，TopK 与阈值同一快照进入真实检索及证据选择。
    @Test void normalAnswerCapturesTheCompletePolicyOnceAndPassesItToRealEvidenceSelection(){
        // 复用测试准备步骤：准备十条带一致来源、分块登记和哈希的双路候选，供引用上限与策略快照用例复用。
        prepare();
        // 把 policies 设为 Mockito 替身，独立控制完整检索策略快照提供器的返回、故障和调用次数。
        var policies=mock(RagRetrievalPolicyProvider.class);
        // 构造 policy：引用条数与检索参数组成的完整回答策略快照，数据由本用例固定。
        var policy=new RagRetrievalPolicy(new AnswerCitationLimit(3),new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.98"),2,7));
        // 预设读取当前身份或配置快照返回 policy, RagRetrievalPolicy.defaults()，使本例进入指定业务状态。
        when(policies.current()).thenReturn(policy,RagRetrievalPolicy.defaults());
        // 用本例的受控依赖组装 configured，测试RagKnowledgeRetrievalAdapter的实际实现。
        var configured=new RagKnowledgeRetrievalAdapter(provisioner,search,evidence,metadata,policies);
        // 断言证据决策的允许引用的证据（configured.retrieve("synthetic",null).decision().selected()）：数量为 2。
        assertThat(configured.retrieve("synthetic",null).decision().selected()).hasSize(2);
        // 确认发生读取当前身份或配置快照。
        verify(policies).current();
        // 确认发生执行检索。
        verify(search).search(any(),any(),eq(policy.retrieval()));
    }
    // 传入完整检索快照时不访问任何实时策略或引用配置提供器。
    @Test void fullExplicitSnapshotDoesNotReadEitherCurrentConfigurationProvider(){
        // 复用测试准备步骤：准备十条带一致来源、分块登记和哈希的双路候选，供引用上限与策略快照用例复用。
        prepare();
        // 把 policies 设为 Mockito 替身，独立控制完整检索策略快照提供器的返回、故障和调用次数。
        var policies=mock(RagRetrievalPolicyProvider.class);
        // 用本例的受控依赖组装 configured，测试RagKnowledgeRetrievalAdapter的实际实现。
        var configured=new RagKnowledgeRetrievalAdapter(provisioner,search,evidence,metadata,policies);
        // 断言证据决策的允许引用的证据（configured.retrieve("synthetic",null,new RagRetrievalPolicy(new AnswerCitationLimit(2),Knowled…）：数量为 2。
        assertThat(configured.retrieve("synthetic",null,new RagRetrievalPolicy(new AnswerCitationLimit(2),KnowledgeRetrievalSettings.defaults())).decision().selected()).hasSize(2);
        // 确认 policies,limits 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(policies,limits);
    }
}
