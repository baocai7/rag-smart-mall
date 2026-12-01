// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 NotBlank：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 NotNull：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotNull;
// 引入 PositiveOrZero：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.PositiveOrZero;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;

// 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
public record UpdateUserProfileRequest(
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(min = 1, max = 64)
        // 接收昵称，供本方法或记录组件使用。
        String nickname,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotNull
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @PositiveOrZero
        // 接收版本号，供本方法或记录组件使用。
        Long version) {
}
