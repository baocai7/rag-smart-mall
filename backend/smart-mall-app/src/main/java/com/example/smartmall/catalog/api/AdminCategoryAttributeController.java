// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入类目属性绑定应用服务。
import com.example.smartmall.catalog.application.CategoryAttributeAdministrationService;
// 引入类目属性绑定应用服务。
import com.example.smartmall.catalog.application.CategoryAttributeWriteService;
// 引入类目属性绑定写入命令。
import com.example.smartmall.catalog.application.CreateCategoryAttributeCommand;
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
import org.springframework.web.bind.annotation.PathVariable;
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
@RequestMapping(ApiPaths.BASE + "/admin/categories/{categoryId}/attributes")
// 提供管理端类目属性绑定 HTTP 接口，接收校验后的请求、取得操作者身份并委托应用服务执行业务规则。
public class AdminCategoryAttributeController {

    // 目录查询应用服务。
    private final CategoryAttributeAdministrationService service;
    // 目录写入应用服务。
    private final CategoryAttributeWriteService writeService;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入类目属性绑定处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AdminCategoryAttributeController(CategoryAttributeAdministrationService service,
            // 目录写入应用服务。
            CategoryAttributeWriteService writeService,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的目录查询应用服务。
        this.service = service;
        // 保存注入的目录写入应用服务。
        this.writeService = writeService;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 解析类目属性绑定筛选条件并返回统一分页或列表响应。
    public ResponseEntity<ApiResponse<List<AdminCategoryAttributeResponse>>> list(
            // 类目 ID；从路由路径取得。
            @PathVariable String categoryId) {
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(service.list(parseId(categoryId, "categoryId")).stream()
                        // 将每条已读取数据转换为所需的类目属性绑定结果结构。
                        .map(AdminCategoryAttributeResponse::from)
                        // 收集转换后的元素，形成不可修改的结果列表。
                        .toList()));
    }

    // 将此操作映射到 POST 创建或提交 路由。
    @PostMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收创建类目属性绑定请求，转换为命令后返回新资源及其访问位置。
    public ResponseEntity<ApiResponse<AdminCategoryAttributeResponse>> create(
            // 类目 ID；从路由路径取得。
            @PathVariable String categoryId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody CreateCategoryAttributeRequest request) {
        // 设置parsedCategoryId：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long parsedCategoryId = parseId(categoryId, "categoryId");
        // 设置parsedAttributeId：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long parsedAttributeId = parseId(request.attributeId(), "attributeId");
        // 调用类目属性绑定应用服务取得操作结果，再转换为管理端响应字段。
        AdminCategoryAttributeResponse response = AdminCategoryAttributeResponse.from(
                // 把类目、属性及绑定标记组成创建命令，交由写入服务校验并保存。
                writeService.create(new CreateCategoryAttributeCommand(
                        // 传入parsedCategoryId。
                        parsedCategoryId,
                        // 传入parsedAttributeId。
                        parsedAttributeId,
                        // 向当前命令、记录或响应传入该属性是否必填。
                        request.required(),
                        // 向当前命令、记录或响应传入SKU 记录或查询条件。
                        request.sku(),
                        // 向当前命令、记录或响应传入显示排序值。
                        request.sortOrder(),
                        currentUserId())));
        // 设置新资源的访问 URI：从当前请求路径开始构造新资源的访问 URI。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{attributeId}").buildAndExpand(response.attributeId()).toUri();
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

    // 把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
    private long parseId(String value, String fieldName) {
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置记录标识：把 ID 或分页文本解析为整数，并保留溢出检查。
            long id = Long.parseUnsignedLong(value);
            // 无符号 ID 超出当前支持的正 long 范围，拒绝该参数。
            if (id < 0) {
                // 抛出错误：数值格式或范围非法，交由外层统一转换为参数错误。
                throw new NumberFormatException();
            }
            // 返回记录标识。
            return id;
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException exception) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    fieldName + " must be an unsigned integer within the supported ID range.");
        }
    }
}
