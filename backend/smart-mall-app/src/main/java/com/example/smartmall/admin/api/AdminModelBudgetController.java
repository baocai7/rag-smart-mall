// 声明ModelBudget所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 ModelBudgetSnapshotService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.ModelBudgetSnapshotService;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ModelCallBudgetSnapshot：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN + "/platform/model-budget")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasAuthority('config:manage')")
// ModelBudget：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminModelBudgetController {
    // 声明模型预算使用快照应用服务依赖，由构造器注入后供业务使用。
    private final ModelBudgetSnapshotService service;

    // 通过构造器接收ModelBudget所需依赖，并保存供后续业务调用。
    public AdminModelBudgetController(ModelBudgetSnapshotService service) {
        // 保存模型预算使用快照应用服务依赖或配置，供实例方法复用。
        this.service = service;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 读取ModelBudget快照。
    public ResponseEntity<ApiResponse<SnapshotResponse>> snapshot() {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 读取ModelBudget并组织返回快照。
                .body(ApiResponse.ok(SnapshotResponse.from(service.read())));
    }

    // 以不可变记录承载ModelBudget的 SnapshotResponse，供层间传递或形成快照。
    public record SnapshotResponse(int chatLimit, int chatUsed, int embeddingLimit,
            // 接收embeddingUsed、resetsAt，供本方法或记录组件使用。
            int embeddingUsed, Instant resetsAt) {
        // 将业务层对象映射为接口响应。
        static SnapshotResponse from(ModelCallBudgetSnapshot value) {
            // 构造并返回Snapshot对象，字段按下方实参组织。
            return new SnapshotResponse(value.chatLimit(), value.chatUsed(), value.embeddingLimit(),
                    // 传入当前待校验值中的embeddingUsed、当前待校验值中的resetsAt，按上方方法或记录构造器的参数顺序绑定。
                    value.embeddingUsed(), value.resetsAt());
        }
    }
}
