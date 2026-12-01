// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品媒体写入命令。
import com.example.smartmall.catalog.application.CreateProductMediaCommand;
// 引入商品媒体应用服务。
import com.example.smartmall.catalog.application.ProductMediaWriteService;
// 引入商品媒体写入命令。
import com.example.smartmall.catalog.application.ReplaceProductMediaCommand;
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
// 引入HTTP 状态、响应头及响应体。
import org.springframework.http.ResponseEntity;
// 引入方法级访问控制。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.DeleteMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PathVariable;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PostMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PutMapping;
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
@RequestMapping(ApiPaths.BASE + "/admin/products/{productId}/media")
// 提供管理端商品媒体 HTTP 接口，接收校验后的请求、取得操作者身份并委托应用服务执行业务规则。
public class AdminProductMediaController {

    // 目录查询应用服务。
    private final ProductMediaWriteService service;
    // 当前认证身份提供器。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 注入商品媒体处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AdminProductMediaController(
            // 目录查询应用服务。
            ProductMediaWriteService service,
            // 当前认证身份提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存注入的目录查询应用服务。
        this.service = service;
        // 保存注入的当前认证身份提供器。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将此操作映射到 POST 创建或提交 路由。
    @PostMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收创建商品媒体请求，转换为命令后返回新资源及其访问位置。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> create(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody CreateProductMediaRequest request) {
        // 设置文件 ID：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long fileId = parseId(request.fileId(), "fileId");
        // 把请求、资源 ID、并发版本和当前操作者交给商品媒体写入服务，并读取变更后的商品详情。
        var detail = service.create(
                parseId(productId, "productId"),
                new CreateProductMediaCommand(
                        // 向当前命令、记录或响应传入媒体类型、是否作为商品主图、排序规则。
                        fileId, request.mediaType(), request.main(), request.sort(),
                        // 向当前命令、记录或响应传入媒体替代说明、调用方持有的父商品版本。
                        request.altText(), request.productVersion(), currentUserId()));
        // 设置新资源的访问 URI：从当前请求路径开始构造新资源的访问 URI。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{fileId}").buildAndExpand(Long.toUnsignedString(fileId)).toUri();
        // 返回HTTP 201 创建成功响应，并在 Location 中给出新资源地址，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.created(location).header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(AdminProductDetailResponse.from(detail)));
    }

    // 将此操作映射到 PUT 完整替换 路由。
    @PutMapping("/{fileId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收商品媒体编辑请求，解析资源 ID 与版本并返回更新后的详情。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> replace(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // 文件 ID；从路由路径取得。
            @PathVariable String fileId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody ReplaceProductMediaRequest request) {
        // 把请求、资源 ID、并发版本和当前操作者交给商品媒体写入服务，并读取变更后的商品详情。
        var detail = service.replace(
                parseId(productId, "productId"),
                parseId(fileId, "fileId"),
                new ReplaceProductMediaCommand(
                        // 向当前命令、记录或响应传入媒体类型、是否作为商品主图、排序规则、媒体替代说明。
                        request.mediaType(), request.main(), request.sort(), request.altText(),
                        // 向当前命令、记录或响应传入调用方持有的父商品版本。
                        request.productVersion(), currentUserId()));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(AdminProductDetailResponse.from(detail)));
    }

    // 将此操作映射到 DELETE 删除 路由。
    @DeleteMapping("/{fileId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 解除商品媒体关联，校验商品版本并提升父商品版本。
    public ResponseEntity<Void> delete(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // 文件 ID；从路由路径取得。
            @PathVariable String fileId,
            // 调用方持有的父商品版本；从查询参数取得。
            @RequestParam(required = false) Long productVersion) {
        // 设置parsedProductId：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long parsedProductId = parseId(productId, "productId");
        // 设置parsedFileId：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long parsedFileId = parseId(fileId, "fileId");
        // 缺少父商品版本或版本为负，不允许解除媒体关联。
        if (productVersion == null || productVersion < 0) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "productVersion must be greater than or equal to 0.");
        }
        service.delete(parsedProductId, parsedFileId, productVersion, currentUserId());
        // 返回HTTP 204 无响应体，表示删除操作成功。
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    // 从当前认证身份取得操作者 ID，未登录则返回认证错误。
    private long currentUserId() {
        // 返回本次 HTTP 请求的当前认证身份。
        return currentPrincipalProvider.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已通过校验的登录主体取得用户 ID。
                .userId();
    }

    // 把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
    private long parseId(String value, String field) {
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
                    field + " must be an unsigned integer within the supported ID range.");
        }
    }
}
