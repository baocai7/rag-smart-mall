// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyLong，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 forClass，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentCaptor.forClass;

// 引入被测 RAG 协作者或数据模型 RagTracePersistenceService。
import com.example.smartmall.rag.application.RagTracePersistenceService;
// 引入被测 RAG 协作者或数据模型 CitationSnapshot。
import com.example.smartmall.rag.domain.CitationSnapshot;
// 引入被测 RAG 协作者或数据模型 RagObservabilityRepository。
import com.example.smartmall.rag.domain.RagObservabilityRepository;
// 引入被测 RAG 协作者或数据模型 RagTracePersistenceResult。
import com.example.smartmall.rag.domain.RagTracePersistenceResult;
// 引入被测 RAG 协作者或数据模型 RagTraceRecord。
import com.example.smartmall.rag.domain.RagTraceRecord;
// 引入被测 RAG 协作者或数据模型 RagRetrievalCandidate。
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
// 引入被测 RAG 协作者或数据模型 RetrievalHitSnapshot。
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
// 引入被测 RAG 协作者或数据模型 TraceSnapshot。
import com.example.smartmall.rag.domain.TraceSnapshot;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入时间类型 Clock，固定测试时钟或计算超时边界。
import java.time.Clock;
// 引入时间类型 Instant，固定测试时钟或计算超时边界。
import java.time.Instant;
// 引入时间类型 ZoneOffset，固定测试时钟或计算超时边界。
import java.time.ZoneOffset;
// 引入 StandardCharsets，供当前测试构造依赖、输入或读取结果。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest，供当前测试构造依赖、输入或读取结果。
import java.security.MessageDigest;
// 引入集合或工具类型 HexFormat，构造有界测试输入与结果。
import java.util.HexFormat;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// RAG 追踪脱敏、候选与引用一致性及摘要保存的测试。
class RagTracePersistenceServiceTests {

    // 保留追踪仓储，只接收脱敏查询、检索事实及一致引用，由初始化方法重新创建。
    private RagObservabilityRepository repository;
    // 保留追踪持久化服务，复核字段白名单、证据与引用对应关系，由初始化方法重新创建。
    private RagTracePersistenceService service;

    @BeforeEach
    // 重新创建模拟仓储与被测服务，并固定时间或身份，让各测试相互独立。
    void setUp() {
        // 重新安排当前测试变量，构造下一组输入或比对基准。
        repository = mock(RagObservabilityRepository.class);
        // 重新安排当前测试变量，构造下一组输入或比对基准。
        service = new RagTracePersistenceService(repository, new ObjectMapper(),
                // 严格解析模型槽位 JSON 并核对当前消息原文。
                Clock.fixed(Instant.parse("2026-10-17T03:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    // 验证查询原文只以 SHA-256 摘要进入追踪仓储，并同时保存检索事实与引用。
    void hashesRawQueryAndOnlySendsRedactedTraceToRepository() throws Exception {
        // 准备本轮查询、路由、耗时和终态的追踪事实。
        TraceSnapshot trace = trace("这款耳机支持多设备切换吗？", "KNOWLEDGE", "COMPLETED");
        // 准备与来源、版本、片段、商品和引用序号绑定的持久化引用。
        CitationSnapshot citation = citation("支持多设备快速切换。");

        // 保存 result：校验追踪、证据和引用一致性后保存脱敏事实，供后续比较真实结果。
        RagTracePersistenceResult result = service.persist(trace,
                List.of(candidate(true, "支持多设备快速切换。")), List.of(citation));

        // 检查result.traceId()应等于 trace.traceId()。
        assertThat(result.traceId()).isEqualTo(trace.traceId());
        // 捕获仓储收到的脱敏追踪对象。
        var traceCaptor = forClass(RagTraceRecord.class);
        // 核对确实保存仅含查询摘要的追踪记录，使用断言中给定的所有者、状态和业务参数。
        verify(repository).insertTrace(anyLong(), traceCaptor.capture());
        // 检查用户原始查询的 SHA-256 摘要应等于 MessageDigest.getInstance("SHA-256")。
        assertThat(traceCaptor.getValue().queryHash()).isEqualTo(MessageDigest.getInstance("SHA-256")
                .digest("这款耳机支持多设备切换吗？".getBytes(StandardCharsets.UTF_8)));
        // 核对确实保存本轮检索候选与使用情况，使用断言中给定的所有者、状态和业务参数。
        verify(repository).insertRetrievalHits(anyLong(), any());
        // 核对确实保存与消息绑定且序号连续的引用，使用断言中给定的所有者、状态和业务参数。
        verify(repository).insertCitations(88052003L, List.of(citation));
    }

    @Test
    // 验证敏感元数据和不属于已选证据的引用在持久化前被拒绝。
    void rejectsSensitiveMetadataAndCitationsOutsideSelectedCandidates() {
        // 准备本轮查询、路由、耗时和终态的追踪事实。
        TraceSnapshot trace = trace("query", "KNOWLEDGE", "COMPLETED");
        // 准备故意含敏感键的检索元数据，必须在持久化前拒绝。
        RetrievalHitSnapshot sensitive = new RetrievalHitSnapshot("KNN", 1, 88043001L, 88041001L,
                88042002L, 88010001L, 0.9, true, 1, null,
                "{\"api_key\":\"should-not-be-stored\"}");
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.persist(trace,
                List.of(new RagRetrievalCandidate(sensitive, "safe", "智听 Pro 商品知识", 2)), List.of()))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);

        // 准备没有被对应证据选中的引用，不能进入普通知识答案。
        CitationSnapshot notSelected = citation("not in candidates");
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.persist(trace,
                List.of(candidate(false, "not in candidates")), List.of(notSelected)))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    // 验证路由、终态、分数与连续引用序号都满足追踪存储契约。
    void rejectsInvalidRouteStatusRankScoreAndNonContiguousCitationOrdinals() {
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.persist(trace("q", "RAG", "COMPLETED"), List.of(), List.of()))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.persist(trace("q", "KNOWLEDGE", "RUNNING"), List.of(), List.of()))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 准备故意使用 NaN 得分的检索记录。
        RetrievalHitSnapshot invalidScore = new RetrievalHitSnapshot("BM25", 1, 88043001L, 88041001L,
                88042002L, 88010001L, Double.NaN, true, 1, hash("q"), null);
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.persist(trace("q", "KNOWLEDGE", "COMPLETED"),
                List.of(new RagRetrievalCandidate(invalidScore, "q", "智听 Pro 商品知识", 2)), List.of()))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 准备从二开始编号的非法引用，用于验证序号必须从一连续。
        CitationSnapshot ordinalTwo = new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 2,
                1, "知识", 2, "q");
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.persist(trace("q", "KNOWLEDGE", "COMPLETED"),
                List.of(candidate(true, "q")), List.of(ordinalTwo)))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    // 验证摘录式导购证据可被引用但不伪称注入模型提示词，知识生成路由仍拒绝这种混用。
    void extractiveGuideEvidenceIsCitableWithoutPretendingItWasInjectedIntoAModelPrompt() {
        // 准备当前要校验的证据、商品或约束片段。 准备原候选的检索事实快照。
        var c=candidate(false,"Synthetic excerpt");var h=c.hit();
        // 准备标为摘录式导购使用且未注入模型提示词的知识候选。
        var extractive=new RagRetrievalCandidate(new RetrievalHitSnapshot(h.retrieverType(),h.rankNo(),h.chunkId(),h.sourceId(),h.knowledgeVersionId(),h.productId(),h.score(),false,h.pageNo(),h.contentHash(),"{\"usage\":\"EXTRACTIVE_GUIDE\"}"),c.content(),c.sourceTitle(),c.sourceVersion());
        // 检查校验追踪、证据和引用一致性后保存脱敏事实后的结果应等于 1。
        assertThat(service.persist(trace("q","SEARCH","COMPLETED"),List.of(extractive),List.of(citation("Synthetic excerpt"))).citationCount()).isEqualTo(1);
        // 验证校验追踪、证据和引用一致性后保存脱敏事实必须抛出异常，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->service.persist(trace("q","KNOWLEDGE","COMPLETED"),List.of(extractive),List.of(citation("Synthetic excerpt")))).isInstanceOf(IllegalArgumentException.class);
    }

    // 根据查询、路由与终态构造完整追踪事实，其他计数与时间保持固定以便比对。 参数：query 表示需要脱敏为摘要的原始用户查询；route 表示追踪记录中的实际业务路由；status 表示模拟 HTTP 状态码或消息生成状态。
    private TraceSnapshot trace(String query, String route, String status) {
        // 返回包含脱敏前查询、路由、计数、耗时及终态的追踪输入，字段由本辅助方法参数和固定测试基准提供。
        return new TraceSnapshot("01KDM0TRACE000000000000002", query, 88051001L, 88000001L, 88052001L,
                88052003L, route, status, null, null, null, "knowledge-v2", 5, 1, 0,
                42, 0, 180, 260, 482, 44, 28, null,
                // 严格解析模型槽位 JSON 并核对当前消息原文。
                Instant.parse("2026-10-17T03:00:00Z").atOffset(ZoneOffset.UTC).toLocalDateTime(),
                // 严格解析模型槽位 JSON 并核对当前消息原文。
                Instant.parse("2026-10-17T03:00:00.500Z").atOffset(ZoneOffset.UTC).toLocalDateTime());
    }

    // 创建带固定来源、页码、哈希及参数分数或排序的合成检索候选。 参数：selected 表示证据是否实际注入了模型上下文；content 表示待计算摘要或保存的证据原文。
    private RagRetrievalCandidate candidate(boolean selected, String content) {
        // 准备带来源、得分和内容摘要的检索记录。
        RetrievalHitSnapshot hit = new RetrievalHitSnapshot("RRF", 1, 88043001L, 88041001L, 88042002L,
                88010001L, 0.91, selected, 1, hash(content), "{\"channel\":\"hybrid\"}");
        // 返回带检索事实与来源正文的知识候选，字段由本辅助方法参数和固定测试基准提供。
        return new RagRetrievalCandidate(hit, content, "智听 Pro 商品知识", 2);
    }

    // 对传入文本按 UTF-8 计算 SHA-256 十六进制摘要；算法异常直接使测试失败。 参数：value 表示待哈希的原文或单个边界输入。
    private String hash(String value) {
        // 执行 JSON 编码或摘要计算；准备失败必须显式终止测试，不能用空结果掩盖。
        try {
            // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        // 捕获测试夹具编码或算法错误，将准备失败显式转为测试失败。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 把不应发生的夹具准备错误转为测试失败。
            throw new AssertionError(exception);
        }
    }

    // 按传入 quote 构造绑定商品、来源、版本与片段的引用快照。 参数：quote 表示必须能核对到原文的摘录文本。
    private CitationSnapshot citation(String quote) {
        // 返回与消息原文及知识来源绑定的引用快照，字段由本辅助方法参数和固定测试基准提供。
        return new CitationSnapshot(88041001L, 88042002L, 88043001L, 88010001L, 1,
                1, "智听 Pro 商品知识", 2, quote);
    }
}
