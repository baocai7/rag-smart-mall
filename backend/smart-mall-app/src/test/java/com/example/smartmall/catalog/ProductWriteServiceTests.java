package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.catalog.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

class ProductWriteServiceTests {
    final ProductWriteRepository repository=mock(ProductWriteRepository.class);
    final ProductAdministrationRepository reads=mock(ProductAdministrationRepository.class);
    final ProductStatusRepository events=mock(ProductStatusRepository.class);
    final ObjectMapper mapper=new ObjectMapper();
    final ProductWriteService service=new ProductWriteService(repository,reads,mock(ProductIdGenerator.class),mapper,events,new TraceIdGenerator(),Clock.fixed(Instant.parse("2026-10-27T06:00:00Z"),ZoneOffset.UTC));
    final UpdateProductCommand command=new UpdateProductCommand(null,false,null,"New title",false,null,false,null,false,null,false,null,4,7);
    ProductWriteRepository.ProductRecord row(String status,long version){return new ProductWriteRepository.ProductRecord(1,"P-1",2,null,"Old title",null,"[]",null,null,status,version);}
    @BeforeEach void setup(){when(repository.findForUpdate(1)).thenReturn(Optional.of(row("ON_SALE",4)));when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenReturn(true);when(reads.findDetail(1)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));}
    @Test void liveEditPreservesNullableBrandAndAppendsCurrentVersionEvent()throws Exception{
        service.update(1,command);var event=ArgumentCaptor.forClass(ProductStatusRepository.ProductOutboxEvent.class);var order=inOrder(repository,events);order.verify(repository).update(1,2,null,"New title",null,"[]",null,null,4,7);order.verify(events).appendOutbox(event.capture());
        assertThat(event.getValue().aggregateVersion()).isEqualTo(5);assertThat(event.getValue().eventType()).isEqualTo("PRODUCT_UPSERT");var body=mapper.readTree(event.getValue().payloadJson());assertThat(body.path("productId").asText()).isEqualTo("1");assertThat(body.path("targetVersion").asLong()).isEqualTo(5);assertThat(body.path("status").asText()).isEqualTo("ON_SALE");
    }
    @Test void draftsAndOffSaleEditsDoNotInventLiveProjectionWork(){for(String status:List.of("DRAFT","OFF_SALE")){when(repository.findForUpdate(1)).thenReturn(Optional.of(row(status,4)));service.update(1,command);}verifyNoInteractions(events);}
    @Test void staleVersionDoesNotUpdateOrEmit(){when(repository.findForUpdate(1)).thenReturn(Optional.of(row("ON_SALE",5)));assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));verify(repository,never()).update(anyLong(),anyLong(),any(),anyString(),any(),any(),any(),any(),anyLong(),anyLong());verifyNoInteractions(events);}
    @Test void rejectedOptimisticWriteCannotQueueAnEvent(){when(repository.update(1,2,null,"New title",null,"[]",null,null,4,7)).thenReturn(false);assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class);verifyNoInteractions(events);}
    @Test void outboxFailureBecomesSanitizedUnavailableForTransactionalRollback(){doThrow(new DataIntegrityViolationException("SYNTHETIC_PRIVATE_SQL")).when(events).appendOutbox(any());assertThatThrownBy(()->service.update(1,command)).isInstanceOf(ApiException.class).hasMessageNotContaining("SYNTHETIC_PRIVATE_SQL").satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));verify(reads,never()).findDetail(anyLong());}
}
