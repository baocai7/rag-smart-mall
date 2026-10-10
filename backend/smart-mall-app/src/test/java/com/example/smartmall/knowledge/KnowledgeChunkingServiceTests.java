package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument.ParsedPage;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeChunkingServiceTests {

    private final KnowledgeChunkingService service = new KnowledgeChunkingService();

    @Test
    void normalizesControlCharactersAndPreservesPage() {
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("", List.of(
                new ParsedPage(3, "  first\n\t\u0000  page  ")) , 10);

        List<KnowledgeChunk> chunks = service.chunk(document);

        assertThat(chunks).singleElement().satisfies(chunk -> {
            assertThat(chunk.chunkNo()).isEqualTo(1);
            assertThat(chunk.pageNumber()).isEqualTo(3);
            assertThat(chunk.content()).isEqualTo("first page");
            assertThat(chunk.contentHash()).hasSize(64);
        });
    }

    @Test
    void repeatedInputProducesStableChunkNumbersAndHashes() {
        String text = "product policy ".repeat(700);
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("", List.of(new ParsedPage(2, text)), text.length());

        List<KnowledgeChunk> first = service.chunk(document);
        List<KnowledgeChunk> second = service.chunk(document);

        assertThat(first).hasSizeGreaterThan(1).isEqualTo(second);
        assertThat(first).extracting(KnowledgeChunk::chunkNo)
                .containsExactly(1, 2, 3, 4);
    }

    @Test
    void emptyPagesDoNotCreateEmptyChunks() {
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("", List.of(
                new ParsedPage(1, "\n\t"), new ParsedPage(2, "useful text")), 11);

        assertThat(service.chunk(document)).extracting(KnowledgeChunk::content)
                .containsExactly("useful text");
    }

    @Test
    void reviewRequiredDocumentCannotBeChunked() {
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument(
                "Scan", List.of(new ParsedPage(1, "")), 0, true);

        assertThatThrownBy(() -> service.chunk(document))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("DOCUMENT_NEEDS_REVIEW"));
    }
}
