package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.DictionaryService;
import com.example.smartmall.catalog.domain.DictionaryCache;
import com.example.smartmall.catalog.domain.DictionaryDefinition;
import com.example.smartmall.catalog.domain.DictionaryDefinition.DictionaryItem;
import com.example.smartmall.catalog.domain.DictionaryRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DictionaryServiceTests {

    private static final DictionaryDefinition DICTIONARY = new DictionaryDefinition(
            "PRODUCT_STATUS",
            "Product status",
            null,
            List.of(new DictionaryItem("DRAFT", "Draft", 10)));

    @Mock
    private DictionaryRepository repository;

    @Mock
    private DictionaryCache cache;

    @Test
    void cacheHitNormalizesTypeCodeAndSkipsMysql() {
        when(cache.find("PRODUCT_STATUS")).thenReturn(Optional.of(DICTIONARY));
        DictionaryService service = new DictionaryService(repository, cache);

        assertThat(service.get(" product_status ")).isEqualTo(DICTIONARY);

        verify(repository, never()).findEnabledByTypeCode("PRODUCT_STATUS");
    }

    @Test
    void cacheMissLoadsMysqlAndCachesResult() {
        when(cache.find("PRODUCT_STATUS")).thenReturn(Optional.empty());
        when(repository.findEnabledByTypeCode("PRODUCT_STATUS")).thenReturn(Optional.of(DICTIONARY));
        DictionaryService service = new DictionaryService(repository, cache);

        assertThat(service.get("PRODUCT_STATUS")).isEqualTo(DICTIONARY);

        verify(cache).put(DICTIONARY);
    }

    @Test
    void missingDictionaryReturnsStableNotFoundError() {
        when(cache.find("MISSING")).thenReturn(Optional.empty());
        when(repository.findEnabledByTypeCode("MISSING")).thenReturn(Optional.empty());
        DictionaryService service = new DictionaryService(repository, cache);

        assertThatThrownBy(() -> service.get("missing"))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));

        verify(cache, never()).put(org.mockito.ArgumentMatchers.any());
    }
}
