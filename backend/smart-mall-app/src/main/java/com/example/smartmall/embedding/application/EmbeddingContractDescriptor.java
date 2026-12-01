package com.example.smartmall.embedding.application;

// 引入 EmbeddingProperties，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
// 引入 StandardCharsets，提供时间、集合、数值或传输等基础类型。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest，提供时间、集合、数值或传输等基础类型。
import java.security.MessageDigest;
// 引入 HexFormat，提供时间、集合、数值或传输等基础类型。
import java.util.HexFormat;
// 引入 Service，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.stereotype.Service;

/** Public configuration identity only; never includes or exposes API credentials. */
// 由 Spring 管理此业务服务，供控制器或其他服务注入。
@Service
// 生成公开的向量配置指纹；包含模型、维数、分词器与重试策略，排除 API 密钥。
public class EmbeddingContractDescriptor {
    // 保存向量模型配置，用于计算索引兼容性描述。
    private final EmbeddingProperties properties;
    // 注入配置对象，构造本身不发起供应商请求。
    public EmbeddingContractDescriptor(EmbeddingProperties properties){this.properties=properties;}
    // 参数 analyzer 是分词器标识；返回用于核对历史索引配置的公开契约。
    public Contract describe(String analyzer){
        // 用空字符分隔各配置项，防止不同字段拼接成相同的指纹输入。
        String value=properties.baseUrl()+"\0"+properties.modelName()+"\0"+properties.dimensions()+"\0"+analyzer+"\0"+properties.maxRetries();
        // 用 UTF-8 和 SHA-256 生成十六进制指纹，同时暴露维数、总尝试次数和配置完整性。
        try{return new Contract(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))),properties.dimensions(),properties.maxRetries()+1,properties.configured());}
        // SHA-256 不可用是运行环境错误，转换为固定异常说明。
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 is unavailable.");}
    }
    // 公开契约只包含摘要和运行边界，不包含基础 URL 或密钥原文。
    // 字段 fingerprint：公开配置摘要，用于判断历史索引契约是否一致。
    // 字段 dimensions：预期向量维数，用于与索引契约核对。
    // 字段 maximumAttempts：首次请求加重试的最大总尝试次数。
    // 字段 configured：必要的供应商配置是否齐全。
    public record Contract(String fingerprint,Integer dimensions,int maximumAttempts,boolean configured) { }
}
