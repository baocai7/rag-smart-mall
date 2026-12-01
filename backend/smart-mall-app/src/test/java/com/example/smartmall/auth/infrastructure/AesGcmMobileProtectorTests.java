// 声明MobileProtector所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 ProtectedMobile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.ProtectedMobile;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 SecureRandom：使用安全随机源、摘要算法及密码学异常。
import java.security.SecureRandom;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;

// 覆盖MobileProtector的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AesGcmMobileProtectorTests {

    // 约定 ENCRYPTION_KEY：MobileProtector使用的固定参数，集中约束 ENCRYPTION_KEY 的取值。
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    // 约定 HMAC_KEY：MobileProtector使用的固定参数，集中约束 HMAC_KEY 的取值。
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 encryptionUsesRandomNonceWhileLookupHashRemainsStable：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void encryptionUsesRandomNonceWhileLookupHashRemainsStable() {
        // 取得手机号密文与查询摘要对象，保存为被测加解密组件供后续使用。
        AesGcmMobileProtector protector = new AesGcmMobileProtector(
                // 传入ENCRYPTION_KEY、Value对象、SecureRandom对象，按上方方法或记录构造器的参数顺序绑定。
                ENCRYPTION_KEY, new HmacSha256ValueHasher(HMAC_KEY), new SecureRandom());

        // 取得被测加解密组件经 protect 处理得到的业务值，保存为首次观察到的检索配置供后续使用。
        ProtectedMobile first = protector.protect("13800138000");
        // 取得被测加解密组件经 protect 处理得到的业务值，保存为second供后续使用。
        ProtectedMobile second = protector.protect("13800138000");

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(first.cipherText()).isNotEqualTo(second.cipherText());
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        assertThat(first.lookupHash()).containsExactly(second.lookupHash());
        // 断言集合条数符合当前分页、历史或过滤场景。
        assertThat(first.lookupHash()).hasSize(32);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(new String(first.cipherText(), StandardCharsets.UTF_8))
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .doesNotContain("13800138000");
        // 断言实际值等于预期 "13800138000"，核对当前场景的业务结果。
        assertThat(protector.reveal(first.cipherText())).isEqualTo("13800138000");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证密文内容或用途被篡改时认证校验失败，不返回明文。
    void revealRejectsTamperedCiphertext() {
        // 取得手机号密文与查询摘要对象，保存为被测加解密组件供后续使用。
        AesGcmMobileProtector protector = new AesGcmMobileProtector(
                // 传入ENCRYPTION_KEY、Value对象、SecureRandom对象，按上方方法或记录构造器的参数顺序绑定。
                ENCRYPTION_KEY, new HmacSha256ValueHasher(HMAC_KEY), new SecureRandom());
        // 取得被测加解密组件经 protect 处理得到的业务值，保存为用于篡改测试的密文字节副本供后续使用。
        byte[] tampered = protector.protect("13800138000").cipherText();
        // 翻转密文中的一个比特模拟篡改，后续应验证 GCM 认证失败。
        tampered[tampered.length - 1] ^= 1;

        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> protector.reveal(tampered))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(IllegalStateException.class)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .hasMessage("Unable to reveal mobile data");
    }

    // base64。
    private static String base64(String value) {
        // 返回UTF-8 编码的文本字节。
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
