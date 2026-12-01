// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 UserProfileView：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserProfileView;

// 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
public record UserProfileResponse(
        // 接收记录 ID，供本方法或记录组件使用。
        String id,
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

    // 将业务层对象映射为接口响应。
    public static UserProfileResponse from(UserProfileView view) {
        // 构造并返回用户个人资料对象，字段按下方实参组织。
        return new UserProfileResponse(
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                Long.toUnsignedString(view.id()),
                // 传入view中的规范化用户名，对应上方调用或结果构造中的参数。
                view.username(),
                // 传入view中的昵称，对应上方调用或结果构造中的参数。
                view.nickname(),
                // 传入view中的脱敏后的用户手机号，对应上方调用或结果构造中的参数。
                view.mobileMasked(),
                // 传入view中的状态编码，对应上方调用或结果构造中的参数。
                view.status(),
                // 传入view中的版本号，对应上方调用或结果构造中的参数。
                view.version());
    }
}
