package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.file.application.FileObjectStorageService;
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParser;
import com.example.smartmall.knowledge.domain.KnowledgeVersionFile;
import com.example.smartmall.knowledge.domain.KnowledgeVersionFileRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KnowledgeVersionDocumentServiceTests {

    private final KnowledgeVersionFileRepository repository = mock(KnowledgeVersionFileRepository.class);
    private final FileObjectStorageService storage = mock(FileObjectStorageService.class);
    private final KnowledgeDocumentParser parser = mock(KnowledgeDocumentParser.class);
    private final KnowledgeVersionDocumentService service =
            new KnowledgeVersionDocumentService(repository, storage, parser);

    @BeforeEach
    void setUp() {
        when(storage.bucket()).thenReturn("private-files");
    }

    @Test
    void verifiesAndParsesRegisteredPrivateFileThenDeletesTemporaryCopy() throws Exception {
        byte[] content = "warranty details".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(content, "private-files")));
        when(storage.get("knowledge/guide.txt")).thenReturn(new ByteArrayInputStream(content));
        AtomicReference<Path> parsedPath = new AtomicReference<>();
        ParsedKnowledgeDocument parsed = new ParsedKnowledgeDocument("Guide",
                List.of(new ParsedKnowledgeDocument.ParsedPage(null, "warranty details")), 16);
        when(parser.parse(any(Path.class), eq("txt"))).thenAnswer(invocation -> {
            Path path = invocation.getArgument(0);
            parsedPath.set(path);
            assertThat(Files.readAllBytes(path)).isEqualTo(content);
            return parsed;
        });

        assertThat(service.parseVersion(7)).isSameAs(parsed);
        assertThat(Files.exists(parsedPath.get())).isFalse();
    }

    @Test
    void rejectsWrongBucketBeforeReadingObject() throws Exception {
        byte[] content = "abc".getBytes();
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(content, "other-bucket")));

        assertThatThrownBy(() -> service.parseVersion(7))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("KNOWLEDGE_FILE_INVALID"));
        verify(storage, never()).get(any());
    }

    @Test
    void rejectsChangedBytesWithoutCallingParser() throws Exception {
        byte[] original = "abc".getBytes();
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(original, "private-files")));
        when(storage.get("knowledge/guide.txt")).thenReturn(new ByteArrayInputStream("abd".getBytes()));

        assertThatThrownBy(() -> service.parseVersion(7))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("KNOWLEDGE_FILE_MISMATCH"));
        verify(parser, never()).parse(any(), any());
    }

    @Test
    void rejectsOversizedStreamWithoutCallingParser() throws Exception {
        byte[] original = "abc".getBytes();
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(original, "private-files")));
        when(storage.get("knowledge/guide.txt")).thenReturn(new ByteArrayInputStream("abcd".getBytes()));

        assertThatThrownBy(() -> service.parseVersion(7))
                .isInstanceOf(KnowledgeDocumentParseException.class)
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        .isEqualTo("KNOWLEDGE_FILE_MISMATCH"));
        verify(parser, never()).parse(any(), any());
    }

    private KnowledgeVersionFile file(byte[] content, String bucket) throws Exception {
        return new KnowledgeVersionFile(7, bucket, "knowledge/guide.txt", "guide.txt",
                content.length, MessageDigest.getInstance("SHA-256").digest(content));
    }
}
