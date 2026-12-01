// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
public record UserProfileView(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
        // 接收规范化用户名，供本方法或记录组件使用。
        String username,
        // 接收昵称，供本方法或记录组件使用。
        String nickname,
        // 接收脱敏后的用户手机号，供本方法或记录组件使用。
        String mobileMasked,
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收版本号，供本方法或记录组件使用。
        long version) {
}
