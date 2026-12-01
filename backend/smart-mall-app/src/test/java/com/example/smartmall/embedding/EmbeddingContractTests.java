package com.example.smartmall.embedding;

// 引入 assertEquals，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 assertThrows，提供断言或替身工具，用于隔离依赖并验证行为。
import static org.junit.jupiter.api.Assertions.assertThrows;

// 引入 EmbeddingDimensionMismatchException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入 EmbeddingModelContract，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingModelContract;
// 引入 EmbeddingVector，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入 EmbeddingProperties，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 OpenAiCompatibleEmbeddingClient，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.infrastructure.OpenAiCompatibleEmbeddingClient;
// 引入 ObjectMapper，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HttpClient，提供时间、集合、数值或传输等基础类型。
import java.net.http.HttpClient;
// 引入 Duration，提供时间、集合、数值或传输等基础类型。
import java.time.Duration;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Test，提供断言或替身工具，用于隔离依赖并验证行为。
import org.junit.jupiter.api.Test;

// 验证向量维数、配置完整性和有限坐标等基础契约，在本地对象层捕获无效输入。
class EmbeddingContractTests {

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证既定 1024 维索引契约拒绝供应商给出的 1536 维结果；名称本身不是当前比较项。
    void dimensionContractRejectsDifferentProviderDimension() {
        // 创建锁定维数为 1024 的既有契约。
        EmbeddingModelContract locked = new EmbeddingModelContract("DASHSCOPE", "text-embedding-v4", 1024);
        // 预期抛出专门的维数不匹配异常，而不是容忍不兼容向量。
        assertThrows(EmbeddingDimensionMismatchException.class,
                // 向契约检查传入 1536 维模型，触发维数差异。
                () -> locked.requireSame(new EmbeddingModelContract("DASHSCOPE", "other", 1536)));
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证地址和密钥缺失时，在网络发送前拒绝向量化。
    void unconfiguredProviderFailsBeforeNetworkCall() {
        // 创建地址与密钥为空的配置，保留有效模型与维数。
        EmbeddingProperties properties = new EmbeddingProperties(
                "", "", "text-embedding-v4", 1024, Duration.ofSeconds(1), 32, 0);
        // 使用可构建但不应发送请求的 HTTP 客户端，并提供不消耗外部预算的测试替身。
        OpenAiCompatibleEmbeddingClient client = new OpenAiCompatibleEmbeddingClient(
                properties, new ObjectMapper(), HttpClient.newHttpClient(), kind -> { });
        // 配置缺失必须抛状态错误，不能进入实际模型请求。
        assertThrows(IllegalStateException.class, () -> client.embed(List.of("商品说明")));
    }

    // 声明独立单元测试，验证下方方法描述的业务场景。
    @Test
    // 验证 NaN 被拒绝，同时正常二维坐标可成功保留。
    void vectorRejectsNonFiniteValues() {
        // 非法坐标必须在领域对象构造时就失败。
        assertThrows(IllegalArgumentException.class,
                // 使用 NaN 坐标触发有限数值检查。
                () -> new EmbeddingVector(0, List.of(Double.NaN)));
        // 正常坐标不会被误拒，返回向量仍包含两个维度。
        assertEquals(2, new EmbeddingVector(0, List.of(0.1, 0.2)).values().size());
    }
}
