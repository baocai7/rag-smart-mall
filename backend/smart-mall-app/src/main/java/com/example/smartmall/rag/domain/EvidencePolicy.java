package com.example.smartmall.rag.domain;

// 引入 ArrayList，提供时间、集合、数值或传输等基础类型。
import java.util.ArrayList;
// 引入 Comparator，提供时间、集合、数值或传输等基础类型。
import java.util.Comparator;
// 引入 HashSet，提供时间、集合、数值或传输等基础类型。
import java.util.HashSet;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Set，提供时间、集合、数值或传输等基础类型。
import java.util.Set;

/** Pure RAG evidence gate; generation is allowed only after this policy passes. */
// RAG 生成前的纯证据门槛：只选已验证、可定位且达分的片段；不足时澄清或拒绝。
public final class EvidencePolicy {

    // 默认最低相关性分数为 0.70，低分证据不会进入提示词。
    public static final double DEFAULT_MIN_SCORE = 0.70d;
    // 默认最多注入八个片段，限制上下文规模。
    public static final int DEFAULT_MAX_INJECTED_CHUNKS = 8;
    // 策略最多支持十条证据，参数与候选输出都受此边界约束。
    public static final int MAX_SUPPORTED_EVIDENCE = 10;
    // 默认每条引文最多 500 字符，限制原文暴露及提示词长度。
    public static final int DEFAULT_MAX_QUOTE_LENGTH = 500;

    // 工具策略只暴露静态方法，无需创建实例。
    private EvidencePolicy() {
    }

    // 输入候选和门槛配置，返回可生成、需澄清或拒绝的证据决策。
    public static Decision evaluate(List<Candidate> candidates, int minimumEvidence,
            double minimumScore, int maxInjectedChunks, int maxQuoteLength) {
        // 先验证策略参数，避免非法门槛使证据筛选失效。
        validateParameters(minimumEvidence, minimumScore, maxInjectedChunks, maxQuoteLength);
        // 候选列表必须明确提供；空列表可表示没有检索结果。
        if (candidates == null) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("candidates must not be null.");
        }
        // 从原候选中按已验证、分数和可定位性筛选有效证据。
        List<Candidate> eligible = candidates.stream()
                // 只接受当前有效且已验证的知识版本。
                .filter(Candidate::activeAndVerified)
                // 淘汰低于配置分数的弱相关片段。
                .filter(candidate -> candidate.score() >= minimumScore)
                // 证据必须能通过页码或片段标识定位回来源。
                .filter(Candidate::locatable)
                // 按相关性从高到低排列，再用片段 ID 打破同分，保持选择结果稳定。
                .sorted(Comparator.comparingDouble(Candidate::score).reversed()
                        .thenComparing(Candidate::chunkId))
                // 只保留允许注入提示词的最大片段数。
                .limit(maxInjectedChunks)
                .toList();
        // 通过门槛的证据达到最小条数才允许生成。
        if (eligible.size() >= minimumEvidence) {
            // 返回允许生成的证据，并在输出前截短每条引文。
            return new Decision(DecisionType.ALLOW, eligible.stream()
                    .map(candidate -> candidate.withQuoteLimit(maxQuoteLength)).toList(), null);
        }
        // 区分完全无有效来源与存在来源但质量不足两种情况。
        boolean hadCandidate = candidates.stream().anyMatch(Candidate::activeAndVerified);
        // 有已验证候选但未达门槛时要求澄清；完全没有时拒绝生成。
        return new Decision(hadCandidate ? DecisionType.CLARIFY : DecisionType.REFUSED,
                List.of(), hadCandidate ? "Evidence does not meet the configured threshold."
                        : "No verified active evidence is available.");
    }

    // 验证最少证据数、分数范围、注入上限和引文长度。
    private static void validateParameters(int minimumEvidence, double minimumScore,
            int maxInjectedChunks, int maxQuoteLength) {
        // 所有数量和分数都需在支持范围内，引文最多两千字符。
        if (minimumEvidence < 1 || minimumEvidence > MAX_SUPPORTED_EVIDENCE || !Double.isFinite(minimumScore)
                || minimumScore < 0 || minimumScore > 1 || maxInjectedChunks < 1
                || maxInjectedChunks > MAX_SUPPORTED_EVIDENCE || maxQuoteLength < 1 || maxQuoteLength > 2_000) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("Evidence policy parameters are outside the allowed range.");
        }
    }

    // 三种决策分别表示允许生成、请求澄清与证据不足拒绝。
    public enum DecisionType { ALLOW, CLARIFY, REFUSED }

    // 策略结果携带决策类型、所选证据及失败原因。
    // 字段 type：动作或事件的受控类型。
    // 字段 reason：受控业务原因代码。
    public record Decision(DecisionType type, List<Candidate> selected, String reason) {
        // 固定决策中的证据列表，避免评估后被外部修改。
        public Decision {
            // 将已选证据复制为不可变集合。
            selected = List.copyOf(selected);
        }
    }

    // 候选包含来源、版本、片段、页码、内容摘要、引文、分数及验证标记。
    // 字段 sourceId：知识来源标识。
    // 字段 versionId：来源版本或提示词版本标识。
    // 字段 chunkId：知识片段 ID，可回溯检索命中位置。
    public record Candidate(String sourceId, String versionId, String chunkId,
            // 内容摘要，用于追踪正文版本；支撑回答的来源原文摘录。
            Integer pageFrom, Integer pageTo, String contentHash, String quote,
            // 命中相关性评分。
            double score, boolean activeAndVerified) {

        // 在进入证据筛选前验证候选自身的数据完整性。
        public Candidate {
            // 要求定位 ID、64 位十六进制摘要、非空引文与合法分数；页码需成对且有序。
            if (sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || chunkId == null || chunkId.isBlank() || contentHash == null
                    || !contentHash.matches("[0-9a-fA-F]{64}") || quote == null
                    || quote.isBlank() || !Double.isFinite(score) || score < 0 || score > 1
                    || (pageFrom == null) != (pageTo == null)
                    || (pageFrom != null && (pageFrom < 1 || pageTo < pageFrom))) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("Evidence candidate is invalid.");
            }
            // 内容摘要统一成小写，避免相同摘要因大小写不同而比较失败。
            contentHash = contentHash.toLowerCase(java.util.Locale.ROOT);
            // 去掉引文两端空白，保留原文内部信息。
            quote = quote.strip();
        }

        // 判断证据是否具有能回溯来源的定位信息。
        public boolean locatable() {
            // 一对页码或非空片段 ID 均可作为定位依据。
            return (pageFrom != null && pageTo != null) || !chunkId.isBlank();
        }

        // 按最大引文长度生成新的候选，不修改已构建对象。
        Candidate withQuoteLimit(int maxQuoteLength) {
            // 引文超长时截取前缀，并清理截断位置末尾空白。
            String bounded = quote.length() <= maxQuoteLength
                    ? quote : quote.substring(0, maxQuoteLength).stripTrailing();
            // 保留原候选身份、评分与验证状态，仅替换受限引文。
            return new Candidate(sourceId, versionId, chunkId, pageFrom, pageTo, contentHash,
                    bounded, score, activeAndVerified);
        }
    }
}
