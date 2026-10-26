package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.application.AuditLogService;
import com.example.smartmall.admin.domain.AuditLogEntry;
import com.example.smartmall.admin.domain.AuditLogQuery;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AuditLogServiceTests {
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final AuditLogService service = new AuditLogService(repository,new ObjectMapper(),new TraceIdGenerator());

    @Test
    void returnsOpaqueCursorOnlyWhenAnotherPageExists(){
        LocalDateTime now=LocalDateTime.of(2026,10,20,1,2,3,123_000_000);
        when(repository.find(any())).thenReturn(List.of(entry(3,now),entry(2,now.minusSeconds(1)),entry(1,now.minusSeconds(2))));
        var page=service.list(null,null,null,null,null,null,null,null,null,"2");
        assertThat(page.items()).hasSize(2);
        assertThat(page.hasMore()).isTrue();
        assertThat(page.nextCursor()).isNotBlank();
        verify(repository).find(org.mockito.ArgumentMatchers.argThat(q -> q.limit()==3));
    }

    @Test
    void rejectsMalformedCursorAndInvalidRangeBeforeQuery(){
        assertThatThrownBy(()->service.list(null,null,null,null,null,null,null,null,"bad","10"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.list(null,null,null,null,null,null,"2026-10-21T00:00:00","2026-10-20T00:00:00",null,null))
                .isInstanceOf(ApiException.class);
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    @Test
    void recordsReasonAndExplicitConfirmationAsAnExportJob(){
        doNothing().when(repository).appendExportRequest(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.eq(7L),org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
        var request=service.requestExport(7,Set.of("PLATFORM_ADMIN"),"Quarterly security review evidence collection",
                "EXPORT AUDIT LOGS",null,null,null,null,null,null,null,null);
        assertThat(Long.parseUnsignedLong(request.requestId())).isPositive();
        assertThat(request.status()).isEqualTo("PENDING");
        verify(repository).appendExportRequest(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.eq(7L),org.mockito.ArgumentMatchers.eq("PLATFORM_ADMIN"),
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.contains("Quarterly security"),
                org.mockito.ArgumentMatchers.matches("[a-f0-9]{64}"));
    }

    @Test
    void rejectsShortExportReason(){
        assertThatThrownBy(()->service.requestExport(7,Set.of(),"too short","EXPORT AUDIT LOGS",null,null,null,null,null,null,null,null))
                .isInstanceOf(ApiException.class);
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    @Test
    void requiresExactHighRiskConfirmation(){
        assertThatThrownBy(()->service.requestExport(7,Set.of(),
                "Quarterly security review evidence collection","EXPORT",null,null,null,null,null,null,null,null))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(()->service.requestExport(7,Set.of(),
                "Quarterly security review evidence collection"," EXPORT AUDIT LOGS ",null,null,null,null,null,null,null,null))
                .isInstanceOf(ApiException.class);
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    private AuditLogEntry entry(long id,LocalDateTime at){return new AuditLogEntry(id,"01ARZ3NDEKTSV4RRFFQ69G5FAV",7L,"PLATFORM_ADMIN","TEST_ACTION","TEST","1","SUCCESS",null,null,at);}
}
