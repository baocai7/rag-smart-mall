// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入品牌应用服务。
import com.example.smartmall.catalog.application.BrandAdministrationService;
// 引入品牌应用服务。
import com.example.smartmall.catalog.application.BrandWriteService;
// 引入品牌写入命令。
import com.example.smartmall.catalog.application.CreateBrandCommand;
// 引入品牌写入命令。
import com.example.smartmall.catalog.application.UpdateBrandCommand;
// 引入品牌写入命令。
import com.example.smartmall.catalog.application.UpdateBrandStatusCommand;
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
import org.springframework.web.bind.annotation.DeleteMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PatchMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PathVariable;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PostMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestBody;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestParam;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RestController;
// 引入根据当前请求构造新资源 Location 地址。
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

// 注册 REST 控制器，方法返回值交由 Spring 序列化为 HTTP 响应。
@RestController
// 设置此控制器的路由前缀。
@RequestMapping(ApiPaths.BASE + "/admin/brands")
// 提供管理端品牌 HTTP 接口，接收校验后的请求、取得操作者身份并委托应用服务执行业务规则。
public class AdminBrandController {

    // 品牌管理查询服务。
    private final BrandAdministrationService brandAdministrationService;
    // 品牌写入服务。
    private final BrandWriteService brandWriteService;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入品牌处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AdminBrandController(BrandAdministrationService brandAdministrationService,
            // 品牌写入服务。
            BrandWriteService brandWriteService, CurrentPrincipalProvider principals) {
        // 保存注入的品牌管理查询服务。
        this.brandAdministrationService = brandAdministrationService;
        // 保存注入的品牌写入服务。
        this.brandWriteService = brandWriteService;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 解析品牌筛选条件并返回统一分页或列表响应。
    public ResponseEntity<ApiResponse<List<AdminBrandResponse>>> list() {
        // 设置转换后的接口响应数据：为当前集合建立逐项转换的数据流。
        List<AdminBrandResponse> response = brandAdministrationService.list().stream()
                // 将每条已读取数据转换为所需的品牌结果结构。
                .map(AdminBrandResponse::from)
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 POST 创建或提交 路由。
    @PostMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收创建品牌请求，转换为命令后返回新资源及其访问位置。
    public ResponseEntity<ApiResponse<AdminBrandResponse>> create(
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody CreateBrandRequest request) {
        // 调用品牌应用服务取得操作结果，再转换为管理端响应字段。
        AdminBrandResponse response = AdminBrandResponse.from(
                brandWriteService.create(toCreateCommand(request)));
        // 设置新资源的访问 URI：从当前请求路径开始构造新资源的访问 URI。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{brandId}").buildAndExpand(response.id()).toUri();
        // 返回HTTP 201 创建成功响应，并在 Location 中给出新资源地址，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 PATCH 部分更新 路由。
    @PatchMapping("/{brandId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收品牌编辑请求，解析资源 ID 与版本并返回更新后的详情。
    public ResponseEntity<ApiResponse<AdminBrandResponse>> update(
            // 品牌 ID；从路由路径取得。
            @PathVariable String brandId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody UpdateBrandRequest request) {
        // 调用品牌应用服务取得操作结果，再转换为管理端响应字段。
        AdminBrandResponse response = AdminBrandResponse.from(
                // 按目标标识与版本更新品牌数据库记录。
                brandWriteService.update(parseId(brandId), toUpdateCommand(request)));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 PATCH 部分更新 路由。
    @PatchMapping("/{brandId}/status")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 在检查当前权限、状态约束与期望版本后更新品牌的启停状态。
    public ResponseEntity<ApiResponse<AdminBrandResponse>> updateStatus(
            // 品牌 ID；从路由路径取得。
            @PathVariable String brandId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody UpdateBrandStatusRequest request) {
        // 调用品牌应用服务取得操作结果，再转换为管理端响应字段。
        AdminBrandResponse response = AdminBrandResponse.from(
                brandWriteService.updateStatus(parseId(brandId),
                        new UpdateBrandStatusCommand(request.enabled(), request.version(), currentActor())));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 DELETE 删除 路由。
    @DeleteMapping("/{brandId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 校验品牌当前状态、引用关系及版本，通过后删除或软删除指定记录。
    public ResponseEntity<Void> delete(
            // 品牌 ID；从路由路径取得。
            @PathVariable String brandId,
            // 记录版本；从查询参数取得。
            @RequestParam long version) {
        // 版本不能为负数，拒绝非法的并发控制参数。
        if (version < 0) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version must be greater than or equal to 0.");
        }
        brandWriteService.delete(parseId(brandId), version, currentActor());
        // 返回HTTP 204 无响应体，表示删除操作成功。
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    // 把 HTTP 创建请求转换为应用层命令，并补入当前操作者。
    private CreateBrandCommand toCreateCommand(CreateBrandRequest request) {
        // 返回品牌写入命令。
        return new CreateBrandCommand(request.code(), request.name(), request.description(),
                // 向当前命令、记录或响应传入排序规则。
                request.sort(), currentActor());
    }

    // 解析部分更新字段，区分字段缺省与显式清空，再补入当前操作者。
    private UpdateBrandCommand toUpdateCommand(UpdateBrandRequest request) {
        // 把更新请求转换成应用层命令，保留缺省与显式清空字段的区别。
        var command = request.toCommand();
        // 返回品牌写入命令。
        return new UpdateBrandCommand(command.name(), command.descriptionSpecified(), command.description(),
                // 向当前命令、记录或响应传入显示排序值、调用方持有的记录版本。
                command.sortOrder(), command.expectedVersion(), currentActor());
    }

    // 从当前认证身份取得操作者 ID，未登录则返回认证错误。
    private long currentActor() {
        // 返回当前请求中已认证且用户 ID 有效的登录主体。
        return principals.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已通过校验的登录主体取得用户 ID。
                .userId();
    }

    // 把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
    private long parseId(String brandId) {
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置记录标识：把 ID 或分页文本解析为整数，并保留溢出检查。
            long id = Long.parseUnsignedLong(brandId);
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
                    "brandId must be an unsigned integer within the supported ID range.");
        }
    }
}
