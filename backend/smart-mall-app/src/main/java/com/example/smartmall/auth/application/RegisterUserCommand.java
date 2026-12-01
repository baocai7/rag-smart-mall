// 声明注册用户所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 Objects：使用集合、可选值、编码及文本工具。
import java.util.Objects;

// 通过构造器接收注册用户所需依赖，并保存供后续业务调用。
public record RegisterUserCommand(String username, String phone, String password) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public RegisterUserCommand {
        // 检查记录的必需组件不为空，防止无效命令进入后续业务流程。
        Objects.requireNonNull(username, "username");
        // 检查记录的必需组件不为空，防止无效命令进入后续业务流程。
        Objects.requireNonNull(phone, "phone");
        // 检查记录的必需组件不为空，防止无效命令进入后续业务流程。
        Objects.requireNonNull(password, "password");
    }
}
