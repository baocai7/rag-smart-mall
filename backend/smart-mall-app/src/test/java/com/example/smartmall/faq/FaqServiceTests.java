package com.example.smartmall.faq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.faq.application.FaqService;
import com.example.smartmall.faq.domain.FaqApprovalResult;
import com.example.smartmall.faq.domain.FaqDetail;
import com.example.smartmall.faq.domain.FaqPage;
import com.example.smartmall.faq.domain.FaqRepository;
import com.example.smartmall.faq.domain.FaqSummary;
import com.example.smartmall.faq.domain.FaqVersionSummary;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class FaqServiceTests {
    private final FaqRepository repository = mock(FaqRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final FaqService service = new FaqService(repository, Clock.systemUTC(), new TraceIdGenerator(), principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.findPage(any(), any(), anyInt(), anyInt())).thenReturn(new FaqPage(List.of(), 0, 1, 20));
    }

    @Test
    void normalizesFiltersAndAppliesBoundedPaginationDefaults() {
        service.list(" 8 ", " enabled ", "2", "50");
        verify(repository).findPage(8L, "ENABLED", 2, 50);
        service.list(null, null, null, null);
        verify(repository).findPage(null, null, 1, 20);
    }

    @Test
    void rejectsMalformedFiltersAndOutOfBoundsPaginationBeforeQuery() {
        assertValidation(() -> service.list("0", null, null, null));
        assertValidation(() -> service.list("not-id", null, null, null));
        assertValidation(() -> service.list(null, "DELETED", null, null));
        assertValidation(() -> service.list(null, null, "10001", null));
        assertValidation(() -> service.list(null, null, null, "101"));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.list(null, null, null, null), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).findPage(any(), any(), anyInt(), anyInt());
    }

    @Test
    void currentDatabaseRevocationStopsBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.list(null, null, null, null), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findPage(any(), any(), anyInt(), anyInt());
    }

    @Test
    void listReadThenCurrentGrantRevocationWithholdsPage() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findPage(isNull(), isNull(), anyInt(), anyInt())).thenAnswer(i -> {
            after.set(true);
            return new FaqPage(List.of(), 1, 1, 20);
        });
        assertCode(() -> service.list(null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenIdentityChangeWithholdsPage() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findPage(isNull(), isNull(), anyInt(), anyInt())).thenAnswer(i -> {
            id.set(8);
            return new FaqPage(List.of(), 0, 1, 20);
        });
        assertCode(() -> service.list(null, null, null, null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        assertCode(() -> service.list(null, null, null, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findPage(isNull(), isNull(), anyInt(), anyInt());
    }

    @Test
    void rejectsMalformedDetailIdBeforeQuery() {
        assertValidation(() -> service.detail("0"));
        assertValidation(() -> service.detail("not-id"));
        verify(repository, org.mockito.Mockito.never()).findDetail(anyLong());
    }

    @Test
    void absentAuthenticationStopsDetailBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.detail("8"), ErrorCode.UNAUTHORIZED);
        verify(repository, org.mockito.Mockito.never()).findDetail(anyLong());
    }

    @Test
    void currentDatabaseRevocationStopsDetailBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.detail("8"), ErrorCode.ACCESS_DENIED);
        verify(repository, org.mockito.Mockito.never()).findDetail(anyLong());
    }

    @Test
    void detailReadThenCurrentGrantRevocationWithholdsFaq() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findDetail(8)).thenAnswer(i -> {
            after.set(true);
            return detail(8);
        });
        assertCode(() -> service.detail("8"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findDetail(9)).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
        });
        assertCode(() -> service.detail("9"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void detailReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findDetail(8)).thenReturn(detail(8));
        assertCode(() -> service.detail("8"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findDetail(8);
    }

    @Test
    void rejectsMalformedCreateFieldsBeforeWrite() {
        assertValidation(() -> service.create("0", "Returns", "Can I return it?",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.create(null, " ", "Can I return it?",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.create(null, "Returns", "",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.create(null, "Returns", "Can I return it?",
                " ", null, null, actor()));
        assertValidation(() -> service.create(null, "Returns", "Can I return it?",
                "Yes within seven days.", LocalDateTime.parse("2026-11-02T00:00:00"),
                LocalDateTime.parse("2026-11-01T00:00:00"), actor()));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsCreateBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(this::create, ErrorCode.UNAUTHORIZED);
        verify(repository, never()).productExists(anyLong());
        verify(repository, never()).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsCreateBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(this::create, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).productExists(anyLong());
        verify(repository, never()).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void createWriteThenCurrentGrantRevocationWithholdsFaq() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return detail(1);
                });
        assertCode(this::create, ErrorCode.ACCESS_DENIED);
        verify(repository).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void createWriteThenIdentityChangeWithholdsFaq() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    id.set(8);
                    return detail(1);
                });
        assertCode(this::create, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingCreateProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.productExists(9)).thenAnswer(i -> {
            after.set(true);
            return false;
        });
        assertCode(() -> service.create("9", "Returns", "Can I return it?",
                "Yes within seven days.", null, null, actor()), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void createWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenReturn(detail(1));
        assertCode(this::create, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).create(anyLong(), any(), nullable(Long.class), any(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void rejectsMalformedDraftFieldsBeforeWrite() {
        assertValidation(() -> draft("0", 0));
        assertValidation(() -> draft("not-id", 0));
        assertValidation(() -> service.createDraftVersion("8", -1, "Can I return it?",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.createDraftVersion("8", 0, " ",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.createDraftVersion("8", 0, "Can I return it?",
                "", null, null, actor()));
        assertValidation(() -> service.createDraftVersion("8", 0, "Can I return it?",
                "Yes within seven days.", LocalDateTime.parse("2026-11-02T00:00:00"),
                LocalDateTime.parse("2026-11-01T00:00:00"), actor()));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsDraftBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(this::draft, ErrorCode.UNAUTHORIZED);
        verify(repository, never()).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsDraftBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(this::draft, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void draftWriteThenCurrentGrantRevocationWithholdsFaq() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return detail(8);
                });
        assertCode(this::draft, ErrorCode.ACCESS_DENIED);
        verify(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void draftWriteThenIdentityChangeWithholdsFaq() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    id.set(8);
                    return detail(8);
                });
        assertCode(this::draft, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingDraftFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
                });
        assertCode(() -> draft("9", 0), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void draftWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenReturn(detail(8));
        assertCode(this::draft, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).createDraftVersion(anyLong(), anyInt(), anyLong(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void rejectsMalformedUpdateDraftFieldsBeforeWrite() {
        assertValidation(() -> update("0", "9", 0));
        assertValidation(() -> update("8", "0", 0));
        assertValidation(() -> service.updateDraft("8", "9", -1, "Can I return it?",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.updateDraft("8", "9", 0, " ",
                "Yes within seven days.", null, null, actor()));
        assertValidation(() -> service.updateDraft("8", "9", 0, "Can I return it?",
                "", null, null, actor()));
        assertValidation(() -> service.updateDraft("8", "9", 0, "Can I return it?",
                "Yes within seven days.", LocalDateTime.parse("2026-11-02T00:00:00"),
                LocalDateTime.parse("2026-11-01T00:00:00"), actor()));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsUpdateDraftBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(this::update, ErrorCode.UNAUTHORIZED);
        verify(repository, never()).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsUpdateDraftBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(this::update, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void updateDraftWriteThenCurrentGrantRevocationWithholdsFaq() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return detail(8);
                });
        assertCode(this::update, ErrorCode.ACCESS_DENIED);
        verify(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void updateDraftWriteThenIdentityChangeWithholdsFaq() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    id.set(8);
                    return detail(8);
                });
        assertCode(this::update, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingUpdateDraftFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
                });
        assertCode(() -> update("9", "9", 0), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void updateDraftWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any()))
                .thenReturn(detail(8));
        assertCode(this::update, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).updateDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                nullable(LocalDateTime.class), nullable(LocalDateTime.class), anyLong(), any(), any(), any());
    }

    @Test
    void rejectsMalformedSubmitFieldsBeforeWrite() {
        assertValidation(() -> submit("0", "9", 0));
        assertValidation(() -> submit("8", "0", 0));
        assertValidation(() -> submit("8", "9", -1));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsSubmitBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(this::submit, ErrorCode.UNAUTHORIZED);
        verify(repository, never()).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsSubmitBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(this::submit, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    @Test
    void submitWriteThenCurrentGrantRevocationWithholdsFaq() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return detail(8);
                });
        assertCode(this::submit, ErrorCode.ACCESS_DENIED);
        verify(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    @Test
    void submitWriteThenIdentityChangeWithholdsFaq() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    id.set(8);
                    return detail(8);
                });
        assertCode(this::submit, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingSubmitFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
                });
        assertCode(() -> submit("9", "9", 0), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void submitWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any()))
                .thenReturn(detail(8));
        assertCode(this::submit, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).submit(anyLong(), anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    @Test
    void rejectsMalformedApproveFieldsBeforeWrite() {
        assertValidation(() -> approve("0", "9", 0));
        assertValidation(() -> approve("8", "0", 0));
        assertValidation(() -> approve("8", "9", -1));
        verifyNoInteractions(repository);
    }

    @Test
    void absentAuthenticationStopsApproveBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(this::approve, ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findDetail(anyLong());
        verify(repository, never()).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsApproveBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(this::approve, ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findDetail(anyLong());
        verify(repository, never()).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void approveWriteThenCurrentGrantRevocationWithholdsResult() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findDetail(8)).thenReturn(pending(8, 9));
        when(repository.approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    after.set(true);
                    return approval(8);
                });
        assertCode(this::approve, ErrorCode.ACCESS_DENIED);
        verify(repository).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void approveWriteThenIdentityChangeWithholdsResult() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findDetail(8)).thenReturn(pending(8, 9));
        when(repository.approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()))
                .thenAnswer(i -> {
                    id.set(8);
                    return approval(8);
                });
        assertCode(this::approve, ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingApproveFaqThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findDetail(9)).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "FAQ was not found.");
        });
        assertCode(() -> approve("9", "9", 0), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    @Test
    void approveWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findDetail(8)).thenReturn(pending(8, 9));
        when(repository.approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any()))
                .thenReturn(approval(8));
        assertCode(this::approve, ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).approveAndEnqueue(anyLong(), anyLong(), anyInt(), anyLong(), anyLong(),
                anyLong(), any(), any(), any(), any(), anyLong(), any(), any(), any());
    }

    private CurrentPrincipal actor() {
        return new CurrentPrincipal(7, Set.of("CUSTOMER_SERVICE"), Set.of("faq:manage"));
    }

    private void create() {
        service.create(null, "Returns", "Can I return it?", "Yes within seven days.",
                null, null, actor());
    }

    private void draft() {
        draft("8", 0);
    }

    private void draft(String faqId, int expectedFaqVersion) {
        service.createDraftVersion(faqId, expectedFaqVersion, "Can I return it?",
                "Yes within seven days.", null, null, actor());
    }

    private void update() {
        update("8", "9", 0);
    }

    private void update(String faqId, String versionId, int expectedFaqVersion) {
        service.updateDraft(faqId, versionId, expectedFaqVersion, "Can I return it?",
                "Yes within seven days.", null, null, actor());
    }

    private void submit() {
        submit("8", "9", 0);
    }

    private void submit(String faqId, String versionId, int expectedFaqVersion) {
        service.submit(faqId, versionId, expectedFaqVersion, actor());
    }

    private void approve() {
        approve("8", "9", 0);
    }

    private void approve(String faqId, String versionId, int expectedFaqVersion) {
        service.approve(faqId, versionId, expectedFaqVersion, actor());
    }

    private FaqDetail pending(long faqId, long versionId) {
        return new FaqDetail(new FaqSummary(faqId, "FAQ-"+faqId, null, "Synthetic", "ENABLED", 0,
                null, null, null, LocalDateTime.parse("2026-11-01T00:00:00")),
                List.of(new FaqVersionSummary(versionId, 1, "Can I return it?", "Yes within seven days.",
                        "PENDING_REVIEW", null, null, null, null, null, null, null, 8,
                        null, null, LocalDateTime.parse("2026-11-01T00:00:00"))));
    }

    private FaqApprovalResult approval(long faqId) {
        return new FaqApprovalResult(detail(faqId), 1, 2, 3, "KB1");
    }

    private FaqDetail detail(long id) {
        return new FaqDetail(new FaqSummary(id, "FAQ-"+id, null, "Synthetic", "ENABLED", 0,
                null, null, null, LocalDateTime.parse("2026-11-01T00:00:00")), List.of());
    }

    private void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }

    private void assertValidation(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
