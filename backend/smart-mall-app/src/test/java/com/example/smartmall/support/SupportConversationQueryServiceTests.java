package com.example.smartmall.support;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.support.application.SupportConversationQueryService;
import com.example.smartmall.support.domain.SupportConversationPage;
import com.example.smartmall.support.domain.SupportConversationQuery;
import com.example.smartmall.support.domain.SupportConversationRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SupportConversationQueryServiceTests {
    final SupportConversationRepository repository = mock(SupportConversationRepository.class);
    final CurrentPrincipalProvider principals = () -> Optional.of(new CurrentPrincipal(959001, Set.of(), Set.of()));
    final SupportConversationQueryService service = new SupportConversationQueryService(repository, principals);

    @Test
    void normalizesStructuredFiltersAndPreservesUnknownBooleanAsNull() {
        when(repository.canReadCurrent(959001)).thenReturn(true);
        var expected = new SupportConversationQuery(LocalDateTime.parse("2026-10-23T00:00:00"),
                null, "KNOWLEDGE", "NEGATIVE", true, false, "CLOSED", 2, 10);
        var page = new SupportConversationPage(List.of(), 0, 2, 10);
        when(repository.findPage(expected)).thenReturn(page);
        assertThat(service.list("2026-10-23T00:00:00", null, " knowledge ", "negative", "TRUE", "false", "closed", "2", "10")).isEqualTo(page);
        service.list(null, null, null, null, null, null, null, null, null);
        verify(repository).findPage(new SupportConversationQuery(null, null, null, null, null, null, null, 1, 20));
    }

    @Test
    void rejectsInvalidBooleanAndEnumsBeforeReadingDatabase() {
        assertThatThrownBy(() -> service.list(null,null,null,null,"0",null,null,null,null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(null,null,"' OR 1=1",null,null,null,null,null,null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(null,null,null,"NONE",null,null,null,null,null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(null,null,null,null,null,null,"DELETED",null,null)).isInstanceOf(ApiException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidRangesAndUnboundedPaginationBeforeReadingDatabase() {
        assertThatThrownBy(() -> service.list("2026-10-24T00:00:00","2026-10-23T00:00:00",null,null,null,null,null,null,null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list("invalid",null,null,null,null,null,null,null,null)).isInstanceOf(ApiException.class);
        for (String page : List.of("0", "10001", "999999999999999999999")) {
            assertThatThrownBy(() -> service.list(null,null,null,null,null,null,null,page,null)).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> service.list(null,null,null,null,null,null,null,null,"101")).isInstanceOf(ApiException.class);
        verifyNoInteractions(repository);
    }
}
