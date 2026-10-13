package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.SensitiveValueHasher;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

/** Exposes a purpose-separated address fingerprint without exposing the HMAC adapter. */
@Service
public class ClientAddressFingerprintService {
    private final SensitiveValueHasher hasher;

    public ClientAddressFingerprintService(SensitiveValueHasher hasher) { this.hasher = hasher; }

    public String forPublicSearch(String clientAddress) {
        return HexFormat.of().formatHex(hasher.hash("public-search-ip:" + clientAddress));
    }
}
