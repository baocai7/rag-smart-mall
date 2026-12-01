// 声明手机号密文与查询摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 MobileProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.MobileProtector;
// 引入 ProtectedMobile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.ProtectedMobile;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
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
// 引入 Cipher：使用认证加密或带密钥摘要算法。
import javax.crypto.Cipher;
// 引入 GCMParameterSpec：使用认证加密或带密钥摘要算法。
import javax.crypto.spec.GCMParameterSpec;
// 引入 SecretKeySpec：使用认证加密或带密钥摘要算法。
import javax.crypto.spec.SecretKeySpec;

// 手机号保护：AES-GCM 密文用于恢复手机号，带密钥摘要用于等值查询；随机 nonce 与固定字段 AAD 保护密文完整性及用途。
public final class AesGcmMobileProtector implements MobileProtector {

    // 约定 KEY_VERSION：当前密文载荷格式的版本标记。
    private static final byte KEY_VERSION = 1;
    // 约定 NONCE_LENGTH：AES-GCM nonce 的字节数。
    private static final int NONCE_LENGTH = 12;
    // 约定 GCM_TAG_BITS：GCM 认证标签的位数。
    private static final int GCM_TAG_BITS = 128;
    // 约定 ASSOCIATED_DATA：将手机号密文绑定到固定字段用途的认证数据。
    private static final byte[] ASSOCIATED_DATA = "sys_user.mobile:v1".getBytes(StandardCharsets.UTF_8);

    // 声明已解码的加密密钥依赖，由构造器注入后供业务使用。
    private final byte[] encryptionKey;
    // 声明lookupHasher依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher lookupHasher;
    // 声明密码学安全随机源依赖，由构造器注入后供业务使用。
    private final SecureRandom secureRandom;

    // 通过构造器接收手机号密文与查询摘要所需依赖，并保存供后续业务调用。
    public AesGcmMobileProtector(
            // 接收Base64 编码的加密密钥参数，供本方法或记录组件使用。
            String encryptionKeyBase64,
            // 接收lookupHasher，供本方法或记录组件使用。
            SensitiveValueHasher lookupHasher,
            // 接收密码学安全随机源，供本方法或记录组件使用。
            SecureRandom secureRandom) {
        // 保存已解码的加密密钥依赖或配置，供实例方法复用。
        this.encryptionKey = decodeKey(encryptionKeyBase64, "PII_ENCRYPTION_KEY", 32, true);
        // 保存lookupHasher依赖或配置，供实例方法复用。
        this.lookupHasher = lookupHasher;
        // 保存密码学安全随机源依赖或配置，供实例方法复用。
        this.secureRandom = secureRandom;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 加密敏感值，供持久化存储。
    public ProtectedMobile protect(String normalizedPhone) {
        // 取得UTF-8 编码的文本字节，保存为敏感字段明文供后续使用。
        byte[] plaintext = normalizedPhone.getBytes(StandardCharsets.UTF_8);
        // 为本次加密分配固定长度 nonce 缓冲区，随后由安全随机源填充。
        byte[] nonce = new byte[NONCE_LENGTH];
        // 用密码学安全随机源填充 nonce 或令牌字节，避免重复和可预测值。
        secureRandom.nextBytes(nonce);

        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得按当前业务参数计算或拼接得到的值，保存为加解密器供后续使用。
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            // 将模式、AES 密钥与 GCM 参数绑定到当前加解密器。
            cipher.init(
                    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                    Cipher.ENCRYPT_MODE,
                    // 传入SecretKeySpec对象，对应上方调用或结果构造中的参数。
                    new SecretKeySpec(encryptionKey, "AES"),
                    // 传入GCMParameterSpec对象，对应上方调用或结果构造中的参数。
                    new GCMParameterSpec(GCM_TAG_BITS, nonce));
            // 把字段用途写入附加认证数据，阻止不同敏感字段之间交换密文。
            cipher.updateAAD(ASSOCIATED_DATA);
            // 取得加解密器经 doFinal 处理得到的业务值，保存为包含认证标签的加密结果供后续使用。
            byte[] encrypted = cipher.doFinal(plaintext);

            // 取得按当前业务参数计算或拼接得到的值，保存为待解析的密文字节缓冲区供后续使用。
            ByteBuffer payload = ByteBuffer.allocate(1 + nonce.length + encrypted.length);
            // 向待解析的密文字节缓冲区建立键与业务值的对应关系。
            payload.put(KEY_VERSION).put(nonce).put(encrypted);

            // 构造并返回带用途隔离的敏感值摘要，字段按下方实参组织。
            return new ProtectedMobile(payload.array(), lookupHasher.hash(normalizedPhone));
        // 密码学操作失败时转换为明确的内部状态错误。
        } catch (GeneralSecurityException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Unable to protect mobile data", exception);
        }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 验证密文认证信息并解密敏感值。
    public String reveal(byte[] cipherText) {
        // 若密文为空或不足以容纳版本、nonce 和认证标签，进入此分支处理。
        if (cipherText == null || cipherText.length <= 1 + NONCE_LENGTH) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Mobile ciphertext is invalid");
        }
        // 取得ByteBuffer经 wrap 处理得到的业务值，保存为待解析的密文字节缓冲区供后续使用。
        ByteBuffer payload = ByteBuffer.wrap(cipherText);
        // 取得待解析的密文字节缓冲区中的get，保存为版本号供后续使用。
        byte version = payload.get();
        // 若密文携带的版本不受当前密钥格式支持，进入此分支处理。
        if (version != KEY_VERSION) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Mobile ciphertext uses an unsupported key version");
        }
        // 为密文中保存的 nonce 分配缓冲区，随后从载荷读取原加密时使用的 nonce。
        byte[] nonce = new byte[NONCE_LENGTH];
        // 从密文缓冲区按存储格式读取 nonce 或认证密文字节。
        payload.get(nonce);
        // 为密文载荷中的剩余字节分配缓冲区，用于读取带认证标签的加密结果。
        byte[] encrypted = new byte[payload.remaining()];
        // 从密文缓冲区按存储格式读取 nonce 或认证密文字节。
        payload.get(encrypted);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得按当前业务参数计算或拼接得到的值，保存为加解密器供后续使用。
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            // 将模式、AES 密钥与 GCM 参数绑定到当前加解密器。
            cipher.init(
                    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                    Cipher.DECRYPT_MODE,
                    // 传入SecretKeySpec对象，对应上方调用或结果构造中的参数。
                    new SecretKeySpec(encryptionKey, "AES"),
                    // 传入GCMParameterSpec对象，对应上方调用或结果构造中的参数。
                    new GCMParameterSpec(GCM_TAG_BITS, nonce));
            // 把字段用途写入附加认证数据，阻止不同敏感字段之间交换密文。
            cipher.updateAAD(ASSOCIATED_DATA);
            // 构造并返回按指定字符集或码点范围构造的字符串，字段按下方实参组织。
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        // 密码学操作失败时转换为明确的内部状态错误。
        } catch (GeneralSecurityException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Unable to reveal mobile data", exception);
        }
    }

    // 检查配置值的 Base64 格式和解码后的密钥长度。
    private byte[] decodeKey(String encoded, String property, int minimumLength, boolean exactLength) {
        // 若编码后的数据为空或文本空白，进入此分支处理。
        if (encoded == null || encoded.isBlank()) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException(property + " must be configured");
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得Base64 编码或解码结果，保存为敏感值摘要密钥供后续使用。
            byte[] key = Base64.getDecoder().decode(encoded.trim());
            // 取得根据exactLength选择当前数据与业务边界比较所得的判定或当前数据与业务边界比较所得的判定，保存为invalid供后续使用。
            boolean invalid = exactLength ? key.length != minimumLength : key.length < minimumLength;
            // 若invalid，进入此分支处理。
            if (invalid) {
                // 取得根据exactLength选择约定的文本或状态常量或约定的文本或状态常量，保存为rule供后续使用。
                String rule = exactLength ? "exactly " : "at least ";
                // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
                throw new IllegalStateException(property + " must decode to " + rule + minimumLength + " bytes");
            }
            // 返回敏感值摘要密钥。
            return key;
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (IllegalArgumentException exception) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException(property + " must be valid Base64", exception);
        }
    }
}
