package com.example.smartmall.embedding.application;

import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

/** Public configuration identity only; never includes or exposes API credentials. */
@Service
public class EmbeddingContractDescriptor {
    private final EmbeddingProperties properties;
    public EmbeddingContractDescriptor(EmbeddingProperties properties){this.properties=properties;}
    public Contract describe(String analyzer){
        String value=properties.baseUrl()+"\0"+properties.modelName()+"\0"+properties.dimensions()+"\0"+analyzer+"\0"+properties.maxRetries();
        try{return new Contract(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))),properties.dimensions(),properties.maxRetries()+1,properties.configured());}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 is unavailable.");}
    }
    public record Contract(String fingerprint,Integer dimensions,int maximumAttempts,boolean configured) { }
}
