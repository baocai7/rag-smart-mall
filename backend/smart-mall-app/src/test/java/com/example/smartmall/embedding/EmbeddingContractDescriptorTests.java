package com.example.smartmall.embedding;

// 引入 *，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.assertj.core.api.Assertions.*;
// 引入 EmbeddingContractDescriptor，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
// 引入 EmbeddingProperties，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 Duration，提供时间、集合、数值或传输等基础类型。
import java.time.Duration;
// 引入 Test，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.api.Test;
// 验证公开向量契约对密钥轮换不敏感，而模型或重试策略变化会改变指纹。
class EmbeddingContractDescriptorTests {
    // 使用合成密钥、两维模型和指定重试次数创建测试契约；ik_smart 纳入指纹，无真实网络调用。
    EmbeddingContractDescriptor.Contract contract(String key,int retries,String model){return new EmbeddingContractDescriptor(new EmbeddingProperties("http://127.0.0.1:1/v1",key,model,2,Duration.ofSeconds(1),10,retries)).describe("ik_smart");}
    // 两份配置仅密钥不同：断言指纹相同且为 64 位十六进制；公开描述不含密钥或地址；两次重试对应最多三次尝试。
    @Test void credentialRotationDoesNotExposeOrChangePublicContract(){var a=contract("synthetic-a",2,"synthetic-model");var b=contract("synthetic-b",2,"synthetic-model");assertThat(a.fingerprint()).isEqualTo(b.fingerprint()).matches("[0-9a-f]{64}");assertThat(a.toString()).doesNotContain("synthetic-a","synthetic-b","127.0.0.1");assertThat(a.maximumAttempts()).isEqualTo(3);}
    // 固定其余输入，分别改变重试次数和模型名称，断言两种变更都会使旧契约指纹失效。
    @Test void modelAndRetryPolicyChangesInvalidateStoredContract(){var a=contract("synthetic",2,"synthetic-model");assertThat(contract("synthetic",0,"synthetic-model").fingerprint()).isNotEqualTo(a.fingerprint());assertThat(contract("synthetic",2,"different-model").fingerprint()).isNotEqualTo(a.fingerprint());}
}
