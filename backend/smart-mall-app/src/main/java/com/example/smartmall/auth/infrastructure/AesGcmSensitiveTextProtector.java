// 声明按字段用途保护的敏感文本所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 SensitiveTextProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextProtector;
// 引入 SensitiveTextPurpose：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
// 引入 ByteBuffer：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.ByteBuffer;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 GeneralSecurityException：使用安全随机源、摘要算法及密码学异常。
import java.security.GeneralSecurityException;
// 引入 SecureRandom：使用安全随机源、摘要算法及密码学异常。
import java.security.SecureRandom;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 AEADBadTagException：使用认证加密或带密钥摘要算法。
import javax.crypto.AEADBadTagException;
// 引入 Cipher：使用认证加密或带密钥摘要算法。
import javax.crypto.Cipher;
// 引入 GCMParameterSpec：使用认证加密或带密钥摘要算法。
import javax.crypto.spec.GCMParameterSpec;
// 引入 SecretKeySpec：使用认证加密或带密钥摘要算法。
import javax.crypto.spec.SecretKeySpec;

// 敏感文本保护：用 AES-GCM 加密，载荷保存版本、nonce 和认证密文；将字段用途绑定为 AAD，防止姓名、电话和地址密文互换。
public final class AesGcmSensitiveTextProtector implements SensitiveTextProtector {

    // 约定 KEY_VERSION：当前密文载荷格式的版本标记。
    private static final byte KEY_VERSION = 1;
    // 约定 NONCE_LENGTH：AES-GCM nonce 的字节数。
    private static final int NONCE_LENGTH = 12;
    // 约定 GCM_TAG_BITS：GCM 认证标签的位数。
    private static final int GCM_TAG_BITS = 128;
    // 约定 AAD_PREFIX：敏感字段附加认证数据的命名空间。
    private static final String AAD_PREFIX = "smart-mall:";
    // 约定 AAD_SUFFIX：敏感字段附加认证数据的格式版本。
    private static final String AAD_SUFFIX = ":v1";

    // 声明已解码的加密密钥依赖，由构造器注入后供业务使用。
    private final byte[] encryptionKey;
    // 声明密码学安全随机源依赖，由构造器注入后供业务使用。
    private final SecureRandom secureRandom;

    // 通过构造器接收按字段用途保护的敏感文本所需依赖，并保存供后续业务调用。
    public AesGcmSensitiveTextProtector(String encryptionKeyBase64, SecureRandom secureRandom) {
        // 保存已解码的加密密钥依赖或配置，供实例方法复用。
        this.encryptionKey = decodeKey(encryptionKeyBase64);
        // 保存密码学安全随机源依赖或配置，供实例方法复用。
        this.secureRandom = secureRandom;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 加密敏感值，供持久化存储。
    public byte[] protect(SensitiveTextPurpose purpose, String plaintext) {
        // 为本次加密分配固定长度 nonce 缓冲区，随后由安全随机源填充。
        byte[] nonce = new byte[NONCE_LENGTH];
        // 用密码学安全随机源填充 nonce 或令牌字节，避免重复和可预测值。
        secureRandom.nextBytes(nonce);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得使用 AES-GCM、指定 nonce 和字段用途初始化加解密器的结果，保存为加解密器供后续使用。
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, purpose, nonce);
            // 取得UTF-8 编码的文本字节，保存为包含认证标签的加密结果供后续使用。
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            // 按一个版本字节、nonce 字节和带认证标签密文的顺序分配载荷空间。
            return ByteBuffer.allocate(1 + nonce.length + encrypted.length)
                    // 按二进制密文格式追加版本、nonce 或密文字节。
                    .put(KEY_VERSION)
                    // 按二进制密文格式追加版本、nonce 或密文字节。
                    .put(nonce)
                    // 按二进制密文格式追加版本、nonce 或密文字节。
                    .put(encrypted)
                    // 取得组装完成的字节数组。
                    .array();
        // 密码学操作失败时转换为明确的内部状态错误。
        } catch (GeneralSecurityException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Unable to protect sensitive text", exception);
        }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 验证密文认证信息并解密敏感值。
    public String reveal(SensitiveTextPurpose purpose, byte[] protectedValue) {
        // 若密文为空或不足以容纳版本、nonce 和认证标签，进入此分支处理。
        if (protectedValue == null || protectedValue.length <= 1 + NONCE_LENGTH + 16) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Protected sensitive text is malformed");
        }
        // 取得ByteBuffer经 wrap 处理得到的业务值，保存为待解析的密文字节缓冲区供后续使用。
        ByteBuffer payload = ByteBuffer.wrap(protectedValue);
        // 取得待解析的密文字节缓冲区中的get，保存为版本号供后续使用。
        byte version = payload.get();
        // 若密文携带的版本不受当前密钥格式支持，进入此分支处理。
        if (version != KEY_VERSION) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Protected sensitive text uses an unsupported key version");
        }
        // 为密文中保存的 nonce 分配缓冲区，随后从载荷读取原加密时使用的 nonce。
        byte[] nonce = new byte[NONCE_LENGTH];
        // 从版本字节之后读取固定长度 nonce，用于初始化相同的 GCM 解密参数。
        payload.get(nonce);
        // 剩余字节全部属于密文与认证标签，按实际剩余长度分配数组。
        byte[] ciphertext = new byte[payload.remaining()];
        // 从密文缓冲区按存储格式读取 nonce 或认证密文字节。
        payload.get(ciphertext);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得使用 AES-GCM、指定 nonce 和字段用途初始化加解密器的结果，保存为加解密器供后续使用。
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, purpose, nonce);
            // 构造并返回按指定字符集或码点范围构造的字符串，字段按下方实参组织。
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        // 认证标签不匹配表示密文被篡改或用途不符，拒绝返回明文。
        } catch (AEADBadTagException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Protected sensitive text failed authentication", exception);
        // 密码学操作失败时转换为明确的内部状态错误。
        } catch (GeneralSecurityException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Unable to reveal sensitive text", exception);
        }
    }

    // 使用 AES-GCM、指定 nonce 和字段用途初始化加解密器。
    private Cipher cipher(int mode, SensitiveTextPurpose purpose, byte[] nonce)
            // 声明底层数据库或密码学操作可能抛出的受检异常，交由调用方捕获处理。
            throws GeneralSecurityException {
        // 取得按当前业务参数计算或拼接得到的值，保存为加解密器供后续使用。
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        // 将模式、AES 密钥与 GCM 参数绑定到当前加解密器。
        cipher.init(
                // 传入加密或解密模式，对应上方调用或结果构造中的参数。
                mode,
                // 传入SecretKeySpec对象，对应上方调用或结果构造中的参数。
                new SecretKeySpec(encryptionKey, "AES"),
                // 传入GCMParameterSpec对象，对应上方调用或结果构造中的参数。
                new GCMParameterSpec(GCM_TAG_BITS, nonce));
        // 把字段用途写入附加认证数据，阻止不同敏感字段之间交换密文。
        cipher.updateAAD((AAD_PREFIX + purpose.associatedData() + AAD_SUFFIX)
                // 以 UTF-8 将文本编码为字节。
                .getBytes(StandardCharsets.UTF_8));
        // 返回加解密器。
        return cipher;
    }

    // 检查配置值的 Base64 格式和解码后的密钥长度。
    private byte[] decodeKey(String encoded) {
        // 若编码后的数据为空或文本空白，进入此分支处理。
        if (encoded == null || encoded.isBlank()) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("PII_ENCRYPTION_KEY must be configured");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得Base64 编码或解码结果，保存为解码后的数据供后续使用。
            byte[] decoded = Base64.getDecoder().decode(encoded.trim());
            // 若解码后的 AES 密钥不是 32 字节，进入此分支处理。
            if (decoded.length != 32) {
                // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
                throw new IllegalStateException("PII_ENCRYPTION_KEY must decode to exactly 32 bytes");
            }
            // 返回解码后的数据。
            return decoded;
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (IllegalArgumentException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("PII_ENCRYPTION_KEY must be valid Base64", exception);
        }
    }
}
