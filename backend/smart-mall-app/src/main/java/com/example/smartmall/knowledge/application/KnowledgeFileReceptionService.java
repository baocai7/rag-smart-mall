package com.example.smartmall.knowledge.application;

import com.example.smartmall.file.application.FileObjectStorageService;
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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import com.example.smartmall.file.application.KnowledgeUploadFileService.FileRef;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import org.springframework.dao.DuplicateKeyException;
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

    private final FileObjectStorageService fileStorage;
    private final KnowledgeUploadRegistrationService registration;
    private final KnowledgeManagementAuthorization authorization;
    private final TraceIdGenerator traces;

    public KnowledgeFileReceptionService(FileObjectStorageService fileStorage,
            KnowledgeUploadRegistrationService registration,KnowledgeManagementAuthorization authorization,TraceIdGenerator traces) {
        this.fileStorage=fileStorage;this.registration=registration;this.authorization=authorization;this.traces=traces;
    }

    @Transactional(propagation=Propagation.NEVER)
    public KnowledgeFileReceptionResult receive(long sourceId,MultipartFile file) {
        if(sourceId<=0)throw new ApiException(ErrorCode.VALIDATION_FAILED,"sourceId must be a positive supported identifier.");
        Upload upload=copyAndValidate(file);
        long fileId=0;
        try {
            var actor=authorization.requireManager();
            registration.preflight(sourceId,actor);
            fileId=fileStorage.nextId();
            var ref=new FileRef(fileId,actor.userId(),fileStorage.bucket(),objectKey(sourceId,upload.extension()),
                    upload.originalName(),upload.contentType(),upload.sizeBytes(),upload.contentHash());
            KnowledgeUploadRegistrationService.Ticket ticket=null;
            boolean putAttempted=false;
            try {
                ticket=registration.stage(sourceId,actor,ref,TraceContext.currentTraceId().orElseGet(traces::next));
                authorization.recheck(actor);
                putAttempted=true;
                try {fileStorage.put(ref.key(),upload.temporaryFile(),upload.contentType());}
                catch(RuntimeException storageFailure){throw unavailable();}
                return registration.register(ticket,actor);
            } catch(RuntimeException failure) {
                boolean inspected=ticket==null;
                KnowledgeFileReceptionResult committed=null;
                if(ticket!=null) {
                    try {committed=registration.committed(ticket);inspected=true;}
                    catch(RuntimeException observationFailure){LOG.warn("knowledge_upload_outcome_unavailable fileId={} type={}",fileId,observationFailure.getClass().getSimpleName());}
                }
                if(committed!=null) {
                    // A lost commit acknowledgement must never delete a registered object.
                    authorization.recheck(actor);
                    return committed;
                }
                if(inspected)abandonQuietly(ref,putAttempted);
                if(failure instanceof DuplicateKeyException)throw new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload conflicts with an existing registration.");
                if(failure instanceof ApiException api)throw api;
                throw unavailable();
            }
        } finally {deleteTemporaryFile(upload.temporaryFile(),fileId);}
    }

    private void abandonQuietly(FileRef ref,boolean putAttempted) {
        try {
            // The short transaction locks the exact owned row, rejects every reference
            // and commits FAILED before any external deletion is permitted.
            if(registration.abandon(ref)&&putAttempted)fileStorage.delete(ref.key());
        } catch(RuntimeException cleanupFailure) {
            LOG.warn("knowledge_upload_cleanup_pending fileId={} type={}",ref.id(),cleanupFailure.getClass().getSimpleName());
        }
    }

    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload is currently unavailable.");}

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
        if(total==0)throw invalid("The knowledge file must not be empty.");
        byte[] actualSignature = java.util.Arrays.copyOf(signature, signatureLength);
        return new Upload(target, name, extension, contentType, total, digest.digest(), actualSignature);
    }

    private String objectKey(long sourceId, String extension) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return "knowledge/%d/%d/%02d/%s.%s".formatted(
                sourceId, today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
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
        if(name.chars().anyMatch(Character::isISOControl))throw invalid("The original filename is invalid.");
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

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    private record Upload(Path temporaryFile, String originalName, String extension,
            String contentType, long sizeBytes, byte[] contentHash, byte[] signature) {
    }
}
