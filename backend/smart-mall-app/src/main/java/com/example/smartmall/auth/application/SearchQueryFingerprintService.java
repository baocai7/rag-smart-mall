package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.SensitiveValueHasher;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.stereotype.Service;

/** Purpose-separated, non-reversible grouping identifiers; never returns the query or brand text. */
@Service
public class SearchQueryFingerprintService {
    private final SensitiveValueHasher hasher;

    public SearchQueryFingerprintService(SensitiveValueHasher hasher) { this.hasher = hasher; }

    public String query(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return fingerprint("search-query-v1:", normalized);
    }

    public String brand(String text) {
        return text == null ? null : fingerprint("search-brand-v1:", text);
    }

    private String fingerprint(String purpose, String value) {
        return "hmac:v1:" + HexFormat.of().formatHex(hasher.hash(purpose + value));
    }
}
