package com.example.smartmall.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.mcp.application.DeliveryEstimateService;
import com.example.smartmall.mcp.domain.DeliveryEstimate;
import com.example.smartmall.mcp.domain.DeliveryEstimateCommand;
import com.example.smartmall.mcp.domain.DeliveryEstimateRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DeliveryEstimateServiceTests {

    private static final Instant NOW = Instant.parse("2026-10-08T08:30:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void availableSkuReturnsBoundedMockWindowAndTimestamp() {
        DeliveryEstimateService service = service((region, skuId) -> region.equals("310000") && skuId == 88020001);

        DeliveryEstimate result = service.estimate(new DeliveryEstimateCommand(" 310000 ", 88020001));

        assertThat(result.serviceable()).isTrue();
        assertThat(result.earliestDate()).hasToString("2026-10-09");
        assertThat(result.latestDate()).hasToString("2026-10-11");
        assertThat(result.source()).isEqualTo("MOCK_LOGISTICS");
        assertThat(result.timestamp()).isEqualTo(NOW);
    }

    @Test
    void unavailableSkuReturnsNoDatesWithoutGuessing() {
        DeliveryEstimateService service = service((region, skuId) -> false);

        DeliveryEstimate result = service.estimate(new DeliveryEstimateCommand("310000", 88020003));

        assertThat(result.serviceable()).isFalse();
        assertThat(result.earliestDate()).isNull();
        assertThat(result.latestDate()).isNull();
        assertThat(result.source()).isEqualTo("MOCK_LOGISTICS");
    }

    @Test
    void malformedInputIsRejectedBeforeRepositoryCall() {
        DeliveryEstimateRepository repository = (region, skuId) -> {
            throw new AssertionError("repository must not be called");
        };
        DeliveryEstimateService service = service(repository);

        assertThatThrownBy(() -> service.estimate(new DeliveryEstimateCommand("310000/../x", 1)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> service.estimate(new DeliveryEstimateCommand("310000", 0)))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    private DeliveryEstimateService service(DeliveryEstimateRepository repository) {
        return new DeliveryEstimateService(repository, CLOCK);
    }
}
