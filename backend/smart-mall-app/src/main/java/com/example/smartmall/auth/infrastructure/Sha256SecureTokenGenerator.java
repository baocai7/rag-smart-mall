// 声明安全随机令牌所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 SecureTokenGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SecureTokenGenerator;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest：使用安全随机源、摘要算法及密码学异常。
import java.security.MessageDigest;
// 引入 NoSuchAlgorithmException：使用安全随机源、摘要算法及密码学异常。
import java.security.NoSuchAlgorithmException;
// 引入 SecureRandom：使用安全随机源、摘要算法及密码学异常。
import java.security.SecureRandom;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 Component：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Component;

// 注册可注入的基础设施或后台任务组件。
@Component
// 刷新令牌生成：输出安全随机的 URL 安全文本，以 SHA-256 计算仅用于数据库查找的令牌摘要。
public class Sha256SecureTokenGenerator implements SecureTokenGenerator {

    // 约定 TOKEN_BYTES：安全随机令牌使用的固定参数，集中约束 TOKEN_BYTES 的取值。
    private static final int TOKEN_BYTES = 32;
    // 声明密码学安全随机源依赖，由构造器注入后供业务使用。
    private final SecureRandom secureRandom;

    // 通过构造器接收安全随机令牌所需依赖，并保存供后续业务调用。
    public Sha256SecureTokenGenerator(SecureRandom secureRandom) {
        // 保存密码学安全随机源依赖或配置，供实例方法复用。
        this.secureRandom = secureRandom;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 生成密码学安全随机字节并编码成 URL 安全令牌。
    public String nextToken() {
        // 取得按所需长度新分配的字节缓冲区，保存为当前待校验值供后续使用。
        byte[] value = new byte[TOKEN_BYTES];
        // 用密码学安全随机源填充 nonce 或令牌字节，避免重复和可预测值。
        secureRandom.nextBytes(value);
        // 返回Base64 编码或解码结果。
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 计算令牌或敏感值摘要，供检索和校验使用。
    public byte[] hash(String token) {
        // 若随机令牌或任务领取标识为空或文本空白，进入此分支处理。
        if (token == null || token.isBlank()) {
            // 抛出 IllegalArgumentException，阻止无效数据或失败状态继续处理。
            throw new IllegalArgumentException("Token is required");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 返回SHA-256 摘要计算器。
            return MessageDigest.getInstance("SHA-256")
                    // 对前面构造的字节内容计算 SHA-256 摘要。
                    .digest(token.getBytes(StandardCharsets.US_ASCII));
        // 运行环境缺少要求的摘要算法时立即报错，避免降级为不安全结果。
        } catch (NoSuchAlgorithmException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
