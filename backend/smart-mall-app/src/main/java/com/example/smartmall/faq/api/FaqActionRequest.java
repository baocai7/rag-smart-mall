// 声明FaqAction所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 Min：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Min;
// 引入 NotNull：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotNull;

// 通过构造器接收FaqAction所需依赖，并保存供后续业务调用。
public record FaqActionRequest(@NotNull @Min(0) Integer expectedFaqVersion) {
}
