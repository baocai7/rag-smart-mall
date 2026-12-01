// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 NotBlank：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收FAQ 问答与审核流程所需依赖，并保存供后续业务调用。
public record CreateFaqRequest(
        // 接收productId，供本方法或记录组件使用。
        String productId,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Size(max = 255) String title,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Size(max = 1000) String question,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Size(max = 60000) String answer,
        // 接收业务生效起点，供本方法或记录组件使用。
        LocalDateTime effectiveFrom,
        // 接收业务生效终点，供本方法或记录组件使用。
        LocalDateTime effectiveTo) {
}
