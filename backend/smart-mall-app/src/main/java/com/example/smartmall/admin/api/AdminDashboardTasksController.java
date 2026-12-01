// 声明工作台待办任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 DashboardTasksService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.DashboardTasksService;
// 引入 DashboardMetric：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardMetric;
// 引入 DashboardTaskQuery：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.DashboardTaskQuery;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 MultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.MultiValueMap;
// 引入 *：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.*;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN+"/dashboard")
// 工作台待办任务：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminDashboardTasksController {
    // 声明工作台待办任务应用服务依赖，由构造器注入后供业务使用。
    private final DashboardTasksService service;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;
    // 通过构造器接收工作台待办任务所需依赖，并保存供后续业务调用。
    public AdminDashboardTasksController(DashboardTasksService service,CurrentPrincipalProvider principals) { this.service=service;this.principals=principals; }
    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping(params="view=tasks")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("isAuthenticated()")
    // 读取工作台待办任务并组织返回快照。
    public ResponseEntity<ApiResponse<DashboardTasksService.Snapshot>> read(@RequestParam MultiValueMap<String,String> params) {
        // 声明已校验的查询条件，用于当前请求、记录组件或方法参数传递。
        DashboardTaskQuery query;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 若值或权限集合不符合当前业务允许范围，进入此分支处理。
            if(!Set.of("view","metric","page","size").containsAll(params.keySet()) || params.values().stream().anyMatch(v->v.size()!=1)
                    // 继续以或组合条件：IllegalArgumentException 异常对象。
                    || !List.of("tasks").equals(params.get("view")) || params.getFirst("metric")==null) throw new IllegalArgumentException();
            // 更新已校验的查询条件为DashboardTaskQuery对象。
            query=new DashboardTaskQuery(DashboardMetric.valueOf(params.getFirst("metric")),number(params.getFirst("page"),1),number(params.getFirst("size"),10));
        // 保留已确定的业务异常和错误码，交给上层统一处理。
        } catch(IllegalArgumentException ex) { throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid dashboard task query."); }
        // 取得当前请求的有效认证主体，保存为本次操作通过授权的用户 ID供后续使用。
        var actor=principals.current().orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(actor,query)));
    }
    // 解析并检查查询串中的正整数与上限。
    private int number(String value,int fallback) { if(value==null) return fallback;if(!value.matches("[1-9][0-9]{0,2}")) throw new IllegalArgumentException();return Integer.parseInt(value); }
}
