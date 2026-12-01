// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 为数据库记录生成分布式唯一主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.CitationSnapshot;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagObservabilityRepository;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagRetrievalCandidate;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagTraceRecord;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagTracePersistenceResult;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.TraceSnapshot;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.ObjectMapper;
// 固定摘要输入编码，保证跨环境哈希一致。
import java.nio.charset.StandardCharsets;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.MessageDigest;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.NoSuchAlgorithmException;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Clock;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.LocalDateTime;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.ZoneOffset;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.HashSet;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Locale;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Set;
// 使用受限正则表达式识别字段格式或语义风险。
import java.util.regex.Pattern;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Validates and atomically persists redacted RAG observability facts. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 校验证据、引用和脱敏追踪事实，再以事务写入追踪及其关联记录。
public class RagTracePersistenceService {

    // 允许写入追踪的业务路由白名单。
    private static final Set<String> ROUTES = Set.of("KNOWLEDGE", "SEARCH", "REALTIME_PRODUCT", "ORDER",
            "DELIVERY", "MIXED", "HUMAN");
    // 允许写入追踪的生命周期状态白名单。
    private static final Set<String> STATUSES = Set.of("RECEIVED", "RETRIEVING", "TOOL_CALLING", "GENERATING",
            "COMPLETED", "DEGRADED", "FAILED", "CANCELLED");
    // 允许记录的检索渠道白名单。
    private static final Set<String> RETRIEVERS = Set.of("BM25", "KNN", "RRF");
    // 追踪标识须为受首字符范围约束的大写 ULID。
    private static final Pattern ULID = Pattern.compile("[0-7][0-9A-HJKMNP-TV-Z]{25}");
    // SHA-256 哈希的十六进制表示格式。
    private static final Pattern HEX_256 = Pattern.compile("[0-9a-fA-F]{64}");
    // 识别不应进入正文和元数据的控制字符。
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}]");
    // 拦截元数据中的提示词、凭据及个人信息相关字段。
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)(prompt|api[_-]?key|secret|password|authorization|cookie|token|email|phone|mobile|address|身份证|手机号)");
    // 约束可保存元数据的最大字符数。
    private static final int MAX_METADATA_LENGTH = 4_000;
    // 限定单个持久化资料摘录的最大长度。
    private static final int MAX_QUOTE_LENGTH = 500;
    // 计数与序号的数据库支持上限。
    private static final int MAX_COUNT = 65_535;

    // 保存当前模块持久化端口。
    private final RagObservabilityRepository repository;
    // 保存JSON 编解码器。
    private final ObjectMapper objectMapper;
    // 保存可注入的时钟。
    private final Clock clock;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagTracePersistenceService(RagObservabilityRepository repository, ObjectMapper objectMapper,
            Clock clock) {
        // 装配当前模块持久化端口。
        this.repository = repository;
        // 装配JSON 编解码器。
        this.objectMapper = objectMapper;
        // 装配可注入的时钟。
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 校验全部追踪、命中、候选和引用事实后，在事务内写入关联记录。
    public RagTracePersistenceResult persist(TraceSnapshot trace, List<RagRetrievalCandidate> candidates,
            List<CitationSnapshot> citations) {
        // 必须提供追踪事实，不能只写没有主记录的命中或引用。
        if (trace == null) {
            // 追踪对象不可缺失，否则无法建立请求、命中和引用之间的关联。
            throw invalid("trace is required");
        }
        // 复制为不可变列表，防止返回后被外部修改已校验的快照。
        List<RagRetrievalCandidate> normalizedCandidates = candidates == null ? List.of() : List.copyOf(candidates);
        // 按既有顺序转换从候选提取的检索命中快照，保留本轮输入中已校验的事实。
        List<RetrievalHitSnapshot> normalizedHits = normalizedCandidates.stream()
                .map(RagRetrievalCandidate::hit).toList();
        // 复制为不可变列表，防止返回后被外部修改已校验的快照。
        List<CitationSnapshot> normalizedCitations = citations == null ? List.of() : List.copyOf(citations);
        // 读取追踪创建时间，作为本轮后续校验和返回的依据。
        LocalDateTime createdAt = trace.createdAt() == null
                ? LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC) : trace.createdAt();
        // 读取已补齐创建时间的追踪快照，作为本轮后续校验和返回的依据。
        TraceSnapshot normalizedTrace = withCreatedAt(trace, createdAt);
        // 先验证追踪身份、枚举、计数、耗时及时间关系。
        validateTrace(normalizedTrace);
        // 验证候选命中排名、身份、分数及哈希等统计事实。
        validateHits(normalizedHits);
        // 验证实际候选正文与其哈希、标题和版本匹配。
        validateCandidates(normalizedCandidates);
        // 验证连续引用序号和原文来源，禁止引用本轮候选以外内容。
        validateCitations(normalizedTrace, normalizedCandidates, normalizedCitations);

        // 读取新生成的追踪数据库主键，作为本轮后续校验和返回的依据。
        long tracePk = IdWorker.getId();
        // 以查询哈希保存脱敏追踪主记录。
        repository.insertTrace(tracePk, toPersistedRecord(normalizedTrace, sha256(trace.queryText().strip())));
        // 将本次检索命中以追踪主键关联保存。
        repository.insertRetrievalHits(tracePk, normalizedHits);
        // 仅存在实际引用时才写消息引用表。
        if (!normalizedCitations.isEmpty()) {
            // 把已验证引用绑定到当前助手消息。
            repository.insertCitations(trace.assistantMessageId(), normalizedCitations);
        }
        // 返回追踪外部 ID、数据库主键及实际写入的命中和引用数量。
        return new RagTracePersistenceResult(trace.traceId(), tracePk, normalizedHits.size(), normalizedCitations.size());
    }

    // 检查追踪号、路由、状态、关联 ID、计数、耗时和时间先后关系。
    private void validateTrace(TraceSnapshot trace) {
        // 校验追踪标识的 ULID 格式。
        requireUlid(trace.traceId(), "traceId");
        // 查询原文必须非空且在允许长度内，落库时另行转换为哈希。
        if (trace.queryText() == null || trace.queryText().isBlank() || trace.queryText().strip().length() > 100_000) {
            // 查询必须非空且去空白后最多十万字符，随后才允许计算摘要而不保存原文。
            throw invalid("queryText must contain 1 to 100000 characters");
        }
        // 验证该文本属于业务许可集合。
        requireSet(trace.route(), ROUTES, "route");
        // 验证该文本属于业务许可集合。
        requireSet(trace.status(), STATUSES, "status");
        // 校验所有已提供的关联身份均为正数。
        requirePositiveIds(trace.sessionId(), trace.userId(), trace.userMessageId(), trace.assistantMessageId(),
                trace.chatModelProfileId(), trace.embeddingModelProfileId(), trace.promptVersionId());
        // 校验计数字段在允许范围内。
        requireCount(trace.retrievalTopK(), "retrievalTopK");
        // 校验计数字段在允许范围内。
        requireCount(trace.evidenceCount(), "evidenceCount");
        // 校验计数字段在允许范围内。
        requireCount(trace.toolCount(), "toolCount");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.retrievalMs(), "retrievalMs");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.toolMs(), "toolMs");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.firstTokenMs(), "firstTokenMs");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.generationMs(), "generationMs");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.totalMs(), "totalMs");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.inputTokens(), "inputTokens");
        // 校验耗时或 token 统计非负。
        requireDuration(trace.outputTokens(), "outputTokens");
        // 校验可选短文本不为空白、不超长且不含控制字符。
        requireShortText(trace.indexVersion(), 64, "indexVersion");
        // 校验可选短文本不为空白、不超长且不含控制字符。
        requireShortText(trace.errorCode(), 64, "errorCode");
        // 完成时刻不能早于创建时刻。
        if (trace.completedAt() != null && trace.createdAt() != null
                && trace.completedAt().isBefore(trace.createdAt())) {
            // 完成时间不能早于创建时间，避免持久化不可能的时序。
            throw invalid("completedAt must not be before createdAt");
        }
        // 追踪号统一要求大写，防止大小写差异产生不同关联身份。
        if (!trace.traceId().equals(trace.traceId().toUpperCase(Locale.ROOT))) {
            // 追踪号统一要求大写 ULID，防止同一标识出现不同大小写形式。
            throw invalid("traceId must use uppercase ULID characters");
        }
    }

    // 检查检索渠道、唯一排名、身份、分数、页码、哈希与脱敏元数据。
    private void validateHits(List<RetrievalHitSnapshot> hits) {
        // 建立用于去重的按检索渠道去重的排名集合，拒绝重复或冲突输入。
        Set<String> uniqueRanks = new HashSet<>();
        // 逐条检查命中的渠道、排名和知识定位。
        for (RetrievalHitSnapshot hit : hits) {
            // 拒绝空命中，避免写入不完整关联记录。
            if (hit == null) {
                // 命中列表不得含空项，每条都必须能提供检索类型和排名。
                throw invalid("retrieval hit must not be null");
            }
            // 验证该文本属于业务许可集合。
            requireSet(hit.retrieverType(), RETRIEVERS, "retrieverType");
            // 排名必须从一开始且在同一检索渠道内不重复。
            if (hit.rankNo() < 1 || hit.rankNo() > MAX_COUNT
                    || !uniqueRanks.add(hit.retrieverType() + ":" + hit.rankNo())) {
                // 同一检索器内的排名必须为一至允许上限且不重复；此处不检查排名连续性。
                throw invalid("retrieval hit rank must be unique and start at 1");
            }
            // 校验所有已提供的关联身份均为正数。
            requirePositiveIds(hit.chunkId(), hit.sourceId(), hit.knowledgeVersionId(), hit.productId());
            // 存在分块身份时必须同时提供知识版本。
            if (hit.chunkId() != null && hit.knowledgeVersionId() == null) {
                // 片段命中必须同时标明知识版本，才能回溯当时使用的来源。
                throw invalid("a chunk candidate must include its knowledge version");
            }
            // 分数必须有限且在数据库可表示范围内。
            if (!Double.isFinite(hit.score()) || hit.score() < 0 || hit.score() > 9_999.99999999d) {
                // 命中分数必须有限、非负且不超过允许范围，不能保存 NaN 或无穷。
                throw invalid("retrieval hit score is outside the supported range");
            }
            // 提供页码时必须为正数。
            if (hit.pageNo() != null && hit.pageNo() < 1) {
                // 来源页码存在时必须大于零，避免不可定位的负页码或零页。
                throw invalid("pageNo must be positive");
            }
            // 提供内容摘要时必须是六十四位十六进制 SHA-256。
            if (hit.contentHash() != null && !HEX_256.matcher(hit.contentHash()).matches()) {
                // 正文摘要必须是 64 位十六进制 SHA-256 表示。
                throw invalid("contentHash must be a SHA-256 hex value");
            }
            // 校验元数据是有界且不含敏感字段的 JSON 对象。
            validateMetadata(hit.metadataJson());
        }
    }

    // 验证候选正文及其标题、版本和哈希，确保快照内容没有被替换。
    private void validateCandidates(List<RagRetrievalCandidate> candidates) {
        // 逐条核对候选正文、标题版本以及内容摘要。
        for (RagRetrievalCandidate candidate : candidates) {
            // 候选必须携带有效命中快照。
            if (candidate == null || candidate.hit() == null) {
                // 请求内候选必须同时包含脱敏命中快照，不能只传入正文。
                throw invalid("retrieval candidate must include a hit");
            }
            // 候选正文必须非空、有界且不含控制字符。
            if (candidate.content() == null || candidate.content().isBlank() || candidate.content().length() > 32_000
                    || CONTROL.matcher(candidate.content()).find()) {
                // 候选正文必须非空白、最多三万两千字符且无控制字符。
                throw invalid("retrieval candidate content is invalid");
            }
            // 来源标题可缺省，有值时必须通过短文本检查。
            if (candidate.sourceTitle() != null) {
                // 校验可选短文本不为空白、不超长且不含控制字符。
                requireShortText(candidate.sourceTitle(), 255, "candidate sourceTitle");
            }
            // 来源版本快照必须为正整数。
            if (candidate.sourceVersion() != null && candidate.sourceVersion() < 1) {
                // 来源版本存在时必须为正整数，保证引用版本语义有效。
                throw invalid("candidate sourceVersion must be positive");
            }
            // 有分块身份的候选必须同时提供内容哈希。
            if (candidate.hit().chunkId() != null && candidate.hit().contentHash() == null) {
                // 带片段 ID 的候选必须有正文摘要，后续据此核对检索正文没有被替换。
                throw invalid("a chunk candidate must include its content hash");
            }
            // 重新计算正文哈希并比较，阻止来源身份与被替换正文混用。
            if (candidate.hit().contentHash() != null
                    && !candidate.hit().contentHash().equalsIgnoreCase(sha256Hex(candidate.content()))) {
                // 候选正文重算的 SHA-256 必须与命中摘要一致，防止来源内容错配。
                throw invalid("retrieval candidate content hash does not match");
            }
        }
    }

    // 验证引用序号连续、定位字段有效，并要求引用确实对应本轮证据。
    private void validateCitations(TraceSnapshot trace, List<RagRetrievalCandidate> candidates,
            List<CitationSnapshot> citations) {
        // 引用必须绑定助手消息，不能写入孤立引用。
        if (!citations.isEmpty() && trace.assistantMessageId() == null) {
            // 存在引用时必须有助手消息数据库 ID，才能把引用绑定到具体回答。
            throw invalid("citations require assistantMessageId");
        }
        // 建立用于去重的已出现引用序号的去重集合，拒绝重复或冲突输入。
        Set<Integer> ordinals = new HashSet<>();
        // 逐条核对引用的身份、连续序号、原文与候选关系。
        for (CitationSnapshot citation : citations) {
            // 引用对象不可为空，序号须为正且不能重复。
            if (citation == null || citation.ordinal() < 1 || !ordinals.add(citation.ordinal())) {
                // 每条引用必须存在、序号为正且不重复；后面还会统一检查序号连续性。
                throw invalid("citation ordinals must be unique and start at 1");
            }
            // 校验所有已提供的关联身份均为正数。
            requirePositiveIds(citation.sourceId(), citation.knowledgeVersionId(), citation.chunkId(), citation.productId());
            // 引用必须固定来源标题，避免仅保存无法说明出处的 ID。
            if (citation.sourceTitleSnapshot() == null) {
                // 引用必须固定当时的来源标题，不能依赖未来会变化的实时来源名。
                throw invalid("sourceTitleSnapshot is required");
            }
            // 校验可选短文本不为空白、不超长且不含控制字符。
            requireShortText(citation.sourceTitleSnapshot(), 255, "sourceTitleSnapshot");
            // 引用页码存在时必须为正数。
            if (citation.pageNo() != null && citation.pageNo() < 1) {
                // 引用页码可空，提供时必须为正。
                throw invalid("citation pageNo must be positive");
            }
            // 引用来源版本存在时必须为正数。
            if (citation.sourceVersionSnapshot() != null && citation.sourceVersionSnapshot() < 1) {
                // 引用保存的来源版本号存在时必须大于零。
                throw invalid("sourceVersionSnapshot must be positive");
            }
            // 引用原文要求非空、最多五百字符且不含控制字符。
            if (citation.quoteSnapshot() == null || citation.quoteSnapshot().isBlank()
                    || citation.quoteSnapshot().strip().length() > MAX_QUOTE_LENGTH
                    || CONTROL.matcher(citation.quoteSnapshot()).find()) {
                // 引用摘录必须非空、去空白后不超过五百字符且不含控制字符。
                throw invalid("quoteSnapshot must contain 1 to 500 safe characters");
            }
            // 引用至少包含一个可追溯的来源、版本、分块或商品定位。
            if (citation.sourceId() == null && citation.knowledgeVersionId() == null
                    && citation.chunkId() == null && citation.productId() == null) {
                // 来源、知识版本、片段或商品至少有一项定位 ID，避免无法回溯的孤立引文。
                throw invalid("citation must contain a locating field");
            }
            // 只有真实匹配本轮候选的资料才可作为回答引用。
            if (!matchesCandidate(trace, citation, candidates)) {
                // 引用必须精确对应本轮可用候选的正文、标题、版本和定位字段，禁止凭空附加来源。
                throw invalid("citation is not present in the current retrieval candidates");
            }
        }
        // 按一到引用总数检查所有序号，禁止中间缺号。
        for (int ordinal = 1; ordinal <= citations.size(); ordinal++) {
            // 缺少当前预期序号即拒绝整组引用。
            if (!ordinals.contains(ordinal)) {
                // 引用序号必须恰为一至引用总数，不能缺号导致答案标注与来源列表错位。
                throw invalid("citation ordinals must be contiguous");
            }
        }
    }

    // 要求引用来自可用于本轮回答的候选，且摘录、标题、版本与定位一致。
    private boolean matchesCandidate(TraceSnapshot trace, CitationSnapshot citation, List<RagRetrievalCandidate> candidates) {
        // 同时匹配用途资格、摘录包含关系、来源标题版本和定位身份。
        return candidates.stream().anyMatch(candidate -> selectedForAnswer(trace,candidate.hit())
                && candidate.content().contains(citation.quoteSnapshot().strip())
                && java.util.Objects.equals(citation.sourceTitleSnapshot(), candidate.sourceTitle())
                && java.util.Objects.equals(citation.sourceVersionSnapshot(), candidate.sourceVersion())
                && candidateMatches(citation, candidate.hit()));
    }

    // 允许提示词选中证据，也允许有完整身份和专用标记的导购原文证据。
    private boolean selectedForAnswer(TraceSnapshot trace,RetrievalHitSnapshot hit) {
        // Extractive guide answers never inject a model prompt. Keep that fact separate from citation eligibility.
        // 导购使用原文摘录而非模型提示词，其专用证据标记同样可获得引用资格。
        return hit.selectedForPrompt() || ("SEARCH".equals(trace.route()) && hit.productId()!=null && hit.sourceId()!=null
                && hit.knowledgeVersionId()!=null && hit.chunkId()!=null && "{\"usage\":\"EXTRACTIVE_GUIDE\"}".equals(hit.metadataJson()));
    }

    // 逐个比较引用中存在的分块、来源、版本、商品和页码定位。
    private boolean candidateMatches(CitationSnapshot citation, RetrievalHitSnapshot hit) {
        // 对引用中非空定位逐项相等比较，省略字段不额外扩大证据资格。
        return (citation.chunkId() == null || citation.chunkId().equals(hit.chunkId()))
                && (citation.sourceId() == null || citation.sourceId().equals(hit.sourceId()))
                && (citation.knowledgeVersionId() == null
                        || citation.knowledgeVersionId().equals(hit.knowledgeVersionId()))
                && (citation.productId() == null || citation.productId().equals(hit.productId()))
                && (citation.pageNo() == null || citation.pageNo().equals(hit.pageNo()));
    }

    // 只允许有界 JSON 对象，拦截控制字符与可能泄露原文或身份的敏感键。
    private void validateMetadata(String metadataJson) {
        // 没有元数据时无需解析，直接保留缺省。
        if (metadataJson == null || metadataJson.isBlank()) {
            // 该分支已完成本轮处理，立即返回以免继续执行后续路径。
            return;
        }
        // 拒绝超长、含控制字符或疑似凭据及个人信息的元数据。
        if (metadataJson.strip().length() > MAX_METADATA_LENGTH || CONTROL.matcher(metadataJson).find()
                || SENSITIVE.matcher(metadataJson).find()) {
            // 元数据超长、含控制字符或敏感字段名时拒绝，避免追踪记录保存原始隐私或凭据。
            throw invalid("metadataJson contains raw or sensitive fields");
        }
        try {
            // 解析 JSON 结构，并由后续字段检查拒绝不符合契约的内容。
            JsonNode node = objectMapper.readTree(metadataJson);
            // 元数据只能是 JSON 对象，不能是空值或数组。
            if (node == null || !node.isObject()) {
                // 元数据根节点必须为 JSON 对象，数组、标量或空根均不满足存储契约。
                throw invalid("metadataJson must be a JSON object");
            }
        // 将无效结构或参数视为不可靠输出，停止继续使用该结果。
        } catch (IllegalArgumentException exception) {
            // 保留原始业务或取消异常，交给上层统一响应与资源清理。
            throw exception;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (Exception exception) {
            // 无法解析的元数据不能写入 JSON 列，统一转为输入契约错误。
            throw invalid("metadataJson must be valid JSON");
        }
    }

    // 保留追踪的其他事实，仅补齐确定的创建时间。
    private TraceSnapshot withCreatedAt(TraceSnapshot trace, LocalDateTime createdAt) {
        // 构造与当前消息、归属、模板和阶段耗时关联的追踪快照。
        return new TraceSnapshot(trace.traceId(), trace.queryText(), trace.sessionId(), trace.userId(),
                trace.userMessageId(), trace.assistantMessageId(), trace.route(), trace.status(),
                trace.chatModelProfileId(), trace.embeddingModelProfileId(), trace.promptVersionId(),
                trace.indexVersion(), trace.retrievalTopK(), trace.evidenceCount(), trace.toolCount(),
                trace.retrievalMs(), trace.toolMs(), trace.firstTokenMs(), trace.generationMs(), trace.totalMs(),
                trace.inputTokens(), trace.outputTokens(), trace.errorCode(), createdAt, trace.completedAt());
    }

    // 用查询哈希替换查询原文，构建可落库的脱敏追踪记录。
    private RagTraceRecord toPersistedRecord(TraceSnapshot trace, byte[] queryHash) {
        // 只保存查询摘要，保留路由、身份和耗时统计以供排障。
        return new RagTraceRecord(trace.traceId(), queryHash, trace.sessionId(), trace.userId(),
                trace.userMessageId(), trace.assistantMessageId(), trace.route(), trace.status(),
                trace.chatModelProfileId(), trace.embeddingModelProfileId(), trace.promptVersionId(),
                trace.indexVersion(), trace.retrievalTopK(), trace.evidenceCount(), trace.toolCount(),
                trace.retrievalMs(), trace.toolMs(), trace.firstTokenMs(), trace.generationMs(), trace.totalMs(),
                trace.inputTokens(), trace.outputTokens(), trace.errorCode(), trace.createdAt(), trace.completedAt());
    }

    // 使用确定字符编码计算 SHA-256 摘要，供身份、内容或追踪校验使用。
    private byte[] sha256(String value) {
        try {
            // 对确定编码计算 SHA-256，用于内容身份或幂等一致性检查。
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (NoSuchAlgorithmException exception) {
            // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
            throw new IllegalStateException("SHA-256 is required", exception);
        }
    }

    // 将 SHA-256 字节摘要编码为十六进制文本。
    private String sha256Hex(String value) {
        // 将确定编码下的 SHA-256 字节摘要转换为十六进制。
        return java.util.HexFormat.of().formatHex(sha256(value));
    }

    // 要求追踪标识符合受限 ULID 格式。
    private void requireUlid(String value, String field) {
        // 追踪号缺失或 ULID 格式不合法时拒绝。
        if (value == null || !ULID.matcher(value).matches()) {
            // 按 field 指定字段校验 ULID 格式，非法标识不能进入追踪记录。
            throw invalid(field + " must be a valid ULID");
        }
    }

    // 要求枚举文本属于该字段的许可集合。
    private void requireSet(String value, Set<String> allowed, String field) {
        // 枚举值缺失或不在该字段许可集合中时拒绝。
        if (value == null || !allowed.contains(value)) {
            // 字段值必须存在且属于传入的受控集合，禁止任意路由或状态代码。
            throw invalid(field + " is not an allowed value");
        }
    }

    // 检查所有已提供的关联 ID 均为正数。
    private void requirePositiveIds(Long... values) {
        // 逐项检查可空关联身份，空值允许保留。
        for (Long value : values) {
            // 已提供的身份必须为正数。
            if (value != null && value <= 0) {
                // 所有可空关联 ID 一旦提供就必须为正整数。
                throw invalid("IDs must be positive");
            }
        }
    }

    // 把计数字段限制在数据库可支持的非负范围。
    private void requireCount(int value, String field) {
        // 计数不能为负，也不能超过数据库支持上限。
        if (value < 0 || value > MAX_COUNT) {
            // 计数字段必须在零至 65535 范围内，避免负数或超出存储边界。
            throw invalid(field + " is outside the supported range");
        }
    }

    // 拒绝负的耗时或 token 统计。
    private void requireDuration(int value, String field) {
        // 耗时或 token 统计不能为负数。
        if (value < 0) {
            // 耗时或 Token 统计值不能为负，避免无效统计进入追踪。
            throw invalid(field + " must not be negative");
        }
    }

    // 允许字段缺省，有值时要求非空、未超长且不含控制字符。
    private void requireShortText(String value, int max, String field) {
        // 可选短文本一旦有值，就须非空、未超长且不含控制字符。
        if (value != null && (value.isBlank() || value.length() > max || CONTROL.matcher(value).find())) {
            // 可选短文本一旦提供就必须非空白、不超长度且不含控制字符。
            throw invalid(field + " is invalid");
        }
    }

    // 创建说明输入不符合当前契约的参数异常。
    private IllegalArgumentException invalid(String message) {
        // 创建带统一上下文的输入异常，保留具体违反的校验说明。
        return new IllegalArgumentException("RAG observability input is invalid: " + message);
    }
}
