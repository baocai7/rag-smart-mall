package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.catalog.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

class ProductWriteServiceTests {
    final ProductWriteRepository repository=mock(ProductWriteRepository.class);
    final ProductAdministrationRepository reads=mock(ProductAdministrationRepository.class);
    final ProductStatusRepository events=mock(ProductStatusRepository.class);
    final ProductIdGenerator ids=mock(ProductIdGenerator.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final ObjectMapper mapper=new ObjectMapper();
    final ProductWriteService service=new ProductWriteService(repository,reads,ids,mapper,events,new TraceIdGenerator(),Clock.fixed(Instant.parse("2026-10-27T06:00:00Z"),ZoneOffset.UTC),principals);
    final UpdateProductCommand command=new UpdateProductCommand(null,false,null,"New title",false,null,false,null,false,null,false,null,4,7);
    ProductWriteRepository.ProductRecord row(String status,long version){return new ProductWriteRepository.ProductRecord(1,"P-1",2,null,"Old title",null,"[]",null,null,status,version);}
    @BeforeEach void setup(){
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        when(reads.mayManage(7)).thenReturn(true);
        when(repository.findForUpdate(1)).thenReturn(Optional.of(row("ON_SALE",4)));
        when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenReturn(true);
        when(reads.findDetail(1)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        when(reads.findDetail(99)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        when(ids.nextId()).thenReturn(99L);
        when(repository.categoryExists(12)).thenReturn(true);
    }
    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductWriteService.class.getMethod("create", CreateProductCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    @Test void updateUsesShortReadCommittedWriteTransaction() throws Exception {
        var transaction = ProductWriteService.class.getMethod("update", long.class, UpdateProductCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isFalse();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    @Test void liveEditPreservesNullableBrandAndAppendsCurrentVersionEvent()throws Exception{
        service.update(1,command);var event=ArgumentCaptor.forClass(ProductStatusRepository.ProductOutboxEvent.class);var order=inOrder(repository,events);order.verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);order.verify(events).appendOutbox(event.capture());
        assertThat(event.getValue().aggregateVersion()).isEqualTo(5);assertThat(event.getValue().eventType()).isEqualTo("PRODUCT_UPSERT");var body=mapper.readTree(event.getValue().payloadJson());assertThat(body.path("productId").asText()).isEqualTo("1");assertThat(body.path("targetVersion").asLong()).isEqualTo(5);assertThat(body.path("status").asText()).isEqualTo("ON_SALE");
    }
    @Test void draftsAndOffSaleEditsDoNotInventLiveProjectionWork(){for(String status:List.of("DRAFT","OFF_SALE")){when(repository.findForUpdate(1)).thenReturn(Optional.of(row(status,4)));service.update(1,command);}verifyNoInteractions(events);}
    @Test void staleVersionDoesNotUpdateOrEmit(){when(repository.findForUpdate(1)).thenReturn(Optional.of(row("ON_SALE",5)));assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));verify(repository,never()).update(anyLong(),anyLong(),any(),anyString(),any(),any(),any(),any(),anyLong(),anyLong());verifyNoInteractions(events);}
    @Test void rejectedOptimisticWriteCannotQueueAnEvent(){when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenReturn(false);assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class);verifyNoInteractions(events);}
    @Test void outboxFailureBecomesSanitizedUnavailableForTransactionalRollback(){doThrow(new DataIntegrityViolationException("SYNTHETIC_PRIVATE_SQL")).when(events).appendOutbox(any());assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class).hasMessageNotContaining("SYNTHETIC_PRIVATE_SQL").satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));verify(reads,never()).findDetail(anyLong());}
    @Test void invalidProductNoIsRejectedBeforeAuthorization(){invalid("???", "Title");}
    @Test void invalidTitleIsRejectedBeforeAuthorization(){invalid("WRITE_OK", "");}
    @Test void htmlDescriptionIsRejectedBeforeAuthorization(){
        assertThatThrownBy(() -> service.create(new CreateProductCommand("WRITE_OK",12L,null,"Title",null,List.of(),"<script>",null,7)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    @Test void createThenCurrentGrantRevocationRollsBackInsert() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.categoryExists(12)).thenAnswer(i -> { after.set(true); return false; });
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    @Test void actorMismatchIsDeniedBeforeInsert() {
        assertThatThrownBy(() -> service.create(new CreateProductCommand("WRITE_OK",12L,null,"Title",null,List.of(),null,null,8)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    @Test void authorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private SQL");
    }
    @Test void invalidUpdateTitleIsRejectedBeforeAuthorization() {
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(null,false,null,"",false,null,false,null,false,null,false,null,4,7)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }
    @Test void htmlUpdateDescriptionIsRejectedBeforeAuthorization() {
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(null,false,null,null,false,null,false,null,true,"<script>",false,null,4,7)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).findForUpdate(anyLong());
    }
    @Test void updateThenCurrentGrantRevocationRollsBackWrite() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenAnswer(i -> { after.set(true); return true; });
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    @Test void missingUpdateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).update(anyLong(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong(), anyLong());
    }
    @Test void missingUpdateCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.categoryExists(99)).thenAnswer(i -> { after.set(true); return false; });
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(99L,false,null,null,false,null,false,null,false,null,false,null,4,7)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).update(anyLong(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong(), anyLong());
    }
    @Test void updateActorMismatchIsDeniedBeforeLookup() {
        assertThatThrownBy(() -> service.update(1, new UpdateProductCommand(null,false,null,null,false,null,false,null,false,null,false,null,4,8)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).findForUpdate(anyLong());
    }
    @Test void updateAuthorizationDatabaseFailureIsSanitized() {
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private SQL");
        verify(repository, never()).findForUpdate(anyLong());
    }
    @Test void createMissingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); return null; }).when(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        when(reads.findDetail(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    @Test void createMissingDetailWhenStillAuthorizedIsNotFound() {
        when(reads.findDetail(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    @Test void updateMissingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenAnswer(i -> { after.set(true); return true; });
        when(reads.findDetail(1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    @Test void updateMissingDetailWhenStillAuthorizedIsNotFound() {
        when(reads.findDetail(1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    @Test void createFindDetailFailureIsSanitized() {
        when(reads.findDetail(99)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private SQL");
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    @Test void updateFindDetailFailureIsSanitized() {
        when(reads.findDetail(1)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.update(1, command)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private SQL");
        verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);
    }
    @Test void createMissingDetailDoesNotSkipInsert() {
        when(reads.findDetail(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(create())).isInstanceOf(ApiException.class);
        verify(reads).findDetail(99);
    }
    @Test void duplicateProductNoThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.existsProductNo("WRITE_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    @Test void duplicateProductNoWhenStillAuthorizedIsConflict() {
        when(repository.existsProductNo("WRITE_OK", 99L)).thenReturn(true);
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    @Test void duplicateKeyThenCurrentGrantRevocationIsDeniedNotConflict() {
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        doAnswer(i -> { after.set(true); throw new DuplicateKeyException("dup"); }).when(repository)
                .insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        verify(repository).insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
    }
    @Test void duplicateKeyWhenStillAuthorizedIsConflict() {
        doThrow(new DuplicateKeyException("dup")).when(repository)
                .insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    @Test void existsProductNoFailureIsSanitized() {
        when(repository.existsProductNo("WRITE_OK", 99L))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        assertThatThrownBy(() -> service.create(create())).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                .hasMessageNotContaining("private SQL");
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
    @Test void duplicateProductNoDoesNotReadDetail() {
        when(repository.existsProductNo("WRITE_OK", 99L)).thenReturn(true);
        assertThatThrownBy(() -> service.create(create())).isInstanceOf(ApiException.class);
        verify(reads, never()).findDetail(anyLong());
    }
    @Test void duplicateKeyDoesNotReadDetail() {
        doThrow(new DuplicateKeyException("dup")).when(repository)
                .insert(eq(99L), eq("WRITE_OK"), eq(12L), isNull(), eq("Title"), isNull(), anyString(), isNull(), isNull(), eq(7L));
        assertThatThrownBy(() -> service.create(create())).isInstanceOf(ApiException.class);
        verify(reads, never()).findDetail(anyLong());
    }
    private CreateProductCommand create(){return new CreateProductCommand("WRITE_OK",12L,null,"Title",null,List.of(),null,null,7);}
    private void invalid(String productNo, String title) {
        assertThatThrownBy(() -> service.create(new CreateProductCommand(productNo,12L,null,title,null,List.of(),null,null,7)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(reads, never()).mayManage(anyLong());
        verify(repository, never()).insert(anyLong(), anyString(), anyLong(), any(), anyString(), any(), any(), any(), any(), anyLong());
    }
}
