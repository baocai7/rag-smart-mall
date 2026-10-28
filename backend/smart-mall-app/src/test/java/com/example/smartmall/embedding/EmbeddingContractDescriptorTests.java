package com.example.smartmall.embedding;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
class EmbeddingContractDescriptorTests {
    EmbeddingContractDescriptor.Contract contract(String key,int retries,String model){return new EmbeddingContractDescriptor(new EmbeddingProperties("http://127.0.0.1:1/v1",key,model,2,Duration.ofSeconds(1),10,retries)).describe("ik_smart");}
    @Test void credentialRotationDoesNotExposeOrChangePublicContract(){var a=contract("synthetic-a",2,"synthetic-model");var b=contract("synthetic-b",2,"synthetic-model");assertThat(a.fingerprint()).isEqualTo(b.fingerprint()).matches("[0-9a-f]{64}");assertThat(a.toString()).doesNotContain("synthetic-a","synthetic-b","127.0.0.1");assertThat(a.maximumAttempts()).isEqualTo(3);}
    @Test void modelAndRetryPolicyChangesInvalidateStoredContract(){var a=contract("synthetic",2,"synthetic-model");assertThat(contract("synthetic",0,"synthetic-model").fingerprint()).isNotEqualTo(a.fingerprint());assertThat(contract("synthetic",2,"different-model").fingerprint()).isNotEqualTo(a.fingerprint());}
}
