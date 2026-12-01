// 声明认证接口所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 AuthMeService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthMeService;
// 引入 AuthUserView：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthMeService.AuthUserView;
// 引入 AuthSessionService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthSessionService;
// 引入 AuthWorkflowService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.AuthWorkflowService;
// 引入 InvalidSessionException：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.InvalidSessionException;
// 引入 IssuedAuthSession：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.IssuedAuthSession;
// 引入 LoginUserCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.LoginUserCommand;
// 引入 RegisterUserCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.RegisterUserCommand;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 HttpServletRequest：读取原始 HTTP 请求或写入响应。
import jakarta.servlet.http.HttpServletRequest;
// 引入 HttpServletResponse：读取原始 HTTP 请求或写入响应。
import jakarta.servlet.http.HttpServletResponse;
// 引入 Valid：声明输入字段和请求的校验约束。
import jakarta.validation.Valid;
// 引入 URI，用于本文件的类型声明与实现依赖。
import java.net.URI;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 HttpHeaders：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.HttpHeaders;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PostMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestBody：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.BASE + "/auth")
// 认证接口：接收 HTTP 参数，调用应用服务并构造响应。
public class AuthController {

    // 声明workflowService依赖，由构造器注入后供业务使用。
    private final AuthWorkflowService workflowService;
    // 声明sessionService依赖，由构造器注入后供业务使用。
    private final AuthSessionService sessionService;
    // 声明cookieManager依赖，由构造器注入后供业务使用。
    private final AuthCookieManager cookieManager;
    // 声明authMeService依赖，由构造器注入后供业务使用。
    private final AuthMeService authMeService;

    // 通过构造器接收认证接口所需依赖，并保存供后续业务调用。
    public AuthController(
            // 接收workflowService，供本方法或记录组件使用。
            AuthWorkflowService workflowService,
            // 接收sessionService，供本方法或记录组件使用。
            AuthSessionService sessionService,
            // 接收cookieManager，供本方法或记录组件使用。
            AuthCookieManager cookieManager,
            // 接收authMeService，供本方法或记录组件使用。
            AuthMeService authMeService) {
        // 保存workflowService依赖或配置，供实例方法复用。
        this.workflowService = workflowService;
        // 保存sessionService依赖或配置，供实例方法复用。
        this.sessionService = sessionService;
        // 保存cookieManager依赖或配置，供实例方法复用。
        this.cookieManager = cookieManager;
        // 保存authMeService依赖或配置，供实例方法复用。
        this.authMeService = authMeService;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/register")
    // 校验注册信息，创建用户及默认角色。
    public ResponseEntity<ApiResponse<AuthSessionResponse>> register(
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody RegisterRequest request,
            // 接收原始 HTTP 请求，供本方法或记录组件使用。
            HttpServletRequest httpRequest,
            // 接收原始 HTTP 响应，供本方法或记录组件使用。
            HttpServletResponse httpResponse) {
        // 取得校验注册信息，创建用户及默认角色的结果，保存为认证会话供后续使用。
        IssuedAuthSession session = workflowService.register(
                // 传入注册用户对象，对应上方调用或结果构造中的参数。
                new RegisterUserCommand(request.username(), request.phone(), request.password()),
                // 传入原始 HTTP 请求中的getRemoteAddr，对应上方调用或结果构造中的参数。
                httpRequest.getRemoteAddr(),
                // 传入请求头中的客户端 User-Agent，对应上方调用或结果构造中的参数。
                httpRequest.getHeader(HttpHeaders.USER_AGENT));
        // 写入刷新令牌与 CSRF Cookie。
        cookieManager.write(httpResponse, session);
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity
                // 为创建成功响应设置 Location 地址。
                .created(URI.create(ApiPaths.BASE + "/auth/me"))
                // 将业务结果封装到统一响应体。
                .body(ApiResponse.ok(AuthSessionResponse.from(session)));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/login")
    // 校验账号、密码、限流与锁定状态。
    public ResponseEntity<ApiResponse<AuthSessionResponse>> login(
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody LoginRequest request,
            // 接收原始 HTTP 请求，供本方法或记录组件使用。
            HttpServletRequest httpRequest,
            // 接收原始 HTTP 响应，供本方法或记录组件使用。
            HttpServletResponse httpResponse) {
        // 取得校验账号、密码、限流与锁定状态的结果，保存为认证会话供后续使用。
        IssuedAuthSession session = workflowService.login(
                // 传入登录用户对象，对应上方调用或结果构造中的参数。
                new LoginUserCommand(
                        // 传入登录请求请求 DTO中的登录账号或账号记录、登录请求请求 DTO中的原始密码参数、原始 HTTP 请求中的getRemoteAddr，按上方方法或记录构造器的参数顺序绑定。
                        request.account(), request.password(), httpRequest.getRemoteAddr()),
                // 传入请求头中的客户端 User-Agent，对应上方调用或结果构造中的参数。
                httpRequest.getHeader(HttpHeaders.USER_AGENT));
        // 写入刷新令牌与 CSRF Cookie。
        cookieManager.write(httpResponse, session);
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok(ApiResponse.ok(AuthSessionResponse.from(session)));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/refresh")
    // 校验并轮换刷新会话，签发新访问令牌。
    public ResponseEntity<ApiResponse<AuthSessionResponse>> refresh(
            // 接收原始 HTTP 请求，供本方法或记录组件使用。
            HttpServletRequest request,
            // 接收HTTP 响应，供本方法或记录组件使用。
            HttpServletResponse response) {
        // 取得cookieManager经 refreshToken 处理得到的业务值，保存为刷新令牌原文供后续使用。
        String refreshToken = cookieManager.refreshToken(request)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(InvalidSessionException::new);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得校验并轮换刷新会话，签发新访问令牌的结果，保存为认证会话供后续使用。
            IssuedAuthSession session = sessionService.refresh(
                    // 传入刷新令牌原文，对应上方调用或结果构造中的参数。
                    refreshToken,
                    // 传入原始 HTTP 请求中的getRemoteAddr，对应上方调用或结果构造中的参数。
                    request.getRemoteAddr(),
                    // 传入请求头中的客户端 User-Agent，对应上方调用或结果构造中的参数。
                    request.getHeader(HttpHeaders.USER_AGENT));
            // 写入刷新令牌与 CSRF Cookie。
            cookieManager.write(response, session);
            // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
            return ResponseEntity.ok(ApiResponse.ok(AuthSessionResponse.from(session)));
        // 刷新会话已失效时清除客户端认证 Cookie，再继续抛出原错误。
        } catch (InvalidSessionException exception) {
            // 清除刷新令牌与 CSRF Cookie。
            cookieManager.clear(response);
            // 保持原异常向上抛出，避免把真实失败伪装成成功或其他错误。
            throw exception;
        }
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/logout")
    // 撤销刷新会话所属令牌族。
    public ResponseEntity<ApiResponse<Void>> logout(
            // 接收原始 HTTP 请求，供本方法或记录组件使用。
            HttpServletRequest request,
            // 接收HTTP 响应，供本方法或记录组件使用。
            HttpServletResponse response) {
        // 撤销刷新会话所属令牌族。
        sessionService.logout(cookieManager.refreshToken(request).orElse(null));
        // 清除刷新令牌与 CSRF Cookie。
        cookieManager.clear(response);
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping("/me")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('catalog:read')")
    // 读取当前用户及其角色权限。
    public ResponseEntity<ApiResponse<AuthUserResponse>> me() {
        // 取得读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的结果，保存为AuthUser业务视图供后续使用。
        AuthUserView current = authMeService.current();
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok()
                // 设置禁止存储等响应缓存策略。
                .cacheControl(CacheControl.noStore())
                // 将业务结果封装到统一响应体。
                .body(ApiResponse.ok(new AuthUserResponse(
                        // 传入ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                        Long.toUnsignedString(current.id()),
                        // 传入AuthUser业务视图中的规范化用户名，对应上方调用或结果构造中的参数。
                        current.username(),
                        // 传入AuthUser业务视图中的角色集合，对应上方调用或结果构造中的参数。
                        current.roles(),
                        // 传入AuthUser业务视图中的有效权限编码集合，对应上方调用或结果构造中的参数。
                        current.permissions())));
    }
}
