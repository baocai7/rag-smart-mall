// 声明替换用户角色所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 NotEmpty：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.NotEmpty;
// 引入 Pattern：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Pattern;
// 引入 Size：声明输入字段和请求的校验约束。
import jakarta.validation.constraints.Size;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 通过构造器接收替换用户角色所需依赖，并保存供后续业务调用。
public record ReplaceUserRolesRequest(
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @NotEmpty
        // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
        @Size(max = 20)
        // 向上方调用传入按当前业务参数计算或拼接得到的值。
        Set<@Pattern(regexp = "[A-Z][A-Z0-9_]{0,31}") String> roleCodes) {
}
