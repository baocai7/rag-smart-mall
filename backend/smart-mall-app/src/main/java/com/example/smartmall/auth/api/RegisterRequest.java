// 声明注册请求所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 AssertTrue：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.AssertTrue;
// 引入 NotBlank：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 Pattern：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Pattern;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;

// 通过构造器接收注册请求所需依赖，并保存供后续业务调用。
public record RegisterRequest(
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(min = 3, max = 20)
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "must contain only letters, digits, or underscores")
        // 接收规范化用户名，供本方法或记录组件使用。
        String username,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Pattern(regexp = "^1\\d{10}$", message = "must be a valid 11-digit mobile number")
        // 接收手机号，供本方法或记录组件使用。
        String phone,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(min = 8, max = 64)
        // 接收原始密码参数，供本方法或记录组件使用。
        String password,
        // 通过该注解声明框架绑定、测试配置或映射规则。
        @AssertTrue(message = "must be accepted")
        // 接收agree，供本方法或记录组件使用。
        boolean agree) {
}
