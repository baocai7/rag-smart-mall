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
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;

@Service
public class KnowledgeSourceQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_PAGE = 10_000;
    private static final int MAX_SIZE = 100;

    private final KnowledgeSourceRepository repository;
    private final KnowledgeSourceDetailRepository detailRepository;
    private final KnowledgeManagementAuthorization authorization;

    public KnowledgeSourceQueryService(KnowledgeSourceRepository repository,
            KnowledgeSourceDetailRepository detailRepository, KnowledgeManagementAuthorization authorization) {
        this.repository = repository;
        this.detailRepository = detailRepository;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeSourceSummary detail(String sourceId) {
        long id = parseRequiredId(sourceId, "sourceId");
        try {
            var actor=authorization.requireManager();
            KnowledgeSourceSummary source = detailRepository.findById(id);
            if (source == null) {
                authorization.recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge source was not found.");
            }
            authorization.recheck(actor);
            return source;
        } catch(DataAccessException | TransactionException exception) {throw KnowledgeManagementAuthorization.unavailable();}
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public KnowledgeSourcePage list(String productId, String status, String page, String size) {
        var query=new KnowledgeSourceQuery(
                parseNullableId(productId, "productId"),
                parseStatus(status),
                parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE),
                parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE));
        try {
            var actor=authorization.requireManager();
            var result=repository.findPage(query);
            authorization.recheck(actor);
            return result;
        } catch(DataAccessException | TransactionException exception) {throw KnowledgeManagementAuthorization.unavailable();}
    }

    private long parseRequiredId(String value, String field) {
        Long id = parseNullableId(value, field);
        if (id == null) throw validation(field + " must be a positive integer within the supported ID range.");
        return id;
    }
    private Long parseNullableId(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            long id = Long.parseUnsignedLong(value.trim());
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException exception) {
            throw validation(field + " must be an unsigned integer within the supported ID range.");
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
