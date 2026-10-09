package com.example.smartmall.knowledge.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.file.application.FileObjectLifecycleService;
import com.example.smartmall.file.domain.FileObjectIdGenerator;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobWriteRepository;
import com.example.smartmall.knowledge.domain.KnowledgeVersionWriteRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class KnowledgeFileReceptionService {

    static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeFileReceptionService.class);
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "html", "text/html",
            "htm", "text/html",
            "txt", "text/plain");

    private final FileObjectIdGenerator fileIdGenerator;
    private final FileObjectLifecycleService fileLifecycle;
    private final ObjectStorage objectStorage;
    private final MinioProperties minioProperties;
    private final KnowledgeVersionWriteRepository versionRepository;
    private final KnowledgeIndexJobWriteRepository jobRepository;

    public KnowledgeFileReceptionService(
            FileObjectIdGenerator fileIdGenerator,
            FileObjectLifecycleService fileLifecycle,
            ObjectStorage objectStorage,
            MinioProperties minioProperties,
            KnowledgeVersionWriteRepository versionRepository,
            KnowledgeIndexJobWriteRepository jobRepository) {
        this.fileIdGenerator = fileIdGenerator;
        this.fileLifecycle = fileLifecycle;
        this.objectStorage = objectStorage;
        this.minioProperties = minioProperties;
        this.versionRepository = versionRepository;
        this.jobRepository = jobRepository;
    }

    @Transactional
    public KnowledgeFileReceptionResult receive(
            long sourceId, MultipartFile file, long actorUserId) {
        if (!versionRepository.sourceAvailable(sourceId)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
        }
        Upload upload = copyAndValidate(file);
        if (versionRepository.contentHashExists(sourceId, upload.contentHash())) {
            deleteTemporaryFile(upload.temporaryFile(), 0);
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "This knowledge file content has already been received for the source.");
        }
        long fileId = fileIdGenerator.nextId();
        String objectKey = objectKey(sourceId, upload.extension());
        try {
            fileLifecycle.createUploading(
                    fileId, minioProperties.bucket(), objectKey, upload.originalName(),
                    upload.contentType(), upload.sizeBytes(), upload.contentHash(), "KNOWLEDGE",
                    actorUserId);
            objectStorage.put(minioProperties.bucket(), objectKey, upload.temporaryFile(),
                    upload.contentType());
            fileLifecycle.activate(fileId);

            int versionNo = versionRepository.nextVersionNo(sourceId);
            long versionId = IdWorker.getId();
            versionRepository.insert(versionId, sourceId, versionNo, fileId, upload.contentHash());
            byte[] idempotencyKey = digest((sourceId + ":" + HexFormat.of().formatHex(upload.contentHash()))
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            long jobId = IdWorker.getId();
            String jobNo = "KB" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 30);
            jobRepository.insert(jobId, jobNo, idempotencyKey, versionId, actorUserId);
            return new KnowledgeFileReceptionResult(
                    sourceId, versionId, versionNo, fileId, jobId, jobNo, "PENDING");
        } catch (RuntimeException exception) {
            failQuietly(fileId, objectKey);
            throw exception;
        } finally {
            deleteTemporaryFile(upload.temporaryFile(), fileId);
        }
    }

    private Upload copyAndValidate(MultipartFile file) {
        String originalName = normalizeName(file == null ? null : file.getOriginalFilename());
        String extension = extension(originalName);
        String contentType = CONTENT_TYPES.get(extension);
        if (contentType == null) {
            throw invalid("Only PDF, DOCX, HTML, and TXT knowledge files are allowed.");
        }
        if (file.isEmpty() || file.getSize() <= 0 || file.getSize() > MAX_SIZE_BYTES) {
            throw invalid("The knowledge file must be between 1 byte and 10 MiB.");
        }
        String declared = normalizeContentType(file.getContentType());
        if (!contentType.equals(declared)) {
            throw invalid("The filename extension and declared MIME type do not match.");
        }
        Path temporary = createTemporaryFile();
        try {
            Upload upload = copy(file, temporary, originalName, extension, contentType);
            if ((extension.equals("pdf") && !startsWith(upload.signature(), "%PDF-".getBytes()))
                    || (extension.equals("docx") && !startsWith(upload.signature(), new byte[] {'P', 'K'}))) {
                deleteTemporaryFile(temporary, 0);
                throw invalid("The file content signature does not match its MIME type.");
            }
            return upload;
        } catch (RuntimeException exception) {
            deleteTemporaryFile(temporary, 0);
            throw exception;
        }
    }

    private Upload copy(MultipartFile file, Path target, String name, String extension,
            String contentType) {
        MessageDigest digest = sha256();
        byte[] signature = new byte[16];
        int signatureLength = 0;
        long total = 0;
        byte[] buffer = new byte[8192];
        try (InputStream input = file.getInputStream();
                OutputStream output = Files.newOutputStream(target, StandardOpenOption.TRUNCATE_EXISTING)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_SIZE_BYTES) {
                    throw invalid("The knowledge file must not exceed 10 MiB.");
                }
                int copied = Math.min(read, signature.length - signatureLength);
                if (copied > 0) {
                    System.arraycopy(buffer, 0, signature, signatureLength, copied);
                    signatureLength += copied;
                }
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
            }
        } catch (IOException exception) {
            throw invalid("The knowledge file could not be read.");
        }
        byte[] actualSignature = java.util.Arrays.copyOf(signature, signatureLength);
        return new Upload(target, name, extension, contentType, total, digest.digest(), actualSignature);
    }

    private String objectKey(long sourceId, String extension) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return "knowledge/%d/%d/%02d/%s.%s".formatted(
                sourceId, today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
    }

    private void failQuietly(long fileId, String objectKey) {
        if (fileId == 0) {
            return;
        }
        try {
            fileLifecycle.fail(fileId);
            objectStorage.delete(minioProperties.bucket(), objectKey);
        } catch (RuntimeException compensationFailure) {
            LOG.error("knowledge_file_reception_compensation_failed fileId={}",
                    Long.toUnsignedString(fileId), compensationFailure);
        }
    }

    private Path createTemporaryFile() {
        try {
            return Files.createTempFile("smart-mall-knowledge-", ".upload");
        } catch (IOException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "Temporary upload storage is unavailable.");
        }
    }

    private void deleteTemporaryFile(Path path, long fileId) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            LOG.warn("knowledge_temporary_file_cleanup_failed fileId={}",
                    Long.toUnsignedString(fileId));
        }
    }

    private String normalizeName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 255 || name.contains("/") || name.contains("\\")) {
            throw invalid("The original filename is invalid.");
        }
        return name;
    }

    private String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String normalizeContentType(String value) {
        if (value == null) {
            return "";
        }
        int parameter = value.indexOf(';');
        return (parameter >= 0 ? value.substring(0, parameter) : value).trim().toLowerCase(Locale.ROOT);
    }

    private boolean startsWith(byte[] value, byte[] prefix) {
        if (value.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (value[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private byte[] digest(byte[] value) {
        return sha256().digest(value);
    }

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    private record Upload(Path temporaryFile, String originalName, String extension,
            String contentType, long sizeBytes, byte[] contentHash, byte[] signature) {
    }
}
