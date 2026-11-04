package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductMediaIdGenerator;
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository.FileRecord;
import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductMediaWriteService {

    private static final Set<String> EDITABLE_PRODUCT_STATUSES = Set.of("DRAFT", "OFF_SALE");
    private static final Set<String> MEDIA_TYPES = Set.of("IMAGE", "VIDEO", "DOCUMENT");

    private final ProductWriteRepository productRepository;
    private final ProductMediaWriteRepository mediaRepository;
    private final ProductAdministrationRepository administrationRepository;
    private final ProductMediaIdGenerator idGenerator;
    private final CurrentPrincipalProvider principals;

    public ProductMediaWriteService(
            ProductWriteRepository productRepository,
            ProductMediaWriteRepository mediaRepository,
            ProductAdministrationRepository administrationRepository,
            ProductMediaIdGenerator idGenerator,
            CurrentPrincipalProvider principals) {
        this.productRepository = productRepository;
        this.mediaRepository = mediaRepository;
        this.administrationRepository = administrationRepository;
        this.idGenerator = idGenerator;
        this.principals = principals;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedProductDetail create(long productId, CreateProductMediaCommand command) {
        String mediaType = normalizeMediaType(command.mediaType());
        if (command.sortOrder() < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        if (command.main() && !"IMAGE".equals(mediaType)) {
            throw validation("Only an image can be the product main media.");
        }
        String altText = normalizeAltText(command.altText());
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            if (product == null) {
                recheck(actor);
                throw productNotFound();
            }
            if (product.version() != command.expectedProductVersion()) {
                throw conflict("Product was changed by another request.");
            }
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                recheck(actor);
                throw business("Media changes require a DRAFT or OFF_SALE product.");
            }
            FileRecord file = mediaRepository.findActiveProductMediaFile(command.fileId()).orElse(null);
            if (file == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Active product media file was not found.");
            }
            if (!contentTypeMatches(mediaType, file.contentType())) {
                throw validation("mediaType does not match the file content type.");
            }
            if (mediaRepository.existsAssociation(productId, command.fileId())) {
                recheck(actor);
                throw conflict("The file is already associated with this product.");
            }
            try {
                if (command.main()) {
                    mediaRepository.clearMain(productId);
                }
                mediaRepository.insert(
                        idGenerator.nextId(), productId, command.fileId(), mediaType,
                        command.main(), command.sortOrder(), altText);
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            } catch (DuplicateKeyException exception) {
                recheck(actor);
                throw conflict("The product media association or main image conflicts.");
            }
            var created = requireDetail(productId, actor);
            recheck(actor);
            return created;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public ManagedProductDetail replace(
            long productId, long fileId, ReplaceProductMediaCommand command) {
        String mediaType = normalizeMediaType(command.mediaType());
        if (command.sortOrder() < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        if (command.main() && !"IMAGE".equals(mediaType)) {
            throw validation("Only an image can be the product main media.");
        }
        String altText = normalizeAltText(command.altText());
        try {
            long actor = authorize();
            if (actor != command.actorUserId()) {
                throw denied();
            }
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            if (product == null) {
                recheck(actor);
                throw productNotFound();
            }
            if (product.version() != command.expectedProductVersion()) {
                throw conflict("Product was changed by another request.");
            }
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                recheck(actor);
                throw business("Media changes require a DRAFT or OFF_SALE product.");
            }
            if (mediaRepository.findForUpdate(productId, fileId).isEmpty()) {
                recheck(actor);
                throw mediaNotFound();
            }
            FileRecord file = mediaRepository.findActiveProductMediaFile(fileId).orElse(null);
            if (file == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Active product media file was not found.");
            }
            if (!contentTypeMatches(mediaType, file.contentType())) {
                throw validation("mediaType does not match the file content type.");
            }
            try {
                if (command.main()) {
                    mediaRepository.clearMain(productId);
                }
                if (!mediaRepository.update(
                        productId, fileId, mediaType, command.main(), command.sortOrder(), altText)) {
                    throw mediaNotFound();
                }
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            } catch (DuplicateKeyException exception) {
                recheck(actor);
                throw conflict("The product main image conflicts.");
            }
            var updated = requireDetail(productId, actor);
            recheck(actor);
            return updated;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public void delete(long productId, long fileId, long expectedProductVersion, long actorUserId) {
        if (expectedProductVersion < 0) {
            throw validation("productVersion must be greater than or equal to 0.");
        }
        try {
            long actor = authorize();
            if (actor != actorUserId) {
                throw denied();
            }
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            if (product == null) {
                recheck(actor);
                throw productNotFound();
            }
            if (product.version() != expectedProductVersion) {
                throw conflict("Product was changed by another request.");
            }
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                recheck(actor);
                throw business("Media changes require a DRAFT or OFF_SALE product.");
            }
            if (mediaRepository.findForUpdate(productId, fileId).isEmpty()) {
                recheck(actor);
                throw mediaNotFound();
            }
            if (!mediaRepository.delete(productId, fileId)) {
                throw mediaNotFound();
            }
            bumpProduct(productId, expectedProductVersion, actorUserId);
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private NormalizedMedia normalize(
            String rawMediaType,
            boolean main,
            int sortOrder,
            String rawAltText,
            FileRecord file) {
        String mediaType = normalizeMediaType(rawMediaType);
        if (sortOrder < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        if (main && !"IMAGE".equals(mediaType)) {
            throw validation("Only an image can be the product main media.");
        }
        if (!contentTypeMatches(mediaType, file.contentType())) {
            throw validation("mediaType does not match the file content type.");
        }
        return new NormalizedMedia(mediaType, main, sortOrder, normalizeAltText(rawAltText));
    }

    private String normalizeMediaType(String rawMediaType) {
        String mediaType = rawMediaType == null
                ? ""
                : rawMediaType.trim().toUpperCase(Locale.ROOT);
        if (!MEDIA_TYPES.contains(mediaType)) {
            throw validation("mediaType must be IMAGE, VIDEO, or DOCUMENT.");
        }
        return mediaType;
    }

    private String normalizeAltText(String rawAltText) {
        String altText = rawAltText == null ? null : rawAltText.trim();
        if (altText != null && altText.isEmpty()) {
            altText = null;
        }
        if (altText != null && altText.length() > 255) {
            throw validation("altText must not exceed 255 characters.");
        }
        return altText;
    }

    private boolean contentTypeMatches(String mediaType, String rawContentType) {
        String contentType = rawContentType == null
                ? ""
                : rawContentType.trim().toLowerCase(Locale.ROOT);
        return switch (mediaType) {
            case "IMAGE" -> contentType.startsWith("image/");
            case "VIDEO" -> contentType.startsWith("video/");
            case "DOCUMENT" -> "application/pdf".equals(contentType);
            default -> false;
        };
    }

    private void bumpProduct(long productId, long expectedVersion, long actorUserId) {
        if (!productRepository.bumpVersion(productId, expectedVersion, actorUserId)) {
            throw conflict("Product was changed by another request.");
        }
    }

    private ManagedProductDetail requireDetail(long productId) {
        return administrationRepository.findDetail(productId)
                .orElseThrow(this::productNotFound);
    }

    private ManagedProductDetail requireDetail(long productId, long actor) {
        var detail = administrationRepository.findDetail(productId).orElse(null);
        if (detail == null) {
            recheck(actor);
            throw productNotFound();
        }
        return detail;
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        if (!administrationRepository.mayManage(actor)) {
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

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product administration is currently unavailable.");
    }

    private ApiException productNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    private ApiException mediaNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                "Product media association was not found.");
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    private ApiException conflict(String message) {
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    private ApiException business(String message) {
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    private record NormalizedMedia(
            String mediaType, boolean main, int sortOrder, String altText) {
    }
}
