package com.example.smartmall.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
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
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

class SupportConversationAuthorityTests {
    private static final long ACTOR = 959001;
    private static final SupportConversationQuery DEFAULTS = new SupportConversationQuery(
            null, null, null, null, null, null, null, 1, 20);
    private static final SupportConversationPage EMPTY = new SupportConversationPage(List.of(), 0, 1, 20);
    private final SupportConversationRepository repository = mock(SupportConversationRepository.class);
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    private final SupportConversationQueryService service = new SupportConversationQueryService(repository, principals);

    @Test
    void missingIdentityIsUnauthorizedBeforeDatabaseAccess() {
        when(principals.current()).thenReturn(Optional.empty());

        assertCode(this::list, ErrorCode.UNAUTHORIZED);

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void invalidIdentityIsUnauthorizedBeforeDatabaseAccess(long actor) {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(actor,
                Set.of("ADMIN"), Set.of("cs-conversation:read"))));

        assertCode(this::list, ErrorCode.UNAUTHORIZED);

        verifyNoInteractions(repository);
    }

    @Test
    void cachedAdministratorAndPermissionCannotReplaceCurrentDatabaseAuthority() {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR,
                Set.of("ADMIN"), Set.of("cs-conversation:read"))));
        when(repository.canReadCurrent(ACTOR)).thenReturn(false);

        assertCode(this::list, ErrorCode.ACCESS_DENIED);

        verify(repository).canReadCurrent(ACTOR);
        verify(repository, never()).findPage(any());
    }

    @Test
    void currentDatabaseAuthorityUsesSameActorBeforeAndAfterQueryWithoutCachedRoleGate() {
        signIn(Set.of(), Set.of());
        when(repository.canReadCurrent(ACTOR)).thenReturn(true);
        var expected = populatedPage();
        when(repository.findPage(DEFAULTS)).thenReturn(expected);

        assertThat(list()).isSameAs(expected);

        var sequence = inOrder(principals, repository);
        sequence.verify(principals).current();
        sequence.verify(repository).canReadCurrent(ACTOR);
        sequence.verify(repository).findPage(DEFAULTS);
        sequence.verify(repository).canReadCurrent(ACTOR);
        sequence.verifyNoMoreInteractions();
    }

    @Test
    void entryAuthorityDatabaseFailureIsSanitizedDependencyUnavailable() {
        signIn(Set.of("ADMIN"), Set.of("cs-conversation:read"));
        when(repository.canReadCurrent(ACTOR)).thenThrow(databaseFailure());

        assertAuthorityUnavailable(this::list);

        verify(repository).canReadCurrent(ACTOR);
        verify(repository, never()).findPage(any());
    }

    @Test
    void revocationCommittedAfterReadPreventsReturningPopulatedPage() {
        signIn(Set.of(), Set.of());
        when(repository.canReadCurrent(ACTOR)).thenReturn(true, false);
        when(repository.findPage(DEFAULTS)).thenReturn(populatedPage());

        assertCode(this::list, ErrorCode.ACCESS_DENIED);

        verifyAuthorityReadSequence();
    }

    @Test
    void finalAuthorityDatabaseFailurePreventsReturningPopulatedPage() {
        signIn(Set.of(), Set.of());
        when(repository.canReadCurrent(ACTOR)).thenReturn(true).thenThrow(databaseFailure());
        when(repository.findPage(DEFAULTS)).thenReturn(populatedPage());

        assertAuthorityUnavailable(this::list);

        verifyAuthorityReadSequence();
    }

    @Test
    void emptyPageStillRechecksCurrentAuthority() {
        signIn(Set.of(), Set.of());
        when(repository.canReadCurrent(ACTOR)).thenReturn(true);
        when(repository.findPage(DEFAULTS)).thenReturn(EMPTY);

        assertThat(list()).isSameAs(EMPTY);

        verifyAuthorityReadSequence();
    }

    @Test
    void emptyPageDoesNotBypassRevokedAuthority() {
        signIn(Set.of(), Set.of());
        when(repository.canReadCurrent(ACTOR)).thenReturn(true, false);
        when(repository.findPage(DEFAULTS)).thenReturn(EMPTY);

        assertCode(this::list, ErrorCode.ACCESS_DENIED);

        verifyAuthorityReadSequence();
    }

    @Test
    void pageQueryDatabaseFailureRetainsExistingGlobalErrorHandling() {
        signIn(Set.of(), Set.of());
        when(repository.canReadCurrent(ACTOR)).thenReturn(true);
        var failure = databaseFailure();
        when(repository.findPage(DEFAULTS)).thenThrow(failure);

        assertThatThrownBy(this::list).isSameAs(failure);

        verify(repository).canReadCurrent(ACTOR);
        verify(repository).findPage(DEFAULTS);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest(name = "validate {0} before identity or database access")
    @MethodSource("invalidParameters")
    void fullyValidatesOriginalParametersBeforeAnyAuthorityRead(String field, String[] parameters) {
        assertCode(() -> service.list(parameters[0], parameters[1], parameters[2], parameters[3],
                parameters[4], parameters[5], parameters[6], parameters[7], parameters[8]),
                ErrorCode.VALIDATION_FAILED);

        verifyNoInteractions(principals, repository);
    }

    static Stream<Arguments> invalidParameters() {
        return Stream.of(
                Arguments.of("from", new String[] {"yesterday", null, null, null, null, null, null, null, null}),
                Arguments.of("to", new String[] {null, "tomorrow", null, null, null, null, null, null, null}),
                Arguments.of("range", new String[] {"2026-10-24T00:00:00", "2026-10-23T00:00:00", null, null, null, null, null, null, null}),
                Arguments.of("intent", new String[] {null, null, "NONE", null, null, null, null, null, null}),
                Arguments.of("satisfaction", new String[] {null, null, null, "NONE", null, null, null, null, null}),
                Arguments.of("knowledgeHit", new String[] {null, null, null, null, "0", null, null, null, null}),
                Arguments.of("toolFailed", new String[] {null, null, null, null, null, "1", null, null, null}),
                Arguments.of("status", new String[] {null, null, null, null, null, null, "DELETED", null, null}),
                Arguments.of("page", new String[] {null, null, null, null, null, null, null, "10001", null}),
                Arguments.of("size", new String[] {null, null, null, null, null, null, null, null, "101"}));
    }

    @Test
    void queueReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        var transaction = SupportConversationQueryService.class.getMethod("list", String.class, String.class,
                String.class, String.class, String.class, String.class, String.class, String.class, String.class)
                .getAnnotation(Transactional.class);

        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    private void signIn(Set<String> roles, Set<String> permissions) {
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR, roles, permissions)));
    }

    private SupportConversationPage list() {
        return service.list(null, null, null, null, null, null, null, null, null);
    }

    private void verifyAuthorityReadSequence() {
        var sequence = inOrder(repository);
        sequence.verify(repository).canReadCurrent(ACTOR);
        sequence.verify(repository).findPage(DEFAULTS);
        sequence.verify(repository).canReadCurrent(ACTOR);
        sequence.verifyNoMoreInteractions();
    }

    private static SupportConversationPage populatedPage() {
        return new SupportConversationPage(List.of(new SupportConversationPage.Item("SYNTHETIC-959010", "ACTIVE",
                false, LocalDateTime.parse("2026-10-29T01:00:00"), "KNOWLEDGE", "COMPLETED",
                "POSITIVE", true, false)), 1, 1, 20);
    }

    private static DataAccessResourceFailureException databaseFailure() {
        return new DataAccessResourceFailureException("synthetic SQL and connection detail must not escape authorization");
    }

    private static void assertCode(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }

    private static void assertAuthorityUnavailable(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class, exception -> {
            assertThat(exception.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
            assertThat(exception.getMessage())
                    .isEqualTo("Conversation queue authorization is temporarily unavailable.");
        });
    }
}
