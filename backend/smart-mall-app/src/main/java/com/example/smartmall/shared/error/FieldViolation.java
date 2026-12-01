// 声明 com.example.smartmall.shared.error 包，归属统一错误定义。
package com.example.smartmall.shared.error;

// 描述一个字段的校验失败原因，不携带字段原始输入值。
public record FieldViolation(String field, String message) {
}
