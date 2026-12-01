// 声明工作台指标所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 DashboardService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.DashboardService;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 MultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.MultiValueMap;
// 引入 RequestParam：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN + "/dashboard")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasAnyAuthority('catalog:manage','cs-conversation:read','fulfillment:manage','health:read','index-job:manage')")
// 工作台指标：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminDashboardController {
    // 声明工作台指标应用服务依赖，由构造器注入后供业务使用。
    private final DashboardService service;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收工作台指标所需依赖，并保存供后续业务调用。
    public AdminDashboardController(DashboardService service, CurrentPrincipalProvider principals) {
        // 保存工作台指标应用服务、当前请求身份提供器依赖或配置，供实例方法复用。
        this.service = service; this.principals = principals;
    }
    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 读取工作台指标并组织返回快照。
    public ResponseEntity<ApiResponse<DashboardService.Snapshot>> read(@RequestParam MultiValueMap<String,String> parameters) {
        // 若集合或可选结果是否为空的判定，立即返回或拒绝继续处理。
        if(!parameters.isEmpty()) throw new ApiException(ErrorCode.VALIDATION_FAILED,"The dashboard count view does not accept query parameters.");
        // 取得当前请求的有效认证主体，保存为本次操作通过授权的用户 ID供后续使用。
        var actor = principals.current().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(actor)));
    }
}
