package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RagConversationOwnerResolverTests {

    @Mock
    private CurrentPrincipalProvider principalProvider;

    @Test
    void convertsAuthenticatedPrincipalToUserOwnerWithoutGuestHash() {
        when(principalProvider.current()).thenReturn(Optional.of(
                new CurrentPrincipal(42L, java.util.Set.of("CUSTOMER"), java.util.Set.of())));

        ConversationOwner owner = new RagConversationOwnerResolver(principalProvider)
                .requireAuthenticatedOwner();

        assertThat(owner.userId()).isEqualTo(42L);
        assertThat(owner.isGuest()).isFalse();
        assertThat(owner.guestKeyHash()).isNull();
    }

    @Test
    void rejectsMissingPrincipalWithoutCreatingGuestFallback() {
        when(principalProvider.current()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new RagConversationOwnerResolver(principalProvider)
                .requireAuthenticatedOwner())
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).errorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }
}
