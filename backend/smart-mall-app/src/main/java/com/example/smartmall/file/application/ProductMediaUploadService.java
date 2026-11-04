package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.domain.FileObjectIdGenerator;
import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductMediaUploadService {

    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(ProductMediaUploadService.class);
    private static final Map<String, String> EXTENSION_CONTENT_TYPES = Map.of(
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "webp", "image/webp",
            "mp4", "video/mp4",
            "pdf", "application/pdf");

    private final FileObjectIdGenerator idGenerator;
    private final FileObjectLifecycleService lifecycleService;
    private final ObjectStorage objectStorage;
    private final MinioProperties minioProperties;
    private final FailedProductMediaRepository catalogAuthority;
    private final CurrentPrincipalProvider principals;

    public ProductMediaUploadService(
            FileObjectIdGenerator idGenerator,
            FileObjectLifecycleService lifecycleService,
            ObjectStorage objectStorage,
            MinioProperties minioProperties,
            FailedProductMediaRepository catalogAuthority,
            CurrentPrincipalProvider principals) {
        this.idGenerator = idGenerator;
        this.lifecycleService = lifecycleService;
        this.objectStorage = objectStorage;
        this.minioProperties = minioProperties;
        this.catalogAuthority = catalogAuthority;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public UploadedProductMedia upload(MultipartFile file, long actorUserId) {
        String originalName = normalizeOriginalName(file.getOriginalFilename());
        String extension = extension(originalName);
        String expectedContentType = EXTENSION_CONTENT_TYPES.get(extension);
        if (expectedContentType == null) {
            throw invalid("Only PNG, JPEG, WebP, MP4, and PDF files are allowed.");
        }
        String declaredContentType = normalizeContentType(file.getContentType());
        if (!expectedContentType.equals(declaredContentType)) {
            throw invalid("The filename extension and declared MIME type do not match.");
        }
        if (file.isEmpty() || file.getSize() <= 0) {
            throw invalid("The uploaded file must not be empty.");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw invalid("The uploaded file must not exceed 10 MiB.");
        }

        Path temporaryFile = createTemporaryFile();
        long fileId = idGenerator.nextId();
        String objectKey = objectKey(extension);
        try {
            CopiedFile copied = copyAndDigest(file, temporaryFile);
            if (!expectedContentType.equals(detectContentType(copied.signature()))) {
                throw invalid("The file content signature does not match its MIME type.");
            }
            try {
                long actor = authorize();
                if (actor != actorUserId) {
                    throw denied();
                }
                lifecycleService.createUploading(
                        fileId,
                        minioProperties.bucket(),
                        objectKey,
                        originalName,
                        expectedContentType,
                        copied.sizeBytes(),
                        copied.sha256(),
                        actorUserId);
                try {
                    recheck(actor);
                } catch (ApiException exception) {
                    if (exception.errorCode() == ErrorCode.ACCESS_DENIED) {
                        failQuietly(fileId);
                    }
                    throw exception;
                }
                try {
                    objectStorage.put(
                            minioProperties.bucket(), objectKey, temporaryFile, expectedContentType);
                } catch (RuntimeException exception) {
                    failQuietly(fileId);
                    if (exception instanceof ApiException apiException) {
                        throw apiException;
                    }
                    throw storageUnavailable();
                }
                try {
                    lifecycleService.activate(fileId);
                } catch (RuntimeException exception) {
                    compensateObject(fileId, objectKey);
                    failQuietly(fileId);
                    throw exception;
                }
                return new UploadedProductMedia(
                        fileId,
                        originalName,
                        expectedContentType,
                        copied.sizeBytes(),
                        HexFormat.of().formatHex(copied.sha256()),
                        "ACTIVE");
            } catch (DataAccessException | TransactionException exception) {
                failQuietly(fileId);
                throw unavailable();
            }
        } finally {
            deleteTemporaryFile(temporaryFile, fileId);
        }
    }

    private CopiedFile copyAndDigest(MultipartFile file, Path target) {
        MessageDigest digest = sha256();
        long total = 0;
        byte[] signature = new byte[16];
        int signatureLength = 0;
        byte[] buffer = new byte[8192];
        try (InputStream input = file.getInputStream();
                OutputStream output = Files.newOutputStream(
                        target, StandardOpenOption.TRUNCATE_EXISTING)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_SIZE_BYTES) {
                    throw invalid("The uploaded file must not exceed 10 MiB.");
                }
                int signatureCopy = Math.min(read, signature.length - signatureLength);
                if (signatureCopy > 0) {
                    System.arraycopy(buffer, 0, signature, signatureLength, signatureCopy);
                    signatureLength += signatureCopy;
                }
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
            }
        } catch (IOException exception) {
            throw invalid("The uploaded file could not be read.");
        }
        if (total == 0) {
            throw invalid("The uploaded file must not be empty.");
        }
        byte[] actualSignature = new byte[signatureLength];
        System.arraycopy(signature, 0, actualSignature, 0, signatureLength);
        return new CopiedFile(total, digest.digest(), actualSignature);
    }

    private String detectContentType(byte[] signature) {
        if (startsWith(signature, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) {
            return "image/png";
        }
        if (startsWith(signature, 0xff, 0xd8, 0xff)) {
            return "image/jpeg";
        }
        if (ascii(signature, 0, "RIFF") && ascii(signature, 8, "WEBP")) {
            return "image/webp";
        }
        if (ascii(signature, 0, "%PDF-")) {
            return "application/pdf";
        }
        if (ascii(signature, 4, "ftyp")) {
            return "video/mp4";
        }
        return "application/octet-stream";
    }

    private boolean startsWith(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if (Byte.toUnsignedInt(bytes[index]) != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private boolean ascii(byte[] bytes, int offset, String expected) {
        if (bytes.length < offset + expected.length()) {
            return false;
        }
        for (int index = 0; index < expected.length(); index++) {
            if (bytes[offset + index] != (byte) expected.charAt(index)) {
                return false;
            }
        }
        return true;
    }

    private String normalizeOriginalName(String value) {
        String name = value == null ? "" : value.trim();
        if (name.isEmpty() || name.length() > 255 || name.contains("/") || name.contains("\\")) {
            throw invalid("The original filename is invalid.");
        }
        for (int index = 0; index < name.length(); index++) {
            if (Character.isISOControl(name.charAt(index))) {
                throw invalid("The original filename is invalid.");
            }
        }
        return name;
    }

    private String extension(String name) {
        int separator = name.lastIndexOf('.');
        if (separator <= 0 || separator == name.length() - 1) {
            return "";
        }
        return name.substring(separator + 1).toLowerCase(Locale.ROOT);
    }

    private String normalizeContentType(String value) {
        if (value == null) {
            return "";
        }
        int parameter = value.indexOf(';');
        String contentType = parameter >= 0 ? value.substring(0, parameter) : value;
        return contentType.trim().toLowerCase(Locale.ROOT);
    }

    private String objectKey(String extension) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return "product-media/%d/%02d/%s.%s".formatted(
                today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
    }

    private Path createTemporaryFile() {
        try {
            return Files.createTempFile("smart-mall-product-media-", ".upload");
        } catch (IOException exception) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "Temporary upload storage is unavailable.");
        }
    }

    private MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private void compensateObject(long fileId, String objectKey) {
        try {
            objectStorage.delete(minioProperties.bucket(), objectKey);
        } catch (RuntimeException compensationFailure) {
            log.error("product_media_upload_compensation_failed fileId={}",
                    Long.toUnsignedString(fileId));
        }
    }

    private void failQuietly(long fileId) {
        try {
            lifecycleService.fail(fileId);
        } catch (RuntimeException stateFailure) {
            log.error("product_media_upload_fail_state_update_failed fileId={}",
                    Long.toUnsignedString(fileId));
        }
    }

    private void deleteTemporaryFile(Path temporaryFile, long fileId) {
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException exception) {
            log.warn("product_media_temporary_file_cleanup_failed fileId={}",
                    Long.toUnsignedString(fileId));
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        if (!catalogAuthority.canManageCatalog(actor)) {
            throw denied();
        }
        return actor;
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException invalid(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product media administration is currently unavailable.");
    }

    private ApiException storageUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }

    public record UploadedProductMedia(
            long fileId,
            String originalName,
            String contentType,
            long sizeBytes,
            String sha256,
            String status) {
    }

    private record CopiedFile(long sizeBytes, byte[] sha256, byte[] signature) {
    }
}
