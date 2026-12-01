// 声明登录请求所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 NotBlank：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;

// 通过构造器接收登录请求所需依赖，并保存供后续业务调用。
public record LoginRequest(
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(max = 64)
        // 接收登录账号或账号记录，供本方法或记录组件使用。
        String account,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(max = 64)
        // 接收原始密码参数，供本方法或记录组件使用。
        String password) {
}
