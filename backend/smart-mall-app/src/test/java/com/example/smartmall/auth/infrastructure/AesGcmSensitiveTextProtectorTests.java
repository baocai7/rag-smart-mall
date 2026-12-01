// 声明SensitiveTextProtector所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 SensitiveTextPurpose：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 SecureRandom：使用安全随机源、摘要算法及密码学异常。
import java.security.SecureRandom;
// 引入 Base64：使用集合、可选值、编码及文本工具。
import java.util.Base64;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;

// 覆盖SensitiveTextProtector的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AesGcmSensitiveTextProtectorTests {

    // 约定 KEY：SensitiveTextProtector使用的固定参数，集中约束 KEY 的取值。
    private static final String KEY = Base64.getEncoder().encodeToString(
            // 传入UTF-8 编码的文本字节，对应上方调用或结果构造中的参数。
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    // 取得，保存为被测加解密组件供后续使用。
    private final AesGcmSensitiveTextProtector protector =
            // 传入按字段用途保护的敏感文本对象，对应上方调用或结果构造中的参数。
            new AesGcmSensitiveTextProtector(KEY, new SecureRandom());

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 roundTripsUnicodeAndUsesRandomNonces：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void roundTripsUnicodeAndUsesRandomNonces() {
        // 取得约定的文本或状态常量，保存为敏感字段明文供后续使用。
        String plaintext = "测试地址一号";

        // 取得被测加解密组件经 protect 处理得到的业务值，保存为首次观察到的检索配置供后续使用。
        byte[] first = protector.protect(SensitiveTextPurpose.ADDRESS_DETAIL, plaintext);
        // 取得被测加解密组件经 protect 处理得到的业务值，保存为second供后续使用。
        byte[] second = protector.protect(SensitiveTextPurpose.ADDRESS_DETAIL, plaintext);

        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(first).isNotEqualTo(second);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(protector.reveal(SensitiveTextPurpose.ADDRESS_DETAIL, first))
                // 断言实际值等于预期 plaintext，核对当前场景的业务结果。
                .isEqualTo(plaintext);
        // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
        assertThat(new String(first, StandardCharsets.UTF_8)).doesNotContain(plaintext);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证密文内容或用途被篡改时认证校验失败，不返回明文。
    void rejectsPurposeSubstitutionAndCiphertextTampering() {
        // 取得被测加解密组件经 protect 处理得到的业务值，保存为带版本和 nonce 的保护数据供后续使用。
        byte[] protectedValue = protector.protect(
                // 传入当前表达式确定的业务值、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                SensitiveTextPurpose.ADDRESS_PHONE, "13800138000");

        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> protector.reveal(
                // 传入当前表达式确定的业务值、带版本和 nonce 的保护数据，按上方方法或记录构造器的参数顺序绑定。
                SensitiveTextPurpose.ADDRESS_RECEIVER, protectedValue))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(IllegalStateException.class)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .hasMessage("Protected sensitive text failed authentication");

        // 翻转密文中的一个比特模拟篡改，后续应验证 GCM 认证失败。
        protectedValue[protectedValue.length - 1] ^= 1;
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(() -> protector.reveal(
                // 传入当前表达式确定的业务值、带版本和 nonce 的保护数据，按上方方法或记录构造器的参数顺序绑定。
                SensitiveTextPurpose.ADDRESS_PHONE, protectedValue))
                // 断言捕获异常或结果属于约定类型。
                .isInstanceOf(IllegalStateException.class)
                // 核对当前结果的内容、数量、类型或错误信息与本场景预期一致。
                .hasMessage("Protected sensitive text failed authentication");
    }
}
