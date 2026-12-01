// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
public record UpdateUserProfileCommand(long userId, String nickname, long expectedVersion) {
}
