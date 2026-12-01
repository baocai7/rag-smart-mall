// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 KeyPair，用于密码学随机数及密钥处理。
import java.security.KeyPair;
// 引入 KeyPairGenerator，用于密码学随机数及密钥处理。
import java.security.KeyPairGenerator;
// 引入 NoSuchAlgorithmException，用于密码学随机数及密钥处理。
import java.security.NoSuchAlgorithmException;
// 引入 Base64，用于集合、空值包装或通用工具。
import java.util.Base64;

// 在测试进程中生成 RSA 密钥对，提供签名测试使用的 Base64 编码。
public final class JwtTestKeys {

    // 定义 KEY_PAIR 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final KeyPair KEY_PAIR = generateKeyPair();

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private JwtTestKeys() {
    }

    // 返回测试进程生成的 PKCS#8 私钥 Base64 编码。
    public static String privateKey() {
        // 返回 `Base64.getEncoder().encodeToString(KEY_PAIR.getPrivate().getEncoded())`，作为当前方法的处理结果。
        return Base64.getEncoder().encodeToString(KEY_PAIR.getPrivate().getEncoded());
    }

    // 返回测试进程生成的 X.509 公钥 Base64 编码。
    public static String publicKey() {
        // 返回 `Base64.getEncoder().encodeToString(KEY_PAIR.getPublic().getEncoded())`，作为当前方法的处理结果。
        return Base64.getEncoder().encodeToString(KEY_PAIR.getPublic().getEncoded());
    }

    // 在测试进程中生成 RSA 密钥对，供签名和验签测试使用。
    private static KeyPair generateKeyPair() {
        // 集中处理下方可能失败的操作，异常由后面的 catch 分支转换。
        try {
            // 计算generator（KeyPairGenerator）：`KeyPairGenerator.getInstance("RSA")`。
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            // 通过 `generator.initialize(2048)` 完成当前依赖调用或数据转换。
            generator.initialize(2048);
            // 返回 `generator.generateKeyPair()`，作为当前方法的处理结果。
            return generator.generateKeyPair();
        // 捕获 NoSuchAlgorithmException exception，进入下方统一转换或资源处理逻辑。
        } catch (NoSuchAlgorithmException exception) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("RSA is unavailable", exception);
        }
    }
}
