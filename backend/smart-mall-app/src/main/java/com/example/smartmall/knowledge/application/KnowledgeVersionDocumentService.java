package com.example.smartmall.knowledge.application;

import com.example.smartmall.file.application.FileObjectStorageService;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParser;
import com.example.smartmall.knowledge.domain.KnowledgeVersionFile;
import com.example.smartmall.knowledge.domain.KnowledgeVersionFileRepository;
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Reads one registered private object and verifies it before parsing. */
@Service
public class KnowledgeVersionDocumentService {

    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeVersionDocumentService.class);

    private final KnowledgeVersionFileRepository repository;
    private final FileObjectStorageService storage;
    private final KnowledgeDocumentParser parser;

    public KnowledgeVersionDocumentService(KnowledgeVersionFileRepository repository,
            FileObjectStorageService storage, KnowledgeDocumentParser parser) {
        this.repository = repository;
        this.storage = storage;
        this.parser = parser;
    }

    public ParsedKnowledgeDocument parseVersion(long versionId) {
        KnowledgeVersionFile file = repository.findActiveFile(versionId)
                .orElseThrow(() -> failure("KNOWLEDGE_FILE_UNAVAILABLE",
                        "The knowledge version has no active file."));
        if (!storage.bucket().equals(file.bucket())
                || file.sizeBytes() < 1 || file.sizeBytes() > MAX_SIZE_BYTES
                || file.sha256() == null || file.sha256().length != 32) {
            throw failure("KNOWLEDGE_FILE_INVALID", "Knowledge file metadata is invalid.");
        }
        String extension = extension(file.originalName());
        Path temporary;
        try {
            temporary = Files.createTempFile("smart-mall-knowledge-read-", ".tmp");
        } catch (IOException exception) {
            throw new KnowledgeDocumentParseException("DOCUMENT_READ_FAILED",
                    "Temporary knowledge storage is unavailable.", exception);
        }
        try {
            copyAndVerify(file, temporary);
            return parser.parse(temporary, extension);
        } finally {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException exception) {
                LOG.warn("knowledge_temporary_read_cleanup_failed versionId={}", versionId, exception);
            }
        }
    }

    private void copyAndVerify(KnowledgeVersionFile file, Path target) {
        MessageDigest digest = sha256();
        long total = 0;
        try (InputStream input = storage.get(file.objectKey());
                OutputStream output = Files.newOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > file.sizeBytes() || total > MAX_SIZE_BYTES) {
                    throw failure("KNOWLEDGE_FILE_MISMATCH", "Knowledge file size does not match its metadata.");
                }
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
            }
        } catch (IOException exception) {
            throw new KnowledgeDocumentParseException("DOCUMENT_READ_FAILED",
                    "Knowledge file could not be read.", exception);
        }
        if (total != file.sizeBytes() || !Arrays.equals(digest.digest(), file.sha256())) {
            throw failure("KNOWLEDGE_FILE_MISMATCH", "Knowledge file does not match its metadata.");
        }
    }

    private String extension(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private KnowledgeDocumentParseException failure(String code, String message) {
        return new KnowledgeDocumentParseException(code, message);
    }
}
