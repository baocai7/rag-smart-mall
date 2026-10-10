package com.example.smartmall.knowledge.infrastructure;

import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParser;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument.ParsedPage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.mime.MediaType;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

@Component
public class TikaKnowledgeDocumentParser implements KnowledgeDocumentParser {

    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final int MAX_PAGES = 200;
    private static final int MAX_CHARACTERS = 2_000_000;
    private static final Set<String> TYPES = Set.of("pdf", "docx", "html", "htm", "txt");

    @Override
    public ParsedKnowledgeDocument parse(Path path, String extension) {
        String type = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        if (!TYPES.contains(type)) {
            throw new KnowledgeDocumentParseException("UNSUPPORTED_DOCUMENT", "Unsupported knowledge document type.");
        }
        try {
            if (Files.size(path) == 0 || Files.size(path) > MAX_FILE_BYTES) {
                throw new KnowledgeDocumentParseException("DOCUMENT_SIZE_LIMIT", "Knowledge document size is invalid.");
            }
            verifyDetectedType(path, type);
            return "pdf".equals(type) ? parsePdf(path) : parseWithTika(path);
        } catch (KnowledgeDocumentParseException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new KnowledgeDocumentParseException("DOCUMENT_PARSE_FAILED",
                    "Knowledge document could not be parsed.", exception);
        }
    }

    private void verifyDetectedType(Path path, String extension) throws IOException {
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, path.getFileName().toString());
        AutoDetectParser detector = new AutoDetectParser();
        try (TikaInputStream input = TikaInputStream.get(path)) {
            MediaType detected = detector.getDetector().detect(input, metadata);
            String expected = switch (extension) {
                case "pdf" -> "application/pdf";
                case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                case "html", "htm" -> "text/html";
                default -> "text/plain";
            };
            if (!expected.equals(detected.toString())) {
                throw new KnowledgeDocumentParseException("DOCUMENT_TYPE_MISMATCH",
                        "Knowledge document content does not match its file type.");
            }
        }
    }

    private ParsedKnowledgeDocument parsePdf(Path path) throws IOException {
        try (PDDocument document = Loader.loadPDF(path.toFile())) {
            int pageCount = document.getNumberOfPages();
            if (pageCount > MAX_PAGES) {
                throw new KnowledgeDocumentParseException("DOCUMENT_PAGE_LIMIT", "Knowledge PDF exceeds 200 pages.");
            }
            List<ParsedPage> pages = new ArrayList<>(pageCount);
            int characters = 0;
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= pageCount; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document).strip();
                characters = addCharacters(characters, text.length());
                pages.add(new ParsedPage(page, text));
            }
            String title = document.getDocumentInformation().getTitle();
            return new ParsedKnowledgeDocument(title == null ? "" : title.strip(),
                    pages, characters, pageCount > 0 && characters == 0);
        }
    }

    private ParsedKnowledgeDocument parseWithTika(Path path) throws IOException, SAXException,
            org.apache.tika.exception.TikaException {
        Metadata metadata = new Metadata();
        BodyContentHandler handler = new BodyContentHandler(MAX_CHARACTERS);
        try (InputStream input = Files.newInputStream(path)) {
            new AutoDetectParser().parse(input, handler, metadata, new ParseContext());
        } catch (SAXException exception) {
            throw new KnowledgeDocumentParseException("DOCUMENT_CHARACTER_LIMIT",
                    "Knowledge document text exceeds the character limit.", exception);
        }
        String text = handler.toString().strip();
        String title = metadata.get(TikaCoreProperties.TITLE);
        return new ParsedKnowledgeDocument(title == null ? "" : title.strip(),
                List.of(new ParsedPage(null, text)), addCharacters(0, text.length()));
    }

    private int addCharacters(int current, int additional) {
        if ((long) current + additional > MAX_CHARACTERS) {
            throw new KnowledgeDocumentParseException("DOCUMENT_CHARACTER_LIMIT",
                    "Knowledge document text exceeds the character limit.");
        }
        return current + additional;
    }
}
