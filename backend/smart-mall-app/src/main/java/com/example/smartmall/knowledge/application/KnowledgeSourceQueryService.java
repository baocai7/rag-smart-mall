package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
import com.example.smartmall.knowledge.domain.KnowledgeSourceDetailRepository;
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeSourceQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;

    private final KnowledgeSourceRepository repository;
    private final KnowledgeSourceDetailRepository detailRepository;

    public KnowledgeSourceQueryService(KnowledgeSourceRepository repository,
            KnowledgeSourceDetailRepository detailRepository) {
        this.repository = repository;
        this.detailRepository = detailRepository;
    }

    @Transactional(readOnly = true)
    public KnowledgeSourceSummary detail(String sourceId) {
        Long id = parseNullableId(sourceId);
        if (id == null || id <= 0) {
            throw validation("sourceId must be a positive integer within the supported ID range.");
        }
        KnowledgeSourceSummary source = detailRepository.findById(id);
        if (source == null) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
        }
        return source;
    }

    @Transactional(readOnly = true)
    public KnowledgeSourcePage list(String productId, String status, String page, String size) {
        return repository.findPage(new KnowledgeSourceQuery(
                parseNullableId(productId),
                parseStatus(status),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE)));
    }

    private Long parseNullableId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw validation("productId must be an unsigned integer within the supported ID range.");
        }
    }

    private String parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals("ENABLED") && !normalized.equals("DISABLED")) {
            throw validation("status must be ENABLED or DISABLED.");
        }
        return normalized;
    }

    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int number = Integer.parseInt(value.trim());
            if (number < 1 || number > maximum) {
                throw new NumberFormatException();
            }
            return number;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
