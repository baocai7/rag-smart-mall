// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入RAG 证据可信度与澄清决策服务。
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
// 引入 RagKnowledgeRetrievalPort，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
// 引入当前生效来源与分块登记端口。
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
// 引入知识双路候选融合与证据门槛评估。
import com.example.smartmall.search.application.KnowledgeHybridEvidenceService;
// 引入已验证范围内的知识双路检索编排。
import com.example.smartmall.search.application.KnowledgeHybridSearchService;
// 引入 RagKnowledgeRetrievalAdapter，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.RagKnowledgeRetrievalAdapter;
// 引入知识双路命中、数量、耗时和降级原因。
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
// 引入知识来源、版本、分块、正文哈希、页码与检索路分数。
import com.example.smartmall.search.domain.KnowledgeSearchHit;
// 引入知识索引版本、向量维度和分词器契约。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入 KnowledgeSearchRetriever，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入 StandardCharsets，支持测试所需的标准库操作。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest，支持测试所需的标准库操作。
import java.security.MessageDigest;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入集合或可选值工具 Map，组织候选、查询条件和测试数据。
import java.util.Map;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验检索命中与生效知识来源、分块登记和商品绑定一致后才交给 RAG。
class RagKnowledgeRetrievalAdapterTests {

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // RAG 候选标题与版本来自当前生效 SQL 来源，并把 ES 文档键映射为数据库分块 ID。
    void carriesActiveSourceTitleAndVersionIntoRagCandidate() {
        // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
        KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
        // 把 retrieval 设为 Mockito 替身，独立控制已验证范围内的知识双路检索编排的返回、故障和调用次数。
        KnowledgeHybridSearchService retrieval = mock(KnowledgeHybridSearchService.class);
        // 把 evidence 设为 Mockito 替身，独立控制知识双路候选融合与证据门槛评估的返回、故障和调用次数。
        KnowledgeHybridEvidenceService evidence = mock(KnowledgeHybridEvidenceService.class);
        // 把 metadata 设为 Mockito 替身，独立控制当前生效来源与分块登记端口的返回、故障和调用次数。
        RagKnowledgeSourceMetadataPort metadata = mock(RagKnowledgeSourceMetadataPort.class);
        // 保存 projection：知识来源、版本、分块、正文哈希、页码与检索路分数，来自构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
        KnowledgeSearchHit projection = hit();
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        KnowledgeHybridSearchResult result = new KnowledgeHybridSearchResult(
                List.of(projection), List.of(), 1, 0, 2, 1, 3, null);
        // 保存 selected：允许引用的证据，来自构造Candidate。
        KnowledgeEvidenceService.Candidate selected = new KnowledgeEvidenceService.Candidate(
                "10", "20", "20:1", 2, 2, projection.contentHash(), projection.content(), 0.9, true, 1);
        // 预设读取部署索引契约返回 new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart")，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        // 预设执行检索返回 result，使本例进入指定业务状态。
        when(retrieval.search(any(), any(), any())).thenReturn(result);
        // 预设融合知识候选并按阈值与引用上限作证据决策返回 new KnowledgeEvidenceService.Decision( KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok")，使本例进入指定业务状态。
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        // 预设读取当前生效知识来源返回 Map.of("20", new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4))，使本例进入指定业务状态。
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",
                new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4)));
        // 预设读取当前生效分块登记与哈希页码返回 Map.of("20:1", new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", projection.contentHash(), 2, 2))，使本例进入指定业务状态。
        when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of("20:1",
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", projection.contentHash(), 2, 2)));

        // 用本例的受控依赖组装 actual，测试RagKnowledgeRetrievalAdapter的实际实现。
        RagKnowledgeRetrievalPort.RetrievalResult actual = new RagKnowledgeRetrievalAdapter(
                provisioner, retrieval, evidence, metadata).retrieve("return", null);

        // 保存 candidate：Candidate，来自读取允许引用的证据。
        RagKnowledgeRetrievalPort.Candidate candidate = actual.decision().selected().getFirst();
        // 断言当前来源标题（candidate.sourceTitle()）：等于 "Return policy"。
        assertThat(candidate.sourceTitle()).isEqualTo("Return policy");
        // 断言当前来源版本（candidate.sourceVersion()）：等于 4。
        assertThat(candidate.sourceVersion()).isEqualTo(4);
        // 断言分块正文（candidate.content()）：等于 projection.content()。
        assertThat(candidate.content()).isEqualTo(projection.content());
        // 断言知识分块 ID（candidate.chunkId()）：等于 "30"。
        assertThat(candidate.chunkId()).isEqualTo("30");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // ES 有候选但当前生效来源元数据缺失时，拒绝将其作为 RAG 证据。
    void failsClosedWhenActiveSourceMetadataIsMissing() {
        // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
        KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
        // 把 retrieval 设为 Mockito 替身，独立控制已验证范围内的知识双路检索编排的返回、故障和调用次数。
        KnowledgeHybridSearchService retrieval = mock(KnowledgeHybridSearchService.class);
        // 把 evidence 设为 Mockito 替身，独立控制知识双路候选融合与证据门槛评估的返回、故障和调用次数。
        KnowledgeHybridEvidenceService evidence = mock(KnowledgeHybridEvidenceService.class);
        // 把 metadata 设为 Mockito 替身，独立控制当前生效来源与分块登记端口的返回、故障和调用次数。
        RagKnowledgeSourceMetadataPort metadata = mock(RagKnowledgeSourceMetadataPort.class);
        // 保存 projection：知识来源、版本、分块、正文哈希、页码与检索路分数，来自构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
        KnowledgeSearchHit projection = hit();
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        KnowledgeHybridSearchResult result = new KnowledgeHybridSearchResult(
                List.of(projection), List.of(), 1, 0, 2, 1, 3, null);
        // 保存 selected：允许引用的证据，来自构造Candidate。
        KnowledgeEvidenceService.Candidate selected = new KnowledgeEvidenceService.Candidate(
                "10", "20", "20:1", 2, 2, projection.contentHash(), projection.content(), 0.9, true, 1);
        // 预设读取部署索引契约返回 new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart")，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        // 预设执行检索返回 result，使本例进入指定业务状态。
        when(retrieval.search(any(), any(), any())).thenReturn(result);
        // 预设融合知识候选并按阈值与引用上限作证据决策返回 new KnowledgeEvidenceService.Decision( KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok")，使本例进入指定业务状态。
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        // 预设读取当前生效知识来源返回 Map.of()，使本例进入指定业务状态。
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of());

        // 断言构造RagKnowledgeRetrievalAdapter会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new RagKnowledgeRetrievalAdapter(provisioner, retrieval, evidence, metadata)
                .retrieve("return", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active source metadata");
    }

    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    private KnowledgeSearchHit hit() {
        // 固定 content 的测试输入为 "Seven days return policy"，保证边界条件可重复。
        String content = "Seven days return policy";
        // 返回构造知识来源、版本、分块、正文哈希、页码与检索路分数得到的测试数据或业务结果。
        return new KnowledgeSearchHit("10", "20", "20:1", null, 2, 2, sha256(content), content,
                0.9, KnowledgeSearchRetriever.BM25);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 分块登记缺失或文档键、来源、版本、哈希、页码不符时拒绝，不猜测数据库 ID。
    void rejectsMissingOrDifferentChunkProvenanceInsteadOfGuessingDatabaseId() {
        // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
        var provisioner = mock(KnowledgeSearchIndexProvisioner.class);
        // 把 retrieval 设为 Mockito 替身，独立控制已验证范围内的知识双路检索编排的返回、故障和调用次数。
        var retrieval = mock(KnowledgeHybridSearchService.class);
        // 把 evidence 设为 Mockito 替身，独立控制知识双路候选融合与证据门槛评估的返回、故障和调用次数。
        var evidence = mock(KnowledgeHybridEvidenceService.class);
        // 把 metadata 设为 Mockito 替身，独立控制当前生效来源与分块登记端口的返回、故障和调用次数。
        var metadata = mock(RagKnowledgeSourceMetadataPort.class);
        // 保存 projection：构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
        var projection = hit();
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var result = new KnowledgeHybridSearchResult(List.of(projection), List.of(), 1, 0, 2, 1, 3, null);
        // 保存 selected：构造Candidate。
        var selected = new KnowledgeEvidenceService.Candidate("10", "20", "20:1", 2, 2,
                projection.contentHash(), projection.content(), 0.9, true, 1);
        // 预设读取部署索引契约返回 new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart")，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge", 1, 3, "ik_smart"));
        // 预设执行检索返回 result，使本例进入指定业务状态。
        when(retrieval.search(any(), any(), any())).thenReturn(result);
        // 预设融合知识候选并按阈值与引用上限作证据决策返回 new KnowledgeEvidenceService.Decision( KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok")，使本例进入指定业务状态。
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(
                KnowledgeEvidenceService.DecisionType.ALLOW, List.of(selected), "ok"));
        // 预设读取当前生效知识来源返回 Map.of("20", new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4))，使本例进入指定业务状态。
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",
                new RagKnowledgeSourceMetadataPort.SourceMetadata("10", "20", "Return policy", 4)));
        // 用本例的受控依赖组装 adapter，测试RagKnowledgeRetrievalAdapter的实际实现。
        var adapter = new RagKnowledgeRetrievalAdapter(provisioner, retrieval, evidence, metadata);
        // 预设读取当前生效分块登记与哈希页码返回 Map.of()，使本例进入指定业务状态。
        when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of());
        // 断言取得经来源登记核验的 RAG 证据会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> adapter.retrieve("return", null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active chunk registration");
        // 遍历 var chunk : List.of( new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "other", "10", "20", projection.contentHash(), 2, 2), new RagKnowledge…，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for (var chunk : List.of(
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "other", "10", "20", projection.contentHash(), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "11", "20", projection.contentHash(), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "21", projection.contentHash(), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", "0".repeat(64), 2, 2),
                new RagKnowledgeSourceMetadataPort.ChunkMetadata(30, "20:1", "10", "20", projection.contentHash(), 3, 3))) {
            // 预设读取当前生效分块登记与哈希页码返回 Map.of("20:1", chunk)，使本例进入指定业务状态。
            when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of("20:1", chunk));
            // 断言取得经来源登记核验的 RAG 证据会抛出异常 IllegalArgumentException。
            assertThatThrownBy(() -> adapter.retrieve("return", null)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("active chunk registration");
        }
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // ES 商品绑定必须与当前 SQL 来源一致，只有精确一致时才接受候选。
    void rejectsEsProductBindingThatDiffersFromActiveMysqlSource() {
        // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
        var provisioner=mock(KnowledgeSearchIndexProvisioner.class);
        // 把 retrieval 设为 Mockito 替身，独立控制已验证范围内的知识双路检索编排的返回、故障和调用次数。
        var retrieval=mock(KnowledgeHybridSearchService.class);
        // 把 evidence 设为 Mockito 替身，独立控制知识双路候选融合与证据门槛评估的返回、故障和调用次数。
        var evidence=mock(KnowledgeHybridEvidenceService.class);
        // 把 metadata 设为 Mockito 替身，独立控制当前生效来源与分块登记端口的返回、故障和调用次数。
        var metadata=mock(RagKnowledgeSourceMetadataPort.class);
        // 保存 original：构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
        var original=hit();
        // 构造 projection：知识来源、版本、分块、正文哈希、页码与检索路分数，数据由本用例固定。
        var projection=new KnowledgeSearchHit("10","20","20:1","9",2,2,original.contentHash(),original.content(),.9,KnowledgeSearchRetriever.BM25);
        // 构造 result：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var result=new KnowledgeHybridSearchResult(List.of(projection),List.of(),1,0,1,1,2,null);
        // 预设读取部署索引契约返回 new KnowledgeSearchIndexContract("knowledge",1,3,"ik_smart")，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(new KnowledgeSearchIndexContract("knowledge",1,3,"ik_smart"));
        // 预设执行检索返回 result，使本例进入指定业务状态。
        when(retrieval.search(any(),any(),any())).thenReturn(result);
        // 预设融合知识候选并按阈值与引用上限作证据决策返回 new KnowledgeEvidenceService.Decision(KnowledgeEvidenceService.DecisionType.ALLOW, List.of(new KnowledgeEvidenceService.Candidate("10","20","20:1",2,…，使本例进入指定业务状态。
        when(evidence.evaluate(result,5,0.72)).thenReturn(new KnowledgeEvidenceService.Decision(KnowledgeEvidenceService.DecisionType.ALLOW,
                List.of(new KnowledgeEvidenceService.Candidate("10","20","20:1",2,2,projection.contentHash(),projection.content(),.9,true,1)),"ok"));
        // 预设读取当前生效分块登记与哈希页码返回 Map.of("20:1",new RagKnowledgeSourceMetadataPort.ChunkMetadata(30,"20:1","10","20",projection.contentHash(),2,2))，使本例进入指定业务状态。
        when(metadata.findActiveChunksByDocumentIds(List.of("20:1"))).thenReturn(Map.of("20:1",new RagKnowledgeSourceMetadataPort.ChunkMetadata(30,"20:1","10","20",projection.contentHash(),2,2)));
        // 用本例的受控依赖组装 adapter，测试RagKnowledgeRetrievalAdapter的实际实现。
        var adapter=new RagKnowledgeRetrievalAdapter(provisioner,retrieval,evidence,metadata);
        // 遍历 var source:List.of(new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1),new RagKnowledgeSourceMetadataPort.SourceMetadata("10…，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(var source:List.of(new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1),new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1,"8"))){
            // 预设读取当前生效知识来源返回 Map.of("20",source)，使本例进入指定业务状态。
            when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",source));
            // 断言取得经来源登记核验的 RAG 证据会抛出异常 IllegalArgumentException。
            assertThatThrownBy(()->adapter.retrieve("synthetic","9")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("product binding");
        }
        // 预设读取当前生效知识来源返回 Map.of("20",new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1,"9"))，使本例进入指定业务状态。
        when(metadata.findActiveByVersionIds(List.of("20"))).thenReturn(Map.of("20",new RagKnowledgeSourceMetadataPort.SourceMetadata("10","20","Source",1,"9")));
        // 断言证据决策的允许引用的证据的商品标识（adapter.retrieve("synthetic","9").decision().selected().getFirst().productId()）：等于 "9"。
        assertThat(adapter.retrieve("synthetic","9").decision().selected().getFirst().productId()).isEqualTo("9");
    }

    // 按 UTF-8 正文计算 SHA-256 十六进制哈希，构造可核验分块证据。
    private String sha256(String content) {
        // 在受控资源/异常边界内运行测试，确保 ES 客户端或线程池即使断言失败也能释放。
        try {
            // 返回调用 java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256") .digest(content.g…得到的测试数据或业务结果。
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        }
        // 捕获测试故意触发的中断或算法异常，按本例要求继续传播或转成断言失败。
        catch (java.security.NoSuchAlgorithmException exception) {
            // 抛出本用例故意设置的异常；若执行到这里，后续断言将核对它被正确中止或映射。
            throw new AssertionError(exception);
        }
    }
}
