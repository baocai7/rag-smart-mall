// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.EvidencePolicy;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.HashSet;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Set;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/**
 * Applies the RAG evidence gate to an already RRF-ranked candidate window.
 * Retrieval and model calls stay outside this service.
 */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 对已按 RRF 排序的窗口应用证据门禁，先截断再按可信度筛选。
public class KnowledgeEvidenceService {

    // 至少需要一条合格知识证据。
    public static final int DEFAULT_MINIMUM_EVIDENCE = 1;
    // 默认使用 0.72 的校准相似度门槛。
    public static final double DEFAULT_MINIMUM_SCORE = 0.72d;
    // 默认只允许排名靠前的五个知识块进入证据窗口。
    public static final int DEFAULT_MAX_INJECTED_CHUNKS = 5;
    // 默认把单条证据引用限定为五百字符。
    public static final int DEFAULT_MAX_QUOTE_LENGTH = 500;

    // 验证 RRF 排序并先截取候选窗口，再应用可信度和引用长度门禁。
    public Decision evaluate(List<Candidate> rrfCandidates) {
        // 未传策略时使用默认最少证据数、分数、窗口和引用长度。
        return evaluate(rrfCandidates, DEFAULT_MINIMUM_EVIDENCE, DEFAULT_MINIMUM_SCORE,
                DEFAULT_MAX_INJECTED_CHUNKS, DEFAULT_MAX_QUOTE_LENGTH);
    }

    /**
     * The caller must provide candidates in deterministic RRF order. The RRF window is
     * truncated before score gating, so low-ranked chunks cannot displace the top five.
     */
    // 验证 RRF 排序并先截取候选窗口，再应用可信度和引用长度门禁。
    public Decision evaluate(List<Candidate> rrfCandidates, int minimumEvidence,
            double minimumScore, int maxInjectedChunks, int maxQuoteLength) {
        // 必须提供候选集合，空引用本身不能代表可靠的空检索结果。
        if (rrfCandidates == null) {
            // 调用方必须明确提供 RRF 候选列表，空列表可以表示没有检索结果。
            throw new IllegalArgumentException("RRF candidates must not be null.");
        }
        // 确认候选输入具有稳定连续排名且不存在重复分块。
        validateRrfOrder(rrfCandidates);
        // 提示词证据窗口必须在一到领域支持的最大条数之间。
        if (maxInjectedChunks < 1 || maxInjectedChunks > EvidencePolicy.MAX_SUPPORTED_EVIDENCE) {
            // 注入提示词的窗口数量限制为一至十条，避免配置绕过证据规模边界。
            throw new IllegalArgumentException("maxInjectedChunks must be between 1 and 10.");
        }
        // 按既有顺序转换先按排名截断的证据候选窗口，保留本轮输入中已校验的事实。
        List<Candidate> window = rrfCandidates.stream().limit(maxInjectedChunks).toList();
        // 记录截断窗口内每个分块的原始 RRF 排名，过滤后仍保留排序依据。
        java.util.Map<String, Integer> rrfRanks = window.stream()
                .collect(java.util.stream.Collectors.toMap(Candidate::chunkId, Candidate::rrfRank));
        // 读取是否允许注入证据的策略决策，作为本轮后续校验和返回的依据。
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                window.stream().map(Candidate::toPolicyCandidate).toList(), minimumEvidence,
                minimumScore, maxInjectedChunks, maxQuoteLength);
        // 把领域决策转换为应用返回值，同时保留选中候选与明确原因。
        return new Decision(DecisionType.valueOf(decision.type().name()), decision.selected().stream()
                .map(candidate -> fromPolicyCandidate(candidate,
                        rrfRanks.getOrDefault(candidate.chunkId(), 1))).toList(), decision.reason());
    }

    // 要求候选分块唯一且排名从一连续增长，避免不稳定输入改变证据窗口。
    private void validateRrfOrder(List<Candidate> candidates) {
        // 保存已出现分块 ID，阻止同一知识块占据多个排名。
        Set<String> chunkIds = new HashSet<>();
        // 读取下一个允许的连续 RRF 排名，作为本轮后续校验和返回的依据。
        int expectedRank = 1;
        // 逐项检查候选排名是否等于下一个预期值。
        for (Candidate candidate : candidates) {
            // 拒绝空候选、排名跳号和重复分块。
            if (candidate == null || candidate.rrfRank() != expectedRank
                    || !chunkIds.add(candidate.chunkId())) {
                // RRF 候选必须按一开始的连续排名排列且片段不重复，低排名不能越过窗口挤占证据。
                throw new IllegalArgumentException(
                        "RRF candidates must have unique, contiguous ranks starting at 1.");
            }
            // 推进下一预期排名，保证输入序号从一连续。
            expectedRank++;
        }
    }

    // 把领域证据转换回应用层候选，并保留原始 RRF 排名。
    private Candidate fromPolicyCandidate(EvidencePolicy.Candidate candidate, int rrfRank) {
        // 构建保留原 RRF 排名的应用层证据候选。
        return new Candidate(candidate.sourceId(), candidate.versionId(), candidate.chunkId(),
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                candidate.score(), candidate.activeAndVerified(), rrfRank);
    }

    // 明确区分允许回答、需要澄清和拒绝回答。
    public enum DecisionType { ALLOW, CLARIFY, REFUSED }

    // 固定证据决策类型、选中候选与原因，并保护集合不被外部修改。
    public record Decision(DecisionType type, List<Candidate> selected, String reason) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Decision {
            // 决策必须提供明确类型与非空选中集合。
            if (type == null || selected == null) {
                // 证据决策必须提供类型和所选列表，空选集以空列表表达。
                throw new IllegalArgumentException("Evidence decision is invalid.");
            }
            // 复制为不可变列表，防止返回后被外部修改已校验的快照。
            selected = List.copyOf(selected);
        }
    }

    /** Score is a calibrated cosine value in [0,1]; BM25 must not be used as a cosine score. */
    // 保留知识来源、版本、分块、原文与分数等证据事实。
    public record Candidate(String sourceId, String versionId, String chunkId,
            Integer pageFrom, Integer pageTo, String contentHash, String quote,
            double score, boolean activeAndVerified, int rrfRank) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Candidate {
            // 候选必须具有来源、版本、分块、哈希和摘录，校准分数须在零到一之间且排名为正。
            if (sourceId == null || versionId == null || chunkId == null || contentHash == null
                    || quote == null || !Double.isFinite(score) || score < 0 || score > 1
                    || rrfRank < 1) {
                // 证据候选需包含来源、版本、片段、摘要和引文，分数必须是零至一的有限值，RRF 排名为正。
                throw new IllegalArgumentException("Evidence candidate is invalid.");
            }
        }

        // 将应用层候选投影为证据策略所需的身份、引用和分数事实。
        private EvidencePolicy.Candidate toPolicyCandidate() {
            // 保留证据来源、分块、原文、分数与已验证状态的领域投影。
            return new EvidencePolicy.Candidate(sourceId, versionId, chunkId, pageFrom, pageTo,
                    contentHash, quote, score, activeAndVerified);
        }
    }
}
