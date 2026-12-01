// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.EvidencePolicy;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;
// 使用受限正则表达式识别字段格式或语义风险。
import java.util.regex.Pattern;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Builds a provider-neutral, sectioned prompt; no model or persistence side effects. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 按系统、用户、证据、工具和约束分区组装提示词，并约束输入长度与允许变量。
public class RagPromptAssembler {

    // 限制进入路由或提示词的用户消息长度。
    private static final int MAX_MESSAGE_LENGTH = 4_000;
    // 限制附加约束分区长度。
    private static final int MAX_CONSTRAINTS_LENGTH = 2_000;
    // 限制单个工具结果的载荷长度。
    private static final int MAX_TOOL_RESULT_LENGTH = 4_000;
    // 限制拼接后提示词的总字符预算。
    private static final int MAX_TOTAL_PROMPT_LENGTH = 20_000;
    // 限制数据库提示词模板正文的长度。
    private static final int MAX_TEMPLATE_LENGTH = 12_000;
    // 清除除换行、回车和制表符以外的控制字符。
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]");

    // 验证消息、证据、工具和模板，再按分区拼接受总长度约束的提示词。
    public Prompt assemble(String message, List<EvidencePolicy.Candidate> evidence,
            List<ToolResult> toolResults, String constraints) {
        // 使用内建回退模板复用完整提示词组装校验。
        return assemble(message, evidence, toolResults, constraints, RagPromptVersion.fallback());
    }

    // 验证消息、证据、工具和模板，再按分区拼接受总长度约束的提示词。
    public Prompt assemble(String message, List<EvidencePolicy.Candidate> evidence,
            List<ToolResult> toolResults, String constraints, RagPromptVersion promptVersion) {
        // 读取去除首尾空白后的用户问题，作为本轮后续校验和返回的依据。
        String normalizedMessage = bounded(message, MAX_MESSAGE_LENGTH, "message");
        // 读取受长度限制的可选约束，作为本轮后续校验和返回的依据。
        String normalizedConstraints = boundedOptional(constraints, MAX_CONSTRAINTS_LENGTH,
                "constraints");
        // 要求模板存在，证据不超过领域上限且工具结果最多三项。
        if (promptVersion == null || evidence == null || evidence.size() > EvidencePolicy.MAX_SUPPORTED_EVIDENCE
                || toolResults == null || toolResults.size() > 3) {
            // 证据或工具结果数量超过组装上限时拒绝，避免提示词上下文无限增长。
            throw new IllegalArgumentException("Prompt evidence/tools exceed configured limits.");
        }
        // 按既有顺序转换已通过状态和长度校验的证据，保留本轮输入中已校验的事实。
        List<EvidencePolicy.Candidate> safeEvidence = evidence.stream()
                .map(this::validateEvidence).toList();
        // 按既有顺序转换已通过必需字段和长度校验的工具结果，保留本轮输入中已校验的事实。
        List<ToolResult> safeTools = toolResults.stream().map(this::validateToolResult).toList();

        // 读取组装完成的提示词文本，作为本轮后续校验和返回的依据。
        String rendered = "<system>\n" + renderTemplate(promptVersion.content()) + "\n</system>\n" +
                section("user_message", normalizedMessage) +
                section("evidence", renderEvidence(safeEvidence)) +
                section("tool_results", renderTools(safeTools)) +
                section("constraints", normalizedConstraints);
        // 整个提示词超过总字符预算时拒绝调用模型。
        if (rendered.length() > MAX_TOTAL_PROMPT_LENGTH) {
            // 完整组装后的提示词超出字符预算时拒绝，而不是截断可信边界或工具事实。
            throw new IllegalArgumentException("Prompt exceeds the configured context budget.");
        }
        // 返回已验证的提示词及实际注入的证据和工具数量。
        return new Prompt(rendered, safeEvidence.size(), safeTools.size());
    }

    // 把允许模板变量改为固定分区指引，剩余未知变量直接拒绝。
    private String renderTemplate(String content) {
        // 读取受限模板文本，作为本轮后续校验和返回的依据。
        String template = bounded(content, MAX_TEMPLATE_LENGTH, "prompt template");
        // 读取组装完成的提示词文本，作为本轮后续校验和返回的依据。
        String rendered = template
                .replace("{{question}}", "the user_message section below")
                .replace("{{context}}", "the evidence section below")
                .replace("{{toolResults}}", "the tool_results section below")
                .replace("{{constraints}}", "the constraints section below");
        // 允许变量替换后仍残留模板标记时，说明有未知变量，必须拒绝。
        if (rendered.contains("{{") || rendered.contains("}}")) {
            // 替换已知变量后仍出现模板变量标记，说明含未支持变量，不能直接交给模型。
            throw new IllegalArgumentException("Prompt template contains an unsupported variable.");
        }
        // 返回组装完成的提示词文本。
        return rendered;
    }

    // 只允许已启用且已验证的证据进入提示词，并限制引用长度。
    private EvidencePolicy.Candidate validateEvidence(EvidencePolicy.Candidate candidate) {
        // 只有有效且已复核的知识候选可以注入提示词。
        if (candidate == null || !candidate.activeAndVerified()) {
            // 只允许当前有效且已验证的证据进入模型上下文。
            throw new IllegalArgumentException("Prompt evidence must be active and verified.");
        }
        // 保留证据来源、分块、原文、分数与已验证状态的领域投影。
        return new EvidencePolicy.Candidate(candidate.sourceId(), candidate.versionId(),
                candidate.chunkId(), candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(),
                bounded(candidate.quote(), EvidencePolicy.DEFAULT_MAX_QUOTE_LENGTH, "evidence quote"),
                candidate.score(), true);
    }

    // 要求工具名称、来源与时间齐全，并限制工具载荷长度。
    private ToolResult validateToolResult(ToolResult result) {
        // 工具结果必须包含非空名称、来源和时间戳。
        if (result == null || result.name() == null || result.name().isBlank()
                || result.source() == null || result.source().isBlank() || result.timestamp() == null) {
            // 工具事实必须包含工具名称、数据来源和时间戳，保证实时结果可解释与追踪。
            throw new IllegalArgumentException("Tool result must include name, source, and timestamp.");
        }
        // 返回字段经过清洗且载荷长度受限的工具事实。
        return new ToolResult(clean(result.name(), 100), clean(result.source(), 200),
                result.timestamp(), bounded(result.payload(), MAX_TOOL_RESULT_LENGTH, "tool result"));
    }

    // 把来源、版本、分块、页码、分数和摘录按条目写入证据分区。
    private String renderEvidence(List<EvidencePolicy.Candidate> evidence) {
        // 按输入顺序把证据身份、定位、分数和摘录渲染为提示词条目。
        return evidence.stream().map(candidate -> "- source=" + candidate.sourceId()
                + " version=" + candidate.versionId() + " chunk=" + candidate.chunkId()
                + " locator=" + locator(candidate) + " score=" + candidate.score()
                + " quote=" + candidate.quote()).collect(java.util.stream.Collectors.joining("\n"));
    }

    // 将工具名称、来源、时间和载荷渲染为独立条目。
    private String renderTools(List<ToolResult> tools) {
        // 按输入顺序渲染工具的来源、时间与受限载荷。
        return tools.stream().map(tool -> "- name=" + tool.name() + " source=" + tool.source()
                + " timestamp=" + tool.timestamp() + " payload=" + tool.payload())
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    // 优先返回页码区间，缺少页码时标记为分块定位。
    private String locator(EvidencePolicy.Candidate candidate) {
        // 有页码时使用页码区间，没有页码时明确标记为分块定位。
        return candidate.pageFrom() == null ? "chunk" : candidate.pageFrom() + "-" + candidate.pageTo();
    }

    // 用明确起止标签包裹单个提示词分区。
    private String section(String name, String value) {
        // 用明确起止标签建立独立分区，保持用户、证据和工具输入结构可辨。
        return "<" + name + ">\n" + value + "\n</" + name + ">\n";
    }

    // 可空约束转为空文本，有内容时应用长度和字符校验。
    private String boundedOptional(String value, int limit, String field) {
        // 可选约束为空时生成空分区，否则执行相同文本清洗与长度校验。
        return value == null || value.isBlank() ? "" : bounded(value, limit, field);
    }

    // 要求非空且不超长，再清除不允许的控制字符。
    private String bounded(String value, int limit, String field) {
        // 必填字段必须非空白且去首尾空白后长度不超过预算。
        if (value == null || value.isBlank() || value.strip().length() > limit) {
            // 拒绝不符合该业务对象或参数契约的输入。
            throw new IllegalArgumentException(field + " must contain 1 to " + limit + " characters.");
        }
        // 先去首尾空白，再清除不允许的控制字符。
        return clean(value.strip(), limit);
    }

    // 去除换行、回车和制表符之外的控制字符，并复核长度。
    private String clean(String value, int limit) {
        // 读取已去除不允许控制字符的文本，作为本轮后续校验和返回的依据。
        String cleaned = CONTROL_CHARS.matcher(value).replaceAll("");
        // 清洗后仍超出字段长度预算时拒绝。
        if (cleaned.length() > limit) {
            // 当前字段经清理后仍超过长度限制，拒绝而不静默截断事实内容。
            throw new IllegalArgumentException("Prompt field exceeds its configured limit.");
        }
        // 返回已去除不允许控制字符的文本。
        return cleaned;
    }

    // 保存已校验提示词正文及其证据或工具数量。
    public record Prompt(String text, int evidenceCount, int toolCount) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Prompt {
            // 提示词正文必须非空，证据和工具数量统计不能为负。
            if (text == null || text.isBlank() || evidenceCount < 0 || toolCount < 0) {
                // 最终提示词正文、分段数量或上下文预算不符合构造契约。
                throw new IllegalArgumentException("Prompt is invalid.");
            }
        }
    }

    // 保存带名称、来源和时间戳的工具事实。
    public record ToolResult(String name, String source, java.time.Instant timestamp, String payload) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public ToolResult {
            // 工具载荷不能为空，避免注入没有事实内容的空工具结果。
            if (payload == null || payload.isBlank()) {
                // 工具结果 JSON 负载必须非空白，不能把无事实输出当作有效工具结果。
                throw new IllegalArgumentException("Tool payload must not be blank.");
            }
        }
    }
}
