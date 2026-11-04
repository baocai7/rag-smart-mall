package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.fulfillment.application.AppendShipmentEventCommand;
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
import com.example.smartmall.fulfillment.application.ShipmentEventResult;
import com.example.smartmall.fulfillment.application.ShipmentEventService;
import com.example.smartmall.fulfillment.domain.FulfillmentClaimRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.LockedShipment;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentEvent;
import com.example.smartmall.fulfillment.domain.FulfillmentShipmentRepository.ShipmentReference;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

class ShipmentEventPrecisionTests {
    private static final Instant MILLISECOND = Instant.parse("2026-10-30T06:00:00.123Z");
    private static final Instant NANOSECOND = Instant.parse("2026-10-30T06:00:00.123456789Z");
    private final FulfillmentShipmentRepository repository = mock(FulfillmentShipmentRepository.class);
    private final FulfillmentClaimRepository warehouses = mock(FulfillmentClaimRepository.class);
    private final FulfillmentIdGenerator ids = mock(FulfillmentIdGenerator.class);
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    private final WarehouseAccessScope scope = new WarehouseAccessScope(7, false);
    private final ShipmentEventService service = new ShipmentEventService(repository, warehouses, ids, authorization);

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void lookupInsertAndFirstResponseShareTheSamePersistableMillisecond(boolean mockLogistics) {
        ready(mockLogistics);

        var result = invoke(mockLogistics, NANOSECOND);

        var inserted = ArgumentCaptor.forClass(ShipmentEvent.class);
        verify(repository).insertShipmentEvent(inserted.capture());
        assertThat(inserted.getValue().eventTime()).isEqualTo(MILLISECOND);
        assertThat(result.event()).isEqualTo(inserted.getValue());
        assertThat(result.replayed()).isFalse();
        assertThat(result.event().source()).isEqualTo(source(mockLogistics));
        verifyLookup(mockLogistics, MILLISECOND, 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void originalRequestAndDifferentFractionsWithinItsMillisecondReplayOneStoredEvent(boolean mockLogistics) {
        ready(mockLogistics);
        var first = invoke(mockLogistics, NANOSECOND);
        // A repository read models the DATETIME(3) value, not the incoming nanoseconds.
        var stored = event(91, MILLISECOND, source(mockLogistics));
        when(repository.findDuplicateShipmentEvent(19, "TRANSIT", MILLISECOND,
                "Synthetic depot", "Synthetic parcel update", true, source(mockLogistics)))
                .thenReturn(Optional.of(stored));

        var originalRetry = invoke(mockLogistics, NANOSECOND);
        var sameMillisecondRetry = invoke(mockLogistics, Instant.parse("2026-10-30T06:00:00.123999999Z"));

        assertThat(first.event()).isEqualTo(stored);
        assertThat(originalRetry.event()).isEqualTo(stored);
        assertThat(sameMillisecondRetry.event()).isEqualTo(stored);
        assertThat(originalRetry.replayed()).isTrue();
        assertThat(sameMillisecondRetry.replayed()).isTrue();
        verify(repository, times(1)).insertShipmentEvent(any());
        verify(ids, times(1)).nextId();
        verifyLookup(mockLogistics, MILLISECOND, 3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void millisecondAlignedInputRemainsUnchanged(boolean mockLogistics) {
        ready(mockLogistics);

        var result = invoke(mockLogistics, MILLISECOND);

        assertThat(result.event().eventTime()).isEqualTo(MILLISECOND);
        verifyLookup(mockLogistics, MILLISECOND, 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void endOfSecondFractionIsTruncatedWithoutRoundingIntoTheNextSecond(boolean mockLogistics) {
        ready(mockLogistics);
        var incoming = Instant.parse("2026-10-30T06:00:00.999999999Z");
        var expected = Instant.parse("2026-10-30T06:00:00.999Z");

        var result = invoke(mockLogistics, incoming);

        assertThat(result.event().eventTime()).isEqualTo(expected);
        verifyLookup(mockLogistics, expected, 1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void distinctEventWithinTheLatestStoredMillisecondDoesNotMoveBackwards(boolean mockLogistics) {
        ready(mockLogistics);
        when(repository.findLatestShipmentEvent(19))
                .thenReturn(Optional.of(previousEvent(source(mockLogistics))));

        var result = invoke(mockLogistics, Instant.parse("2026-10-30T06:00:00.123000001Z"));

        assertThat(result.replayed()).isFalse();
        assertThat(result.event().eventTime()).isEqualTo(MILLISECOND);
        verify(repository).insertShipmentEvent(result.event());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void fractionInPreviousMillisecondStillFailsChronologicalValidation(boolean mockLogistics) {
        ready(mockLogistics);
        when(repository.findLatestShipmentEvent(19))
                .thenReturn(Optional.of(previousEvent(source(mockLogistics))));

        assertThatThrownBy(() -> invoke(mockLogistics, Instant.parse("2026-10-30T06:00:00.122999999Z")))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION));

        verifyLookup(mockLogistics, Instant.parse("2026-10-30T06:00:00.122Z"), 1);
        verify(repository, never()).insertShipmentEvent(any());
        verifyNoInteractions(ids);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void duplicateKeyFallbackUsesTheSameCanonicalTimestamp(boolean mockLogistics) {
        ready(mockLogistics);
        var existing = event(91, MILLISECOND, source(mockLogistics));
        when(repository.findDuplicateShipmentEvent(19, "TRANSIT", MILLISECOND,
                "Synthetic depot", "Synthetic parcel update", true, source(mockLogistics)))
                .thenReturn(Optional.empty(), Optional.of(existing));
        doThrow(new DuplicateKeyException("Synthetic event ID collision."))
                .when(repository).insertShipmentEvent(any());

        var result = invoke(mockLogistics, NANOSECOND);

        assertThat(result.replayed()).isTrue();
        assertThat(result.event()).isEqualTo(existing);
        verifyLookup(mockLogistics, MILLISECOND, 2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void nullTimeIsRejectedBeforeAuthorizationOrPersistence(boolean mockLogistics) {
        assertThatThrownBy(() -> invoke(mockLogistics, null))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));

        verifyNoInteractions(repository, warehouses, ids, authorization);
    }

    private void ready(boolean mockLogistics) {
        if (mockLogistics) {
            when(authorization.requireMockLogisticsScope()).thenReturn(scope);
            when(authorization.recheckMockLogistics(scope)).thenReturn(scope);
        } else {
            when(authorization.requireCurrentScope()).thenReturn(scope);
            when(authorization.recheck(scope)).thenReturn(scope);
        }
        when(warehouses.canAccessWarehouse(scope, 31)).thenReturn(true);
        when(repository.findShipment(19)).thenReturn(Optional.of(new ShipmentReference(19, 23, 31)));
        when(repository.lockShipment(19)).thenReturn(Optional.of(new LockedShipment(19, 23, 31, "SHIPPED", 1)));
        when(repository.findLatestShipmentEvent(anyLong())).thenReturn(Optional.empty());
        when(ids.nextId()).thenReturn(91L);
    }

    private ShipmentEventResult invoke(boolean mockLogistics, Instant eventTime) {
        var command = new AppendShipmentEventCommand("19", "TRANSIT", eventTime,
                "Synthetic depot", "Synthetic parcel update", true);
        return mockLogistics ? service.appendFromMockLogistics(command) : service.append(command);
    }

    private void verifyLookup(boolean mockLogistics, Instant eventTime, int count) {
        verify(repository, times(count)).findDuplicateShipmentEvent(19, "TRANSIT", eventTime,
                "Synthetic depot", "Synthetic parcel update", true, source(mockLogistics));
    }

    private static ShipmentEvent event(long id, Instant eventTime, String source) {
        return new ShipmentEvent(id, 19, "TRANSIT", eventTime,
                "Synthetic depot", "Synthetic parcel update", true, source);
    }

    private static ShipmentEvent previousEvent(String source) {
        return new ShipmentEvent(90, 19, "SHIPPED", MILLISECOND,
                "Synthetic dispatch", "Synthetic parcel dispatched", true, source);
    }

    private static String source(boolean mockLogistics) {
        return mockLogistics ? "MOCK_LOGISTICS" : "MALL";
    }
}
