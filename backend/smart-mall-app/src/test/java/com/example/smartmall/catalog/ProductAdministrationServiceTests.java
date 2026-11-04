package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.AdminProductListCriteria;
import com.example.smartmall.catalog.application.ProductAdministrationService;
import com.example.smartmall.catalog.domain.ManagedProductPage;
import com.example.smartmall.catalog.domain.ManagedProductQuery;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProductAdministrationServiceTests {
    private final ProductAdministrationRepository repository = mock(ProductAdministrationRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final ProductAdministrationService service = new ProductAdministrationService(repository, principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.findPage(any())).thenReturn(new ManagedProductPage(List.of(), 0, 1, 20));
    }

    @Test
    void appliesDefaultsAndNormalizesFilters() {
        service.list(new AdminProductListCriteria(" Alpha ", "12", " on_sale ", null, null));
        verify(repository).findPage(new ManagedProductQuery("Alpha", 12L, ManagedProductQuery.Status.ON_SALE, 1, 20));
    }

    @Test
    void invalidCategoryIdIsRejectedBeforeAuthorization() {
        invalid("not-an-id", null, null, null, null);
    }

    @Test
    void invalidStatusIsRejectedBeforeAuthorization() {
        invalid(null, "ARCHIVED", null, null, null);
    }

    @Test
    void invalidPageIsRejectedBeforeAuthorization() {
        invalid(null, null, "0", null, null);
    }

    @Test
    void invalidSizeIsRejectedBeforeAuthorization() {
        invalid(null, null, null, "101", null);
    }

    @Test
    void oversizedKeywordIsRejectedBeforeAuthorization() {
        invalid(null, null, null, null, "x".repeat(201));
    }

    @Test
    void listThenCurrentGrantRevocationWithholdsPage() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findPage(any())).thenAnswer(i -> {
            after.set(true);
            return new ManagedProductPage(List.of(), 1, 1, 20);
        });
        assertCode(() -> service.list(new AdminProductListCriteria(null, null, null, null, null)),
                ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findDetail(12L)).thenAnswer(i -> {
            after.set(true);
            return Optional.empty();
        });
        assertCode(() -> service.getDetail(12L), ErrorCode.ACCESS_DENIED);
        verify(repository).findDetail(12L);
    }

    private void invalid(String categoryId, String status, String page, String size, String q) {
        assertThatThrownBy(() -> service.list(new AdminProductListCriteria(q, categoryId, status, page, size)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        verify(repository, never()).mayManage(anyLong());
        verify(repository, never()).findPage(any());
        verifyNoInteractions(principals);
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
