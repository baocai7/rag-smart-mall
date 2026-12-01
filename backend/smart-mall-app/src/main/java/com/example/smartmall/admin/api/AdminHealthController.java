// 声明Health所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 AdminHealthService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AdminHealthService;
// 引入 AdminHealthSnapshotPort：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 OffsetDateTime：处理业务时间、时区及有效期。
import java.time.OffsetDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 LinkedHashMap：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashMap;
// 引入 Map：使用集合、可选值、编码及文本工具。
import java.util.Map;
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
@RequestMapping(ApiPaths.ADMIN + "/platform")
// Health：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminHealthController {

    // 声明Health应用服务依赖，由构造器注入后供业务使用。
    private final AdminHealthService service;

    // 通过构造器接收Health所需依赖，并保存供后续业务调用。
    public AdminHealthController(AdminHealthService service) {
        // 保存Health应用服务依赖或配置，供实例方法复用。
        this.service = service;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping("/health")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('health:read')")
    // 读取平台健康及失败任务摘要。
    public ResponseEntity<ApiResponse<AdminHealthResponse>> health() {
        // 取得读取Health并组织返回快照的结果，保存为bundle供后续使用。
        AdminHealthService.Bundle bundle = service.read();
        // 取得bundle中的平台健康或任务快照，保存为平台健康或任务快照供后续使用。
        AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = bundle.snapshot();
        // 取得bundle中的任务队列与失败任务摘要，保存为任务快照供后续使用。
        AdminHealthSnapshotPort.AdminTaskSnapshot taskSnapshot = bundle.tasks();
        // 取得按映射、过滤或排序规则处理后的集合，保存为组件状态集合供后续使用。
        Map<String, AdminHealthResponse.ComponentStatus> components = snapshot.components().entrySet().stream()
                // 将流结果收集为指定集合。
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                        Map.Entry::getKey,
                        // 传入ComponentStatus对象，对应上方调用或结果构造中的参数。
                        entry -> new AdminHealthResponse.ComponentStatus(entry.getValue())));
        // 取得保留插入顺序的映射，保存为模型配置状态映射供后续使用。
        Map<String, AdminHealthResponse.ModelStatus> models = new LinkedHashMap<>();
        // 按模型名称生成固定的模型状态响应，过滤为接口约定的字段。
        snapshot.models().forEach((name, model) -> models.put(name,
                // 传入ModelStatus对象，对应上方调用或结果构造中的参数。
                new AdminHealthResponse.ModelStatus(model.status(), model.modelName(), model.dimensions())));
        // 取得Health对象，保存为Health响应 DTO供后续使用。
        AdminHealthResponse response = new AdminHealthResponse(
                // 传入平台健康或任务快照中的状态编码，对应上方调用或结果构造中的参数。
                snapshot.status(),
                // 传入Map经 copyOf 处理得到的业务值，对应上方调用或结果构造中的参数。
                Map.copyOf(components),
                // 传入Map经 copyOf 处理得到的业务值，对应上方调用或结果构造中的参数。
                Map.copyOf(models),
                // 传入按映射、过滤或排序规则处理后的集合，对应上方调用或结果构造中的参数。
                taskSnapshot.queues().stream()
                        // 把当前元素转换为响应、业务值或视图。
                        .map(queue -> new AdminHealthResponse.QueueStatus(
                                // 传入任务队列摘要中的字段名、任务队列摘要中的待处理任务数、任务队列摘要中的失败任务数，按上方方法或记录构造器的参数顺序绑定。
                                queue.name(), queue.pending(), queue.failed()))
                        // 汇总为不可变结果列表。
                        .toList(),
                // 传入按映射、过滤或排序规则处理后的集合，对应上方调用或结果构造中的参数。
                taskSnapshot.failedTasks().stream()
                        // 把当前元素转换为响应、业务值或视图。
                        .map(task -> new AdminHealthResponse.FailedTask(
                                // 传入失败任务摘要中的记录 ID、失败任务摘要中的type、失败任务摘要中的目标记录、失败任务摘要中的error，按上方方法或记录构造器的参数顺序绑定。
                                task.id(), task.type(), task.target(), task.error(),
                                // 传入失败任务摘要中的已重试次数、失败任务摘要中的最近失败时间，按上方方法或记录构造器的参数顺序绑定。
                                task.retries(), task.failedAt()))
                        // 汇总为不可变结果列表。
                        .toList(),
                // 传入OffsetDateTime经 now 处理得到的业务值，对应上方调用或结果构造中的参数。
                OffsetDateTime.now(ZoneOffset.UTC));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }
}
