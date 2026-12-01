// 声明注册登录与会话签发流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 注册登录流程编排：调用账号服务取得认证用户，再调用会话服务签发访问令牌、刷新令牌和 CSRF 值。
public class AuthWorkflowService {

    // 声明registrationService依赖，由构造器注入后供业务使用。
    private final UserRegistrationService registrationService;
    // 声明loginService依赖，由构造器注入后供业务使用。
    private final UserLoginService loginService;
    // 声明sessionService依赖，由构造器注入后供业务使用。
    private final AuthSessionService sessionService;

    // 通过构造器接收注册登录与会话签发流程所需依赖，并保存供后续业务调用。
    public AuthWorkflowService(
            // 接收registrationService，供本方法或记录组件使用。
            UserRegistrationService registrationService,
            // 接收loginService，供本方法或记录组件使用。
            UserLoginService loginService,
            // 接收sessionService，供本方法或记录组件使用。
            AuthSessionService sessionService) {
        // 保存registrationService依赖或配置，供实例方法复用。
        this.registrationService = registrationService;
        // 保存loginService依赖或配置，供实例方法复用。
        this.loginService = loginService;
        // 保存sessionService依赖或配置，供实例方法复用。
        this.sessionService = sessionService;
    }

    // 声明事务边界。
    @Transactional
    // 校验注册信息，创建用户及默认角色。
    public IssuedAuthSession register(
            // 接收应用层操作命令，供本方法或记录组件使用。
            RegisterUserCommand command,
            // 接收对端连接地址，供本方法或记录组件使用。
            String clientAddress,
            // 接收客户端 User-Agent，供本方法或记录组件使用。
            String userAgent) {
        // 取得registrationService经 register 处理得到的业务值，保存为用户数据供后续使用。
        RegisteredUser user = registrationService.register(command);
        // 返回签发注册登录与会话签发流程的结果。
        return sessionService.issue(
                // 传入认证成功的用户对象，对应上方调用或结果构造中的参数。
                new AuthenticatedUser(user.id(), user.username(), user.roles()),
                // 传入对端连接地址，对应上方调用或结果构造中的参数。
                clientAddress,
                // 传入客户端 User-Agent，对应上方调用或结果构造中的参数。
                userAgent);
    }

    // 声明事务边界，指定业务异常不回滚，以保留失败计数或会话撤销结果。
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    // 校验账号、密码、限流与锁定状态。
    public IssuedAuthSession login(
            // 接收应用层操作命令，供本方法或记录组件使用。
            LoginUserCommand command,
            // 接收客户端 User-Agent，供本方法或记录组件使用。
            String userAgent) {
        // 取得loginService经 login 处理得到的业务值，保存为用户数据供后续使用。
        AuthenticatedUser user = loginService.login(command);
        // 返回签发注册登录与会话签发流程的结果。
        return sessionService.issue(user, command.clientAddress(), userAgent);
    }
}
