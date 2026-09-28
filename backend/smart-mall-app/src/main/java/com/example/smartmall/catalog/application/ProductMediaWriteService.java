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
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductMediaWriteService {

    private static final Set<String> EDITABLE_PRODUCT_STATUSES = Set.of("DRAFT", "OFF_SALE");
    private static final Set<String> MEDIA_TYPES = Set.of("IMAGE", "VIDEO", "DOCUMENT");

    private final ProductWriteRepository productRepository;
    private final ProductMediaWriteRepository mediaRepository;
    private final ProductAdministrationRepository administrationRepository;
    private final ProductMediaIdGenerator idGenerator;

    public ProductMediaWriteService(
            ProductWriteRepository productRepository,
            ProductMediaWriteRepository mediaRepository,
            ProductAdministrationRepository administrationRepository,
            ProductMediaIdGenerator idGenerator) {
        this.productRepository = productRepository;
        this.mediaRepository = mediaRepository;
        this.administrationRepository = administrationRepository;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public ManagedProductDetail create(long productId, CreateProductMediaCommand command) {
        requireEditableProduct(productId, command.expectedProductVersion());
        FileRecord file = requireFile(command.fileId());
        NormalizedMedia media = normalize(
                command.mediaType(), command.main(), command.sortOrder(), command.altText(), file);
        if (mediaRepository.existsAssociation(productId, command.fileId())) {
            throw conflict("The file is already associated with this product.");
        }
        try {
            if (media.main()) {
                mediaRepository.clearMain(productId);
            }
            mediaRepository.insert(
                    idGenerator.nextId(), productId, command.fileId(), media.mediaType(),
                    media.main(), media.sortOrder(), media.altText());
            bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
        } catch (DuplicateKeyException exception) {
            throw conflict("The product media association or main image conflicts.");
        }
        return requireDetail(productId);
    }

    @Transactional
    public ManagedProductDetail replace(
            long productId, long fileId, ReplaceProductMediaCommand command) {
        requireEditableProduct(productId, command.expectedProductVersion());
        mediaRepository.findForUpdate(productId, fileId)
                .orElseThrow(this::mediaNotFound);
        FileRecord file = requireFile(fileId);
        NormalizedMedia media = normalize(
                command.mediaType(), command.main(), command.sortOrder(), command.altText(), file);
        try {
            if (media.main()) {
                mediaRepository.clearMain(productId);
            }
            if (!mediaRepository.update(
                    productId, fileId, media.mediaType(), media.main(), media.sortOrder(),
                    media.altText())) {
                throw mediaNotFound();
            }
            bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
        } catch (DuplicateKeyException exception) {
            throw conflict("The product main image conflicts.");
        }
        return requireDetail(productId);
    }

    @Transactional
    public void delete(long productId, long fileId, long expectedProductVersion, long actorUserId) {
        requireEditableProduct(productId, expectedProductVersion);
        mediaRepository.findForUpdate(productId, fileId)
                .orElseThrow(this::mediaNotFound);
        if (!mediaRepository.delete(productId, fileId)) {
            throw mediaNotFound();
        }
        bumpProduct(productId, expectedProductVersion, actorUserId);
    }

    private ProductRecord requireEditableProduct(long productId, long expectedVersion) {
        ProductRecord product = productRepository.findForUpdate(productId)
                .orElseThrow(this::productNotFound);
        if (product.version() != expectedVersion) {
            throw conflict("Product was changed by another request.");
        }
        if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
            throw business("Media changes require a DRAFT or OFF_SALE product.");
        }
        return product;
    }

    private FileRecord requireFile(long fileId) {
        return mediaRepository.findActiveProductMediaFile(fileId)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Active product media file was not found."));
    }

    private NormalizedMedia normalize(
            String rawMediaType,
            boolean main,
            int sortOrder,
            String rawAltText,
            FileRecord file) {
        String mediaType = rawMediaType == null
                ? ""
                : rawMediaType.trim().toUpperCase(Locale.ROOT);
        if (!MEDIA_TYPES.contains(mediaType)) {
            throw validation("mediaType must be IMAGE, VIDEO, or DOCUMENT.");
        }
        if (sortOrder < 0) {
            throw validation("sort must be greater than or equal to 0.");
        }
        if (main && !"IMAGE".equals(mediaType)) {
            throw validation("Only an image can be the product main media.");
        }
        if (!contentTypeMatches(mediaType, file.contentType())) {
            throw validation("mediaType does not match the file content type.");
        }
        String altText = rawAltText == null ? null : rawAltText.trim();
        if (altText != null && altText.isEmpty()) {
            altText = null;
        }
        if (altText != null && altText.length() > 255) {
            throw validation("altText must not exceed 255 characters.");
        }
        return new NormalizedMedia(mediaType, main, sortOrder, altText);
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
