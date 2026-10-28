package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.error.*;
import java.time.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class ProductIndexDiagnosticServiceTests {
    final ProductIndexDiagnosticSnapshotService snapshots=mock(ProductIndexDiagnosticSnapshotService.class);
    final ProductIndexInventory inventory=mock(ProductIndexInventory.class);
    final ProductIndexMetadataReader documents=mock(ProductIndexMetadataReader.class);
    final Instant now=Instant.parse("2026-10-28T05:00:00Z");
    final ProductIndexDiagnosticService service=new ProductIndexDiagnosticService(snapshots,inventory,documents,Clock.fixed(now,ZoneOffset.UTC));
    final ProductSearchIndexContract configured=new ProductSearchIndexContract("diagnostic-tests",1,2);
    final ProductSearchIndexContract active=new ProductSearchIndexContract("diagnostic-tests",3,2);
    final ProductIndexInventory.Observation index=new ProductIndexInventory.Observation(true,"uuid-three",true);

    ProductIndexDiagnosticSnapshotService.Snapshot snapshot(boolean indexable) {
        return new ProductIndexDiagnosticSnapshotService.Snapshot(7,configured,new ProductIndexRoute(3,2,null,null,8),
                new ProductIndexDiagnosticRepository.ProductState(12,4,2,indexable?"ON_SALE":"OFF_SALE",false),indexable,
                LocalDateTime.of(2026,10,27,1,2));
    }
    @BeforeEach void setup() {
        when(snapshots.load(12)).thenReturn(snapshot(true));when(inventory.readGeneration(configured)).thenReturn(3);
        when(inventory.inspect(active)).thenReturn(index);
        when(documents.read(active,12)).thenReturn(new ProductIndexMetadataReader.Observation(true,4L,5L,"ON_SALE",true));
    }
    static Stream<Arguments> comparisons() {return Stream.of(
        Arguments.of(true,false,null,null,null,false,"MISSING_DOCUMENT"),
        Arguments.of(false,false,null,null,null,false,"ABSENT_NOT_INDEXABLE"),
        Arguments.of(true,true,null,null,null,false,"INVALID_DOCUMENT"),
        Arguments.of(true,true,4L,9L,"ON_SALE",true,"VERSION_CONFLICT"),
        Arguments.of(true,true,3L,4L,"ON_SALE",true,"ES_BEHIND"),
        Arguments.of(true,true,5L,6L,"ON_SALE",true,"ES_AHEAD"),
        Arguments.of(true,true,4L,5L,"OFF_SALE",true,"STATE_MISMATCH"),
        Arguments.of(false,true,4L,5L,"OFF_SALE",true,"VERSION_MATCH"));}
    @ParameterizedTest @MethodSource("comparisons")
    void comparesRealDocumentIncludingTombstones(boolean indexable,boolean present,Long source,Long external,
            String status,boolean valid,String expected) {
        when(snapshots.load(12)).thenReturn(snapshot(indexable));
        when(documents.read(active,12)).thenReturn(new ProductIndexMetadataReader.Observation(present,source,external,status,valid));
        assertThat(service.read(12).comparison()).isEqualTo(expected);
    }
    @Test void liveVersionIsIndependentOfSqlConfirmationAndUsesPersistedReadGeneration() {
        var result=service.read(12);assertThat(result.businessVersion()).isEqualTo("4");
        assertThat(result.confirmedProjectionVersion()).isEqualTo("2");assertThat(result.esSourceVersion()).isEqualTo("4");
        assertThat(result.esExternalVersion()).isEqualTo("5");assertThat(result.comparison()).isEqualTo("VERSION_MATCH");
        assertThat(result.activeGeneration()).isEqualTo(3);assertThat(result.observedAt()).isEqualTo(now);
        assertThat(result.lastIncrementalSuccessAt()).isEqualTo(snapshot(true).lastIncrementalSuccessAt());
        verify(snapshots).confirm(snapshot(true));verify(documents).read(active,12);
    }
    @Test void readAliasMismatchCannotBeReportedAsMissing() {
        when(inventory.readGeneration(configured)).thenReturn(1);conflict();verifyNoInteractions(documents);
    }
    @Test void uuidRecreationDuringReadConflicts() {
        when(inventory.inspect(active)).thenReturn(index,new ProductIndexInventory.Observation(true,"new-uuid",true));
        conflict();verify(snapshots,never()).confirm(any());
    }
    @Test void aliasSwitchAfterDocumentReadConflicts() {
        when(inventory.readGeneration(configured)).thenReturn(3,4);conflict();
    }
    @Test void sqlChangeOrRevocationAtFinalReadIsPreserved() {
        doThrow(new ApiException(ErrorCode.ACCESS_DENIED,"revoked")).when(snapshots).confirm(any());
        assertThatThrownBy(()->service.read(12)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    @Test void dependencyFaultIsSanitizedAndNotReportedAsAbsent() {
        when(documents.read(active,12)).thenThrow(new IllegalStateException("private upstream detail"));
        assertThatThrownBy(()->service.read(12)).isInstanceOf(ApiException.class)
                .hasMessage("Product index diagnostic is currently unavailable.");
    }
    private void conflict() {assertThatThrownBy(()->service.read(12)).isInstanceOf(ApiException.class)
            .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
}
