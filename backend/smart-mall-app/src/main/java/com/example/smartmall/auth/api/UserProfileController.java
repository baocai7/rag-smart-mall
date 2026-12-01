// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 UpdateUserProfileCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UpdateUserProfileCommand;
// 引入 UserProfileService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserProfileService;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Valid：声明输入字段和请求的校验约束。
import jakarta.validation.Valid;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PatchMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PatchMapping;
// 引入 RequestBody：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.BASE + "/users/me")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasRole('CUSTOMER')")
// 用户个人资料：接收 HTTP 参数，调用应用服务并构造响应。
public class UserProfileController {

    // 声明profileService依赖，由构造器注入后供业务使用。
    private final UserProfileService profileService;
    // 声明currentPrincipalProvider依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
    public UserProfileController(
            // 接收profileService，供本方法或记录组件使用。
            UserProfileService profileService,
            // 接收currentPrincipalProvider，供本方法或记录组件使用。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存profileService依赖或配置，供实例方法复用。
        this.profileService = profileService;
        // 保存currentPrincipalProvider依赖或配置，供实例方法复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 读取用户个人资料。
    public ResponseEntity<ApiResponse<UserProfileResponse>> get() {
        // 取得UserProfileResponse经 from 处理得到的业务值，保存为用户个人资料响应 DTO供后续使用。
        UserProfileResponse response = UserProfileResponse.from(profileService.get());
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PatchMapping
    // 更新用户个人资料记录。
    public ResponseEntity<ApiResponse<UserProfileResponse>> update(
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody UpdateUserProfileRequest request) {
        // 取得UserProfileResponse经 from 处理得到的业务值，保存为用户个人资料响应 DTO供后续使用。
        UserProfileResponse response = UserProfileResponse.from(profileService.update(
                // 传入用户个人资料对象，对应上方调用或结果构造中的参数。
                new UpdateUserProfileCommand(currentUserId(), request.nickname(), request.version())));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    // 从安全上下文取得本次请求所属用户 ID。
    private long currentUserId() {
        // 取得currentPrincipalProvider中的当前记录或身份，保存为当前认证主体供后续使用。
        CurrentPrincipal principal = currentPrincipalProvider.current()
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        // 返回当前认证主体中的用户 ID。
        return principal.userId();
    }
}
