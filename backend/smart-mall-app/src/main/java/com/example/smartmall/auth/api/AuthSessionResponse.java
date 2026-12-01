// 声明访问令牌与刷新会话所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 IssuedAuthSession：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.IssuedAuthSession;

// 通过构造器接收访问令牌与刷新会话所需依赖，并保存供后续业务调用。
public record AuthSessionResponse(
        // 接收AuthUser响应 DTO，供本方法或记录组件使用。
        AuthUserResponse user,
        // 接收访问令牌，供本方法或记录组件使用。
        String accessToken,
        // 接收tokenType，供本方法或记录组件使用。
        String tokenType,
        // 接收expiresIn，供本方法或记录组件使用。
        long expiresIn,
        // 接收CSRF 校验值，供本方法或记录组件使用。
        String csrfToken) {

    // 约定 BEARER：访问令牌与刷新会话使用的固定参数，集中约束 BEARER 的取值。
    private static final String BEARER = "Bearer";

    // 将业务层对象映射为接口响应。
    public static AuthSessionResponse from(IssuedAuthSession session) {
        // 构造并返回访问令牌与刷新会话对象，字段按下方实参组织。
        return new AuthSessionResponse(
                // 传入AuthUserResponse经 from 处理得到的业务值，对应上方调用或结果构造中的参数。
                AuthUserResponse.from(session.user()),
                // 传入认证会话中的访问令牌，对应上方调用或结果构造中的参数。
                session.accessToken(),
                // 向上方调用传入BEARER。
                BEARER,
                // 传入认证会话中的accessTokenExpiresInSeconds，对应上方调用或结果构造中的参数。
                session.accessTokenExpiresInSeconds(),
                // 传入认证会话中的CSRF 校验值，对应上方调用或结果构造中的参数。
                session.csrfToken());
    }
}
