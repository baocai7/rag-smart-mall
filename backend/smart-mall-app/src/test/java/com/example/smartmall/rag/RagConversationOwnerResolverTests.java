package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.auth.application.AuthTokenProperties;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.security.SecureRandom;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith(MockitoExtension.class)
class RagConversationOwnerResolverTests {

    @Mock
    private CurrentPrincipalProvider principalProvider;

    private AuthTokenProperties tokenProperties() {
        return new AuthTokenProperties("issuer", "audience", "kid", Duration.ofMinutes(15),
                Duration.ofDays(30), "refresh", "csrf", false);
    }

    @Test
    void convertsAuthenticatedPrincipalToUserOwnerWithoutGuestHash() {
        when(principalProvider.current()).thenReturn(Optional.of(
                new CurrentPrincipal(42L, java.util.Set.of("CUSTOMER"), java.util.Set.of())));

        ConversationOwner owner = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom())
                .requireAuthenticatedOwner();

        assertThat(owner.userId()).isEqualTo(42L);
        assertThat(owner.isGuest()).isFalse();
        assertThat(owner.guestKeyHash()).isNull();
    }

    @Test
    void rejectsMissingPrincipalWithoutCreatingGuestFallback() {
        when(principalProvider.current()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom())
                .requireAuthenticatedOwner())
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void createsHttpOnlyGuestCookieAndReusesItsHash() {
        when(principalProvider.current()).thenReturn(Optional.empty());
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        var firstRequest = new MockHttpServletRequest();
        var firstResponse = new MockHttpServletResponse();
        ConversationOwner first = resolver.resolve(firstRequest, firstResponse);

        assertThat(first.isGuest()).isTrue();
        String setCookie = firstResponse.getHeader("Set-Cookie");
        assertThat(setCookie).startsWith("rag_guest_key=").contains("HttpOnly").contains("SameSite=Strict")
                .contains("Path=/api/v1/assistant");
        String token = setCookie.substring("rag_guest_key=".length(), setCookie.indexOf(';'));

        var secondRequest = new MockHttpServletRequest();
        secondRequest.setCookies(new Cookie("rag_guest_key", token));
        ConversationOwner second = resolver.resolve(secondRequest, new MockHttpServletResponse());
        assertThat(second).isEqualTo(first);
    }

    @Test
    void rotatesMalformedGuestCookie() {
        when(principalProvider.current()).thenReturn(Optional.empty());
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("rag_guest_key", "bad"));
        var response = new MockHttpServletResponse();

        ConversationOwner owner = resolver.resolve(request, response);

        assertThat(owner.isGuest()).isTrue();
        assertThat(response.getHeader("Set-Cookie")).startsWith("rag_guest_key=");
    }

    @Test
    void authenticatedOwnerTakesPrecedenceOverGuestCookie() {
        when(principalProvider.current()).thenReturn(Optional.of(
                new CurrentPrincipal(42L, java.util.Set.of("CUSTOMER"), java.util.Set.of())));
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("rag_guest_key", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));

        ConversationOwner owner = resolver.resolve(request, new MockHttpServletResponse());

        assertThat(owner.userId()).isEqualTo(42L);
        assertThat(owner.isGuest()).isFalse();
    }

    @Test
    void existingOwnerResolutionRejectsMissingGuestCookieWithoutMintingOne() {
        when(principalProvider.current()).thenReturn(Optional.empty());
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());

        assertThatThrownBy(() -> resolver.resolveExisting(new MockHttpServletRequest()))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        var malformed = new MockHttpServletRequest();
        malformed.setCookies(new Cookie("rag_guest_key", "invalid"));
        assertThatThrownBy(() -> resolver.resolveExisting(malformed))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    void existingOwnerResolutionReusesValidGuestCookie() {
        when(principalProvider.current()).thenReturn(Optional.empty());
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        var firstResponse = new MockHttpServletResponse();
        ConversationOwner created = resolver.resolve(new MockHttpServletRequest(), firstResponse);
        String setCookie = firstResponse.getHeader("Set-Cookie");
        String token = setCookie.substring("rag_guest_key=".length(), setCookie.indexOf(';'));
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("rag_guest_key", token));

        assertThat(resolver.resolveExisting(request)).isEqualTo(created);
    }

    @Test
    void guestOwnerResolutionRequiresGuestCookie() {
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        var firstResponse = new MockHttpServletResponse();
        when(principalProvider.current()).thenReturn(Optional.empty());
        resolver.resolve(new MockHttpServletRequest(), firstResponse);
        String setCookie = firstResponse.getHeader("Set-Cookie");
        String token = setCookie.substring("rag_guest_key=".length(), setCookie.indexOf(';'));
        var request = new MockHttpServletRequest();
        request.setCookies(new Cookie("rag_guest_key", token));

        ConversationOwner owner = resolver.resolveGuestOwner(request);

        assertThat(owner.isGuest()).isTrue();
        assertThat(owner.userId()).isNull();
    }
}
