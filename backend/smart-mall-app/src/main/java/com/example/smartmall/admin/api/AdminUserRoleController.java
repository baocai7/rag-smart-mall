// 声明用户角色所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 ReplaceUserRolesCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.ReplaceUserRolesCommand;
// 引入 UserRoleAdministrationService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserRoleAdministrationService;
// 引入 UserRoleChangeResult：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserRoleChangeResult;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Valid：声明输入字段和请求的校验约束。
import jakarta.validation.Valid;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 Validated，用于本文件的类型声明与实现依赖。
import org.springframework.validation.annotation.Validated;
// 引入 PathVariable：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 PutMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PutMapping;
// 引入 RequestBody：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
@Validated
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.BASE + "/admin/users")
// 用户角色：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminUserRoleController {

    // 声明roleAdministrationService依赖，由构造器注入后供业务使用。
    private final UserRoleAdministrationService roleAdministrationService;
    // 声明currentPrincipalProvider依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造器接收用户角色所需依赖，并保存供后续业务调用。
    public AdminUserRoleController(
            // 接收roleAdministrationService，供本方法或记录组件使用。
            UserRoleAdministrationService roleAdministrationService,
            // 接收currentPrincipalProvider，供本方法或记录组件使用。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存roleAdministrationService依赖或配置，供实例方法复用。
        this.roleAdministrationService = roleAdministrationService;
        // 保存currentPrincipalProvider依赖或配置，供实例方法复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PutMapping("/{userId}/roles")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('rbac:manage')")
    // 替换角色集合。
    public ResponseEntity<ApiResponse<UserRoleResponse>> replaceRoles(
            // 从请求体、查询串或路径绑定下方接口参数。
            @PathVariable String userId,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody ReplaceUserRolesRequest request) {
        // 取得currentPrincipalProvider中的当前记录或身份，保存为操作者认证主体供后续使用。
        CurrentPrincipal actor = currentPrincipalProvider.current()
                // 仅保留满足此业务条件的元素。
                .filter(principal -> principal.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        // 取得roleAdministrationService经 replaceRoles 处理得到的业务值，保存为本次处理结果供后续使用。
        UserRoleChangeResult result = roleAdministrationService.replaceRoles(
                // 传入替换用户角色对象，对应上方调用或结果构造中的参数。
                new ReplaceUserRolesCommand(
                        // 传入将路径 ID 校验为支持范围内的正整数的结果、替换用户角色请求 DTO中的角色编码集合、操作者认证主体中的用户 ID、操作者认证主体中的角色集合，按上方方法或记录构造器的参数顺序绑定。
                        parseId(userId), request.roleCodes(), actor.userId(), actor.roles()));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(UserRoleResponse.from(result)));
    }

    // 将路径 ID 校验为支持范围内的正整数。
    private long parseId(String value) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得去除首尾空白后的文本，保存为记录 ID供后续使用。
            long id = Long.parseUnsignedLong(value.trim());
            // 若当前数据与业务边界比较所得的判定，进入此分支处理。
            if (id <= 0) {
                // 抛出 NumberFormatException，阻止无效数据或失败状态继续处理。
                throw new NumberFormatException();
            }
            // 返回记录 ID。
            return id;
        // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
        } catch (RuntimeException exception) {
            // 以参数校验失败错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "userId must be a positive integer within the supported ID range.");
        }
    }
}
