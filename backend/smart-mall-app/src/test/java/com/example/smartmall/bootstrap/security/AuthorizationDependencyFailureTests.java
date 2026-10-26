package com.example.smartmall.bootstrap.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.RbacService;
import com.example.smartmall.bootstrap.web.ApiErrorWriter;
import com.example.smartmall.bootstrap.web.ErrorHttpStatusMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.CannotCreateTransactionException;

class AuthorizationDependencyFailureTests {
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    @ParameterizedTest
    @MethodSource("databaseFailures")
    void databaseFailureAfterJwtValidationGetsSanitizedRetryable503(RuntimeException databaseFailure) throws Exception {
        var rbac = mock(RbacService.class);
        when(rbac.findActiveAuthorization(42L)).thenThrow(databaseFailure);
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "RS256").subject("42").build();
        var failure = catchThrowable(() -> new RbacJwtAuthenticationConverter(rbac).convert(jwt));
        assertThat(failure).isInstanceOf(AuthorizationDependencyUnavailableException.class).hasNoCause();
        var response = new MockHttpServletResponse();
        entryPoint().commence(new MockHttpServletRequest(), response,
                (AuthorizationDependencyUnavailableException) failure);
        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Retry-After")).isEqualTo("1");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(JSON.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("ERR-009");
        assertThat(response.getContentAsString()).doesNotContain("private-host", "synthetic-secret", "jdbc:");
    }

    @Test
    void invalidCredentialsRemain401WithoutRetryingAuthentication() throws Exception {
        var response = new MockHttpServletResponse();
        entryPoint().commence(new MockHttpServletRequest(), response, new BadCredentialsException("invalid"));
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("Retry-After")).isNull();
        assertThat(JSON.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("ERR-004");
    }

    private static Stream<RuntimeException> databaseFailures() {
        String diagnostic = "jdbc:mysql://private-host failed password=synthetic-secret";
        return Stream.of(new DataAccessResourceFailureException(diagnostic),
                new RecoverableDataAccessException(diagnostic), new CannotCreateTransactionException(diagnostic));
    }

    private RestAuthenticationEntryPoint entryPoint() {
        return new RestAuthenticationEntryPoint(new ApiErrorWriter(JSON, new ErrorHttpStatusMapper()));
    }
}
