// 声明登录用户所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 通过构造器接收登录用户所需依赖，并保存供后续业务调用。
public record LoginUserCommand(
        // 接收登录账号或账号记录，供本方法或记录组件使用。
        String account,
        // 接收原始密码参数，供本方法或记录组件使用。
        String password,
        // 接收对端连接地址，供本方法或记录组件使用。
        String clientAddress) {
}
