// 声明账号标准化所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 AccountNormalizer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccountNormalizer;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;

// 覆盖账号标准化的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AccountNormalizerTests {

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 usernameIsTrimmedAndFoldedToLowercase：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void usernameIsTrimmedAndFoldedToLowercase() {
        // 断言实际值等于预期 "alice_01"，核对当前场景的业务结果。
        assertThat(AccountNormalizer.username("  Alice_01  ")).isEqualTo("alice_01");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 phoneIsTrimmedWithoutChangingDigits：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void phoneIsTrimmedWithoutChangingDigits() {
        // 断言实际值等于预期 "13800138000"，核对当前场景的业务结果。
        assertThat(AccountNormalizer.phone(" 13800138000 ")).isEqualTo("13800138000");
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 回归场景 loginAccountNormalizesUsernameAndDetectsPhone：核对实际返回值、持久化状态或依赖交互符合该场景预期。
    void loginAccountNormalizesUsernameAndDetectsPhone() {
        // 断言实际值等于预期 "alice_01"，核对当前场景的业务结果。
        assertThat(AccountNormalizer.loginAccount(" Alice_01 ")).isEqualTo("alice_01");
        // 断言当前业务条件成立。
        assertThat(AccountNormalizer.isPhone("13800138000")).isTrue();
        // 断言当前业务条件不成立。
        assertThat(AccountNormalizer.isPhone("alice_01")).isFalse();
    }
}
