// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入属性应用服务。
import com.example.smartmall.catalog.application.AttributeAdministrationService;
// 引入属性应用服务。
import com.example.smartmall.catalog.application.AttributeWriteService;
// 引入属性写入命令。
import com.example.smartmall.catalog.application.CreateAttributeCommand;
// 引入统一 API 路由前缀。
import com.example.smartmall.shared.api.ApiPaths;
// 引入统一成功与错误响应结构。
import com.example.smartmall.shared.api.ApiResponse;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入请求体级联校验。
import jakarta.validation.Valid;
// 引入有序列表。
import java.util.List;
// 引入HTTP 状态、响应头及响应体。
import org.springframework.http.ResponseEntity;
// 引入方法级访问控制。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.GetMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PostMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestBody;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RestController;
// 引入根据当前请求构造新资源 Location 地址。
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

// 注册 REST 控制器，方法返回值交由 Spring 序列化为 HTTP 响应。
@RestController
// 设置此控制器的路由前缀。
@RequestMapping(ApiPaths.BASE + "/admin/attributes")
// 提供管理端属性 HTTP 接口，接收校验后的请求、取得操作者身份并委托应用服务执行业务规则。
public class AdminAttributeController {

    // 属性管理查询服务。
    private final AttributeAdministrationService attributeAdministrationService;
    // 属性创建服务。
    private final AttributeWriteService attributeWriteService;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入属性处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AdminAttributeController(AttributeAdministrationService attributeAdministrationService,
            // 属性创建服务。
            AttributeWriteService attributeWriteService,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的属性管理查询服务。
        this.attributeAdministrationService = attributeAdministrationService;
        // 保存注入的属性创建服务。
        this.attributeWriteService = attributeWriteService;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 解析属性筛选条件并返回统一分页或列表响应。
    public ResponseEntity<ApiResponse<List<AdminAttributeResponse>>> list() {
        // 设置转换后的接口响应数据：为当前集合建立逐项转换的数据流。
        List<AdminAttributeResponse> response = attributeAdministrationService.list().stream()
                // 将每条已读取数据转换为所需的属性结果结构。
                .map(AdminAttributeResponse::from)
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 POST 创建或提交 路由。
    @PostMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收创建属性请求，转换为命令后返回新资源及其访问位置。
    public ResponseEntity<ApiResponse<AdminAttributeResponse>> create(
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody CreateAttributeRequest request) {
        // 调用属性应用服务取得操作结果，再转换为管理端响应字段。
        AdminAttributeResponse response = AdminAttributeResponse.from(attributeWriteService.create(
                new CreateAttributeCommand(
                        // 向当前命令、记录或响应传入业务编码、显示名称、属性值类型。
                        request.code(), request.name(), request.valueType(),
                        // 向当前命令、记录或响应传入数值属性单位、允许的属性选项。
                        request.unit(), request.options(), currentUserId())));
        // 设置新资源的访问 URI：从当前请求路径开始构造新资源的访问 URI。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{attributeId}").buildAndExpand(response.id()).toUri();
        // 返回HTTP 201 创建成功响应，并在 Location 中给出新资源地址，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.created(location).header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(response));
    }

    // 从当前认证身份取得操作者 ID，未登录则返回认证错误。
    private long currentUserId() {
        // 返回当前请求中已认证且用户 ID 有效的登录主体。
        return principals.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已通过校验的登录主体取得用户 ID。
                .userId();
    }
}
