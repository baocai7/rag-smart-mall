// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 JsonProperty：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.annotation.JsonProperty;
// 引入 NotBlank：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 Pattern：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Pattern;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;

// 通过构造器接收用户收货地址所需依赖，并保存供后续业务调用。
public record CreateUserAddressRequest(
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Size(max = 50) String receiver,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Pattern(regexp = "^1\\d{10}$") String phone,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,16}$") String provinceCode,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,16}$") String cityCode,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{1,16}$") String districtCode,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotBlank @Size(max = 200) String detail,
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(max = 32) String addressLabel,
        // 显式约定 JSON 字段与 Java 组件的映射。
        @JsonProperty("isDefault") boolean defaultAddress) {
}
