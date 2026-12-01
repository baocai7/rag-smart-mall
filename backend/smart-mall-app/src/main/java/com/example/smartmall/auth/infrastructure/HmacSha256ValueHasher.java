// 声明Value所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 GeneralSecurityException：使用安全随机源、摘要算法及密码学异常。
import java.security.GeneralSecurityException;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 Mac：使用认证加密或带密钥摘要算法。
import javax.crypto.Mac;
// 引入 SecretKeySpec：使用认证加密或带密钥摘要算法。
import javax.crypto.spec.SecretKeySpec;

// 敏感值摘要：对标准化输入计算 HMAC-SHA256，供手机号查询、匿名指纹等场景使用；密钥来自注入参数。
public final class HmacSha256ValueHasher implements SensitiveValueHasher {

    // 声明敏感值摘要密钥依赖，由构造器注入后供业务使用。
    private final byte[] key;

    // 通过构造器接收Value所需依赖，并保存供后续业务调用。
    public HmacSha256ValueHasher(String keyBase64) {
        // 保存敏感值摘要密钥依赖或配置，供实例方法复用。
        this.key = decodeKey(keyBase64);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 计算令牌或敏感值摘要，供检索和校验使用。
    public byte[] hash(String normalizedValue) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得Mac经 getInstance 处理得到的业务值，保存为hmac供后续使用。
            Mac hmac = Mac.getInstance("HmacSHA256");
            // 用已验证长度的密钥初始化 HMAC-SHA256，确保摘要只有持钥方可以计算。
            hmac.init(new SecretKeySpec(key, "HmacSHA256"));
            // 对 UTF-8 标准化输入计算 HMAC-SHA256 摘要并返回字节结果。
            return hmac.doFinal(normalizedValue.getBytes(StandardCharsets.UTF_8));
        // 密码学操作失败时转换为明确的内部状态错误。
        } catch (GeneralSecurityException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Unable to hash sensitive value", exception);
        }
    }

    // 检查配置值的 Base64 格式和解码后的密钥长度。
    private byte[] decodeKey(String encoded) {
        // 若编码后的数据为空或文本空白，进入此分支处理。
        if (encoded == null || encoded.isBlank()) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("PII_HMAC_KEY must be configured");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得Base64 编码或解码结果，保存为解码后的数据供后续使用。
            byte[] decoded = Base64.getDecoder().decode(encoded.trim());
            // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
            if (decoded.length < 32) {
                // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
                throw new IllegalStateException("PII_HMAC_KEY must decode to at least 32 bytes");
            }
            // 返回解码后的数据。
            return decoded;
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (IllegalArgumentException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("PII_HMAC_KEY must be valid Base64", exception);
        }
    }
}
