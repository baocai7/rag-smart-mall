package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.auth.infrastructure.HmacSha256ValueHasher;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AssistantRequestFingerprintServiceTests {
    @Test void realHmacIsDeterministicOpaqueAndPurposeSeparated(){
        var hasher=new HmacSha256ValueHasher(Base64.getEncoder().encodeToString("synthetic-hourly-test-hmac-32-key!".getBytes(StandardCharsets.UTF_8)));
        var service=new AssistantRequestFingerprintService(hasher);
        assertThat(service.forGuestPeer("203.0.113.7")).isEqualTo(service.forGuestPeer("203.0.113.7")).isNotEqualTo(service.forGuestPeer("203.0.113.8")).matches("[0-9a-f]{64}").doesNotContain("203.0.113.7");
        assertThat(service.forUser(7)).isEqualTo(service.forUser(7)).isNotEqualTo(service.forUser(8)).isNotEqualTo(service.forGuestPeer("7"));
    }
    @Test void wrongLengthOrMissingDigestIsNeverExposedAsAFingerprint(){
        var hasher=mock(SensitiveValueHasher.class);var service=new AssistantRequestFingerprintService(hasher);
        when(hasher.hash(anyString())).thenReturn(null,new byte[31],new byte[33]);
        for(int i=0;i<3;i++)assertThatThrownBy(()->service.forUser(7)).isInstanceOf(IllegalStateException.class);
        verify(hasher,times(3)).hash("assistant-hourly:user:7");
    }
}
