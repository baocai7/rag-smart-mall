package com.example.smartmall.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.ai.application.PromptManagementService;
import com.example.smartmall.ai.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class PromptManagementServiceTests {
    private final PromptManagementRepository repository = mock(PromptManagementRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final CurrentPrincipal admin = new CurrentPrincipal(99L, Set.of("PLATFORM_ADMIN"), Set.of("config:manage"));
    private final PromptManagementService service = new PromptManagementService(repository,
            new ObjectMapper(), Clock.fixed(Instant.parse("2026-10-20T00:00:00Z"), ZoneOffset.UTC),
            new TraceIdGenerator(), principals);

    @BeforeEach
    void setUp() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        when(repository.mayManage(7)).thenReturn(true);
        when(repository.findModelProfiles(nullable(String.class), nullable(String.class))).thenReturn(List.of());
        when(repository.findTemplates(nullable(String.class))).thenReturn(List.of());
        when(repository.findVersions(anyString(), nullable(String.class))).thenReturn(List.of());
    }

    @Test
    void normalizesModelFiltersBeforeQuery() {
        service.models(" chat ", " active ");
        verify(repository).findModelProfiles("CHAT", "ACTIVE");
        service.models(null, null);
        verify(repository).findModelProfiles(null, null);
    }

    @Test
    void rejectsMalformedModelFiltersBeforeQuery() {
        assertValidation(() -> service.models("IMAGE", null));
        assertValidation(() -> service.models(null, "RETIRED"));
        verify(repository, never()).findModelProfiles(nullable(String.class), nullable(String.class));
        verify(repository, never()).mayManage(anyLong());
    }

    @Test
    void absentAuthenticationStopsModelsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.models(null, null), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findModelProfiles(any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsModelsBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.models(null, null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findModelProfiles(any(), any());
    }

    @Test
    void modelsReadThenCurrentGrantRevocationWithholdsProfiles() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findModelProfiles(isNull(), isNull())).thenAnswer(i -> {
            after.set(true);
            return List.of(profile());
        });
        assertCode(() -> service.models(null, null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void modelsReadThenIdentityChangeWithholdsProfiles() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findModelProfiles(isNull(), isNull())).thenAnswer(i -> {
            id.set(8);
            return List.of(profile());
        });
        assertCode(() -> service.models(null, null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void modelsReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findModelProfiles(isNull(), isNull())).thenReturn(List.of(profile()));
        assertCode(() -> service.models(null, null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findModelProfiles(isNull(), isNull());
    }

    @Test
    void normalizesTemplateFiltersBeforeQuery() {
        service.templates(" enabled ");
        verify(repository).findTemplates("ENABLED");
        service.templates(null);
        verify(repository).findTemplates(null);
    }

    @Test
    void rejectsMalformedTemplateFiltersBeforeQuery() {
        assertValidation(() -> service.templates("RETIRED"));
        assertValidation(() -> service.templates("ACTIVE"));
        verify(repository, never()).findTemplates(nullable(String.class));
        verify(repository, never()).mayManage(anyLong());
    }

    @Test
    void absentAuthenticationStopsTemplatesBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.templates(null), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findTemplates(nullable(String.class));
    }

    @Test
    void currentDatabaseRevocationStopsTemplatesBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.templates(null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findTemplates(nullable(String.class));
    }

    @Test
    void templatesReadThenCurrentGrantRevocationWithholdsTemplates() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findTemplates(isNull())).thenAnswer(i -> {
            after.set(true);
            return List.of(template());
        });
        assertCode(() -> service.templates(null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void templatesReadThenIdentityChangeWithholdsTemplates() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findTemplates(isNull())).thenAnswer(i -> {
            id.set(8);
            return List.of(template());
        });
        assertCode(() -> service.templates(null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void templatesReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        assertCode(() -> service.templates(null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findTemplates(isNull());
    }

    @Test
    void normalizesVersionFiltersBeforeQuery() {
        service.versions(" shopping_rag ", " active ");
        verify(repository).findVersions("SHOPPING_RAG", "ACTIVE");
        service.versions("SHOPPING_RAG", null);
        verify(repository).findVersions("SHOPPING_RAG", null);
    }

    @Test
    void rejectsMalformedVersionFiltersBeforeQuery() {
        assertValidation(() -> service.versions(" ", null));
        assertValidation(() -> service.versions("x".repeat(65), null));
        assertValidation(() -> service.versions("SHOPPING_RAG", "ENABLED"));
        verify(repository, never()).findVersions(anyString(), nullable(String.class));
        verify(repository, never()).mayManage(anyLong());
    }

    @Test
    void absentAuthenticationStopsVersionsBeforeQuery() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findVersions(anyString(), nullable(String.class));
    }

    @Test
    void currentDatabaseRevocationStopsVersionsBeforeQuery() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findVersions(anyString(), nullable(String.class));
    }

    @Test
    void versionsReadThenCurrentGrantRevocationWithholdsVersions() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findVersions(eq("SHOPPING_RAG"), isNull())).thenAnswer(i -> {
            after.set(true);
            return List.of(version());
        });
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void versionsReadThenIdentityChangeWithholdsVersions() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findVersions(eq("SHOPPING_RAG"), isNull())).thenAnswer(i -> {
            id.set(8);
            return List.of(version());
        });
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void versionsReadThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findVersions(eq("SHOPPING_RAG"), isNull())).thenReturn(List.of(version()));
        assertCode(() -> service.versions("SHOPPING_RAG", null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).findVersions(eq("SHOPPING_RAG"), isNull());
    }

    @Test
    void createsNextImmutableDraftWithSha256() {
        when(principals.current()).thenReturn(Optional.of(admin));
        when(repository.mayManage(99)).thenReturn(true);
        when(repository.findTemplates(null)).thenReturn(List.of(
                new PromptTemplateSummary(7L, "SHOPPING_RAG", "Shopping", "purpose", "ENABLED", 1, 1L)));
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of(
                new PromptVersion(8L, 7L, "SHOPPING_RAG", 3, "old", "hash", "{}", "ACTIVE", 1L,
                        1L, null, null)));
        PromptVersion created = new PromptVersion(9L, 7L, "SHOPPING_RAG", 4, "new", "x", "{}",
                "DRAFT", 99L, null, null, null);
        when(repository.createDraft(eq(7L), anyLong(), eq(4), eq("new"), anyString(),
                eq("{}"), eq(99L), any(), anyString(), eq("PLATFORM_ADMIN"))).thenReturn(created);

        PromptVersion result = service.createDraft("shopping_rag", "new",
                new ObjectMapper().createObjectNode(), admin);

        assertThat(result).isSameAs(created);
        verify(repository).createDraft(eq(7L), anyLong(), eq(4), eq("new"), anyString(),
                eq("{}"), eq(99L), any(), anyString(), eq("PLATFORM_ADMIN"));
    }

    @Test
    void rejectsMalformedDraftFieldsBeforeWrite() {
        assertValidation(() -> service.createDraft(" ", "body", new ObjectMapper().createObjectNode(), actor()));
        assertValidation(() -> service.createDraft("SHOPPING_RAG", " ", new ObjectMapper().createObjectNode(), actor()));
        verify(repository, never()).findTemplates(nullable(String.class));
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    @Test
    void absentAuthenticationStopsDraftBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).findTemplates(nullable(String.class));
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsDraftBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).findTemplates(nullable(String.class));
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    @Test
    void draftWriteThenCurrentGrantRevocationWithholdsDraft() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of());
        when(repository.createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString())).thenAnswer(i -> {
            after.set(true);
            return version();
        });
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.ACCESS_DENIED);
        verify(repository).createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString());
    }

    @Test
    void draftWriteThenIdentityChangeWithholdsDraft() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of());
        when(repository.createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString())).thenAnswer(i -> {
            id.set(8);
            return version();
        });
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingTemplateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.findTemplates(isNull())).thenAnswer(i -> {
            after.set(true);
            return List.of();
        });
        assertCode(() -> draft("MISSING"), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).createDraft(anyLong(), anyLong(), anyInt(), any(), any(),
                any(), anyLong(), any(), any(), any());
    }

    @Test
    void rejectsMalformedActivateIdBeforeWrite() {
        assertValidation(() -> service.activate("0", actor()));
        assertValidation(() -> service.activate("not-id", actor()));
        verify(repository, never()).activate(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void absentAuthenticationStopsActivateBeforeWrite() {
        when(principals.current()).thenReturn(Optional.empty());
        assertCode(() -> service.activate("8", actor()), ErrorCode.UNAUTHORIZED);
        verify(repository, never()).activate(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void currentDatabaseRevocationStopsActivateBeforeWrite() {
        when(repository.mayManage(7)).thenReturn(false);
        assertCode(() -> service.activate("8", actor()), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).activate(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void activateWriteThenCurrentGrantRevocationWithholdsActivation() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.activate(eq(8L), eq(7L), any(), any(), any())).thenAnswer(i -> {
            after.set(true);
            return version();
        });
        assertCode(() -> service.activate("8", actor()), ErrorCode.ACCESS_DENIED);
        verify(repository).activate(eq(8L), eq(7L), any(), any(), any());
    }

    @Test
    void activateWriteThenIdentityChangeWithholdsActivation() {
        var id = new AtomicLong(7);
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(id.get(), Set.of(), Set.of())));
        when(repository.mayManage(anyLong())).thenReturn(true);
        when(repository.activate(eq(8L), eq(7L), any(), any(), any())).thenAnswer(i -> {
            id.set(8);
            return version();
        });
        assertCode(() -> service.activate("8", actor()), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void missingVersionThenCurrentGrantRevocationIsDeniedNotNotFound() {
        var after = new AtomicBoolean();
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        when(repository.activate(eq(9L), eq(7L), any(), any(), any())).thenAnswer(i -> {
            after.set(true);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Prompt version was not found.");
        });
        assertCode(() -> service.activate("9", actor()), ErrorCode.ACCESS_DENIED);
    }

    @Test
    void activateWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.activate(eq(8L), eq(7L), any(), any(), any())).thenReturn(version());
        assertCode(() -> service.activate("8", actor()), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).activate(eq(8L), eq(7L), any(), any(), any());
    }

    @Test
    void draftWriteThenAuthorizationDependencyFailureIsUnavailable() {
        when(repository.mayManage(7)).thenReturn(true)
                .thenThrow(new DataAccessResourceFailureException("private pool details"));
        when(repository.findTemplates(isNull())).thenReturn(List.of(template()));
        when(repository.findVersions("SHOPPING_RAG", null)).thenReturn(List.of());
        when(repository.createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString())).thenReturn(version());
        assertCode(() -> draft("SHOPPING_RAG"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        verify(repository).createDraft(eq(1L), anyLong(), eq(1), eq("new"), anyString(),
                eq("{}"), eq(7L), any(), anyString(), anyString());
    }

    @Test
    void rejectsArrayVariablesSchema() {
        assertThatThrownBy(() -> service.createDraft("SHOPPING_RAG", "body",
                new ObjectMapper().createArrayNode(), admin))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("variablesSchema");
        verifyNoInteractions(repository);
    }

    private ModelProfile profile() {
        return new ModelProfile(1L, "EXTERNAL_CHAT_DEFAULT", "EXTERNAL_API", "CHAT",
                "configured-chat-model", "model.chat.base_url", null, null, "{}", "ACTIVE", 1);
    }

    private PromptTemplateSummary template() {
        return new PromptTemplateSummary(1L, "SHOPPING_RAG", "Shopping RAG answer",
                "purpose", "ENABLED", 1, 1L);
    }

    private PromptVersion version() {
        return new PromptVersion(1L, 1L, "SHOPPING_RAG", 1, "body", "hash", "{}", "ACTIVE",
                1L, 1L, null, null);
    }

    private CurrentPrincipal actor() {
        return new CurrentPrincipal(7, Set.of(), Set.of());
    }

    private PromptVersion draft(String code) {
        return service.createDraft(code, "new", new ObjectMapper().createObjectNode(), actor());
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
