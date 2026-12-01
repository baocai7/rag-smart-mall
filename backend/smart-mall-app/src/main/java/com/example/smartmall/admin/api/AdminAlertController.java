// 声明平台告警所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 AlertEventService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AlertEventService;
// 引入 AlertEvent：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AlertEvent;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 BigDecimal，用于本文件的类型声明与实现依赖。
import java.math.BigDecimal;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PathVariable：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 PostMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestParam：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestParam;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN + "/platform/alerts")
// 平台告警：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminAlertController {
    // 声明平台告警事件应用服务依赖，由构造器注入后供业务使用。
    private final AlertEventService service;

    // 通过构造器接收平台告警所需依赖，并保存供后续业务调用。
    public AdminAlertController(AlertEventService service) {
        // 保存平台告警事件应用服务依赖或配置，供实例方法复用。
        this.service = service;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('alert:manage')")
    // 读取平台告警列表。
    public ResponseEntity<ApiResponse<List<AlertResponse>>> list(
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String status,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String severity,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String component,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String limit) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.list(status, severity, component, limit)
                // 将集合转为流以继续映射或过滤。
                .stream().map(AlertResponse::from).toList()));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/{alertId}/acknowledgement")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('alert:manage')")
    // 把仍处于 OPEN 的告警确认为已知，并写入操作者审计。
    public ResponseEntity<ApiResponse<AlertResponse>> acknowledge(@PathVariable String alertId) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AlertResponse.from(
                // 把仍处于 OPEN 的告警确认为已知，并写入操作者审计。
                service.acknowledge(parseId(alertId)))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/{alertId}/closure")
    // 进入接口前由 Spring Security 校验这里声明的访问权限。
    @PreAuthorize("hasAuthority('alert:manage')")
    // 将已确认的告警关闭，并记录审计信息。
    public ResponseEntity<ApiResponse<AlertResponse>> close(@PathVariable String alertId) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AlertResponse.from(
                // 将已确认的告警关闭，并记录审计信息。
                service.close(parseId(alertId)))));
    }

    // 将路径 ID 校验为支持范围内的正整数。
    private long parseId(String raw) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得Long经 parseUnsignedLong 处理得到的业务值，保存为记录 ID供后续使用。
            long id = Long.parseUnsignedLong(raw);
            // 若当前数据与业务边界比较所得的判定，立即返回或拒绝继续处理。
            if (id <= 0) throw new NumberFormatException();
            // 返回记录 ID。
            return id;
        // 将数值或时间格式错误转换为参数校验失败。
        } catch (NumberFormatException ex) {
            // 抛出 com，阻止无效数据或失败状态继续处理。
            throw new com.example.smartmall.shared.error.ApiException(
                    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
                    com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "alertId must be a positive integer.");
        }
    }

    // 以不可变记录承载平台告警的 AlertResponse，供层间传递或形成快照。
    public record AlertResponse(String id, String alertCode, String severity, String component,
            // 接收状态编码、告警指标实际值、告警阈值、请求链路标识，供本方法或记录组件使用。
            String status, BigDecimal metricValue, BigDecimal thresholdValue, String traceId,
            // 接收告警摘要、告警确认人 ID、告警确认时间，供本方法或记录组件使用。
            String summary, String acknowledgedBy, LocalDateTime acknowledgedAt,
            // 接收告警关闭时间、记录创建时间，供本方法或记录组件使用。
            LocalDateTime closedAt, LocalDateTime createdAt) {
        // 将业务层对象映射为接口响应。
        static AlertResponse from(AlertEvent event) {
            // 构造并返回平台告警对象，字段按下方实参组织。
            return new AlertResponse(Long.toUnsignedString(event.id()), event.alertCode(), event.severity(),
                    // 传入告警记录中的告警所属组件、告警记录中的状态编码、告警记录中的告警指标实际值、告警记录中的告警阈值，按上方方法或记录构造器的参数顺序绑定。
                    event.component(), event.status(), event.metricValue(), event.thresholdValue(),
                    // 传入告警记录中的请求链路标识、告警记录中的告警摘要、当前数据与业务边界比较所得的判定，按上方方法或记录构造器的参数顺序绑定。
                    event.traceId(), event.summary(), event.acknowledgedBy() == null ? null
                    // 传入Long经 toUnsignedString 处理得到的业务值、告警记录中的告警确认时间，按上方方法或记录构造器的参数顺序绑定。
                    : Long.toUnsignedString(event.acknowledgedBy()), event.acknowledgedAt(),
                    // 传入告警记录中的告警关闭时间、告警记录中的记录创建时间，按上方方法或记录构造器的参数顺序绑定。
                    event.closedAt(), event.createdAt());
        }
    }
}
