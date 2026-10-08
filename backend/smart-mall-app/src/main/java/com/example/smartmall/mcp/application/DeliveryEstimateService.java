package com.example.smartmall.mcp.application;

import com.example.smartmall.mcp.domain.DeliveryEstimate;
import com.example.smartmall.mcp.domain.DeliveryEstimateCommand;
import com.example.smartmall.mcp.domain.DeliveryEstimateRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class DeliveryEstimateService {

    private static final Pattern REGION_CODE = Pattern.compile("[A-Za-z0-9_-]{1,16}");
    private static final String SOURCE = "MOCK_LOGISTICS";

    private final DeliveryEstimateRepository repository;
    private final Clock clock;

    @Autowired
    public DeliveryEstimateService(DeliveryEstimateRepository repository) {
        this(repository, Clock.systemUTC());
    }

    public DeliveryEstimateService(DeliveryEstimateRepository repository, Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
    }

    public DeliveryEstimate estimate(DeliveryEstimateCommand command) {
        String regionCode = normalizeRegion(command == null ? null : command.regionCode());
        long skuId = command == null ? 0 : command.skuId();
        if (skuId <= 0) {
            throw validation("skuId must be a positive integer.");
        }

        Instant timestamp = clock.instant();
        if (!repository.hasAvailableSkuInRegion(regionCode, skuId)) {
            return new DeliveryEstimate(false, null, null, SOURCE, timestamp);
        }
        LocalDate today = timestamp.atZone(clock.getZone()).toLocalDate();
        return new DeliveryEstimate(true, today.plusDays(1), today.plusDays(3), SOURCE, timestamp);
    }

    private String normalizeRegion(String value) {
        if (value == null) {
            throw validation("regionCode is required.");
        }
        String normalized = value.trim();
        if (!REGION_CODE.matcher(normalized).matches()) {
            throw validation("regionCode must contain 1-16 letters, digits, '_' or '-'.");
        }
        return normalized;
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
