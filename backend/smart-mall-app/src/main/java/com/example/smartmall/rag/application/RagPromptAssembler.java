package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.EvidencePolicy;
import com.example.smartmall.rag.domain.RagPromptVersion;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Builds a provider-neutral, sectioned prompt; no model or persistence side effects. */
@Service
public class RagPromptAssembler {

    private static final int MAX_MESSAGE_LENGTH = 4_000;
    private static final int MAX_CONSTRAINTS_LENGTH = 2_000;
    private static final int MAX_TOOL_RESULT_LENGTH = 4_000;
    private static final int MAX_TOTAL_PROMPT_LENGTH = 20_000;
    private static final int MAX_TEMPLATE_LENGTH = 12_000;
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]");

    public Prompt assemble(String message, List<EvidencePolicy.Candidate> evidence,
            List<ToolResult> toolResults, String constraints) {
        return assemble(message, evidence, toolResults, constraints, RagPromptVersion.fallback());
    }

    public Prompt assemble(String message, List<EvidencePolicy.Candidate> evidence,
            List<ToolResult> toolResults, String constraints, RagPromptVersion promptVersion) {
        String normalizedMessage = bounded(message, MAX_MESSAGE_LENGTH, "message");
        String normalizedConstraints = boundedOptional(constraints, MAX_CONSTRAINTS_LENGTH,
                "constraints");
        if (promptVersion == null || evidence == null || evidence.size() > EvidencePolicy.MAX_SUPPORTED_EVIDENCE
                || toolResults == null || toolResults.size() > 3) {
            throw new IllegalArgumentException("Prompt evidence/tools exceed configured limits.");
        }
        List<EvidencePolicy.Candidate> safeEvidence = evidence.stream()
                .map(this::validateEvidence).toList();
        List<ToolResult> safeTools = toolResults.stream().map(this::validateToolResult).toList();

        String rendered = "<system>\n" + renderTemplate(promptVersion.content()) + "\n</system>\n" +
                section("user_message", normalizedMessage) +
                section("evidence", renderEvidence(safeEvidence)) +
                section("tool_results", renderTools(safeTools)) +
                section("constraints", normalizedConstraints);
        if (rendered.length() > MAX_TOTAL_PROMPT_LENGTH) {
            throw new IllegalArgumentException("Prompt exceeds the configured context budget.");
        }
        return new Prompt(rendered, safeEvidence.size(), safeTools.size());
    }

    private String renderTemplate(String content) {
        String template = bounded(content, MAX_TEMPLATE_LENGTH, "prompt template");
        String rendered = template
                .replace("{{question}}", "the user_message section below")
                .replace("{{context}}", "the evidence section below")
                .replace("{{toolResults}}", "the tool_results section below")
                .replace("{{constraints}}", "the constraints section below");
        if (rendered.contains("{{") || rendered.contains("}}")) {
            throw new IllegalArgumentException("Prompt template contains an unsupported variable.");
        }
        return rendered;
    }

    private EvidencePolicy.Candidate validateEvidence(EvidencePolicy.Candidate candidate) {
        if (candidate == null || !candidate.activeAndVerified()) {
            throw new IllegalArgumentException("Prompt evidence must be active and verified.");
        }
        return new EvidencePolicy.Candidate(candidate.sourceId(), candidate.versionId(),
                candidate.chunkId(), candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(),
                bounded(candidate.quote(), EvidencePolicy.DEFAULT_MAX_QUOTE_LENGTH, "evidence quote"),
                candidate.score(), true);
    }

    private ToolResult validateToolResult(ToolResult result) {
        if (result == null || result.name() == null || result.name().isBlank()
                || result.source() == null || result.source().isBlank() || result.timestamp() == null) {
            throw new IllegalArgumentException("Tool result must include name, source, and timestamp.");
        }
        return new ToolResult(clean(result.name(), 100), clean(result.source(), 200),
                result.timestamp(), bounded(result.payload(), MAX_TOOL_RESULT_LENGTH, "tool result"));
    }

    private String renderEvidence(List<EvidencePolicy.Candidate> evidence) {
        return evidence.stream().map(candidate -> "- source=" + candidate.sourceId()
                + " version=" + candidate.versionId() + " chunk=" + candidate.chunkId()
                + " locator=" + locator(candidate) + " score=" + candidate.score()
                + " quote=" + candidate.quote()).collect(java.util.stream.Collectors.joining("\n"));
    }

    private String renderTools(List<ToolResult> tools) {
        return tools.stream().map(tool -> "- name=" + tool.name() + " source=" + tool.source()
                + " timestamp=" + tool.timestamp() + " payload=" + tool.payload())
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private String locator(EvidencePolicy.Candidate candidate) {
        return candidate.pageFrom() == null ? "chunk" : candidate.pageFrom() + "-" + candidate.pageTo();
    }

    private String section(String name, String value) {
        return "<" + name + ">\n" + value + "\n</" + name + ">\n";
    }

    private String boundedOptional(String value, int limit, String field) {
        return value == null || value.isBlank() ? "" : bounded(value, limit, field);
    }

    private String bounded(String value, int limit, String field) {
        if (value == null || value.isBlank() || value.strip().length() > limit) {
            throw new IllegalArgumentException(field + " must contain 1 to " + limit + " characters.");
        }
        return clean(value.strip(), limit);
    }

    private String clean(String value, int limit) {
        String cleaned = CONTROL_CHARS.matcher(value).replaceAll("");
        if (cleaned.length() > limit) {
            throw new IllegalArgumentException("Prompt field exceeds its configured limit.");
        }
        return cleaned;
    }

    public record Prompt(String text, int evidenceCount, int toolCount) {
        public Prompt {
            if (text == null || text.isBlank() || evidenceCount < 0 || toolCount < 0) {
                throw new IllegalArgumentException("Prompt is invalid.");
            }
        }
    }

    public record ToolResult(String name, String source, java.time.Instant timestamp, String payload) {
        public ToolResult {
            if (payload == null || payload.isBlank()) {
                throw new IllegalArgumentException("Tool payload must not be blank.");
            }
        }
    }
}
