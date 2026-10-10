package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument.ParsedPage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeChunkingService {

    static final int TARGET_TOKENS = 800;
    static final int OVERLAP_TOKENS = 120;
    private static final int CHARS_PER_TOKEN = 4;
    private static final int TARGET_CHARS = TARGET_TOKENS * CHARS_PER_TOKEN;
    private static final int OVERLAP_CHARS = OVERLAP_TOKENS * CHARS_PER_TOKEN;

    public List<KnowledgeChunk> chunk(ParsedKnowledgeDocument document) {
        if (document.requiresReview()) {
            throw new KnowledgeDocumentParseException("DOCUMENT_NEEDS_REVIEW",
                    "Knowledge document requires manual review before chunking.");
        }
        List<KnowledgeChunk> chunks = new ArrayList<>();
        int chunkNo = 1;
        for (ParsedPage page : document.pages()) {
            String normalized = normalize(page.text());
            if (normalized.isEmpty()) {
                continue;
            }
            int start = 0;
            while (start < normalized.length()) {
                int end = Math.min(start + TARGET_CHARS, normalized.length());
                if (end < normalized.length()) {
                    int boundary = normalized.lastIndexOf(' ', end);
                    if (boundary > start + TARGET_CHARS / 2) {
                        end = boundary;
                    }
                }
                String content = normalized.substring(start, end).strip();
                if (!content.isEmpty()) {
                    chunks.add(new KnowledgeChunk(chunkNo++, page.pageNumber(), content, sha256(content)));
                }
                if (end >= normalized.length()) {
                    break;
                }
                int overlapStart = Math.max(start + 1, end - OVERLAP_CHARS);
                start = nextWordBoundary(normalized, overlapStart);
            }
        }
        return List.copyOf(chunks);
    }

    static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.replace('\u0000', ' ')
                .replaceAll("[\\t\\r\\n\\f]+", " ")
                .replaceAll(" {2,}", " ")
                .strip();
    }

    private int nextWordBoundary(String value, int index) {
        int boundary = value.indexOf(' ', index);
        return boundary < 0 ? index : boundary + 1;
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
