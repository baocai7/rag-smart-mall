package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.knowledge.infrastructure.TikaKnowledgeDocumentParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TikaKnowledgeDocumentParserTests {

    @TempDir
    Path temporaryDirectory;

    private final TikaKnowledgeDocumentParser parser = new TikaKnowledgeDocumentParser();

    @Test
    void pdfPreservesPageNumbersAndTitle() throws IOException {
        Path file = temporaryDirectory.resolve("guide.pdf");
        try (PDDocument document = new PDDocument()) {
            document.getDocumentInformation().setTitle("Product guide");
            addPdfPage(document, "First page");
            addPdfPage(document, "Second page");
            document.save(file.toFile());
        }

        ParsedKnowledgeDocument result = parser.parse(file, "pdf");

        assertThat(result.title()).isEqualTo("Product guide");
        assertThat(result.pages()).extracting(ParsedKnowledgeDocument.ParsedPage::pageNumber)
                .containsExactly(1, 2);
        assertThat(result.pages()).extracting(ParsedKnowledgeDocument.ParsedPage::text)
                .containsExactly("First page", "Second page");
        assertThat(result.charCount()).isEqualTo("First pageSecond page".length());
        assertThat(result.requiresReview()).isFalse();
    }

    @Test
    void textlessPdfRequiresReviewAndRetainsPageNumber() throws IOException {
        Path file = temporaryDirectory.resolve("scanned.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(file.toFile());
        }

        ParsedKnowledgeDocument result = parser.parse(file, "pdf");

        assertThat(result.requiresReview()).isTrue();
        assertThat(result.charCount()).isZero();
        assertThat(result.pages()).extracting(ParsedKnowledgeDocument.ParsedPage::pageNumber)
                .containsExactly(1);
    }

    @Test
    void docxExtractsText() throws IOException {
        Path file = temporaryDirectory.resolve("guide.docx");
        try (XWPFDocument document = new XWPFDocument()) {
            document.createParagraph().createRun().setText("Warranty details");
            try (var output = Files.newOutputStream(file)) {
                document.write(output);
            }
        }

        ParsedKnowledgeDocument result = parser.parse(file, "docx");

        assertThat(result.pages()).hasSize(1);
        assertThat(result.pages().getFirst().pageNumber()).isNull();
        assertThat(result.pages().getFirst().text()).contains("Warranty details");
    }

    @Test
    void htmlExtractsTitleAndBody() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("guide.html"),
                "<html><head><title>Returns</title></head><body><h1>Return policy</h1></body></html>",
                StandardCharsets.UTF_8);

        ParsedKnowledgeDocument result = parser.parse(file, "html");

        assertThat(result.title()).isEqualTo("Returns");
        assertThat(result.pages().getFirst().text()).contains("Return policy");
    }

    @Test
    void txtExtractsTextWithoutInventingPageNumber() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("guide.txt"),
                "Customer support information", StandardCharsets.UTF_8);

        ParsedKnowledgeDocument result = parser.parse(file, "txt");

        assertThat(result.pages().getFirst().pageNumber()).isNull();
        assertThat(result.pages().getFirst().text()).isEqualTo("Customer support information");
    }

    @Test
    void brokenPdfReportsParseFailure() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("broken.pdf"),
                "%PDF-1.7\nnot a PDF", StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> parser.parse(file, "pdf"))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("DOCUMENT_PARSE_FAILED"));
    }

    @Test
    void unsupportedTypeIsRejected() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("guide.exe"), "not allowed");

        assertThatThrownBy(() -> parser.parse(file, "exe"))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("UNSUPPORTED_DOCUMENT"));
    }

    @Test
    void disguisedDocxIsRejected() throws IOException {
        Path file = Files.writeString(temporaryDirectory.resolve("fake.docx"), "ordinary text");

        assertThatThrownBy(() -> parser.parse(file, "docx"))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("DOCUMENT_TYPE_MISMATCH"));
    }

    private void addPdfPage(PDDocument document, String text) throws IOException {
        PDPage page = new PDPage();
        document.addPage(page);
        try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
            stream.beginText();
            stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
            stream.newLineAtOffset(50, 700);
            stream.showText(text);
            stream.endText();
        }
    }
}
