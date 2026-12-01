// 声明账号标准化所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Locale：使用集合、可选值、编码及文本工具。
import java.util.Locale;

// 账号标准化：表达领域数据与约束。
public final class AccountNormalizer {

    // 通过构造器接收账号标准化所需依赖，并保存供后续业务调用。
    private AccountNormalizer() {
    }

    // 去除用户名首尾空格，并用 Locale.ROOT 统一成小写。
    public static String username(String value) {
        // 返回去除首尾空白后的文本。
        return value.trim().toLowerCase(Locale.ROOT);
    }

    // 去除手机号首尾空格，保持数字内容不变。
    public static String phone(String value) {
        // 返回当前待校验值中的trim。
        return value.trim();
    }

    // 去除登录账号首尾空格并统一大小写。
    public static String loginAccount(String value) {
        // 返回去除首尾空白后的文本。
        return value.trim().toLowerCase(Locale.ROOT);
    }

    // 判断标准化账号是否符合十一位手机号格式。
    public static boolean isPhone(String normalizedAccount) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return normalizedAccount.matches("^1\\d{10}$");
    }
}
