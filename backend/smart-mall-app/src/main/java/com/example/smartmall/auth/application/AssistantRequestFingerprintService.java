package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.SensitiveValueHasher;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

/** Purpose-separated opaque identities for the assistant hourly ledger. */
@Service
public class AssistantRequestFingerprintService {
    private final SensitiveValueHasher hasher;
    public AssistantRequestFingerprintService(SensitiveValueHasher hasher){this.hasher=hasher;}
    public String forGuestPeer(String peer){return fingerprint("assistant-hourly:guest-peer:"+peer);}
    public String forUser(long userId){return fingerprint("assistant-hourly:user:"+userId);}
    private String fingerprint(String identity){
        byte[] digest=hasher.hash(identity);
        if(digest==null || digest.length!=32)throw new IllegalStateException("Assistant identity fingerprint is unavailable.");
        return HexFormat.of().formatHex(digest);
    }
}
