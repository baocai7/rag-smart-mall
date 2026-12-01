// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入SKU写入命令。
import com.example.smartmall.catalog.application.CreateProductSkuCommand;
// 引入SKU写入命令。
import com.example.smartmall.catalog.application.ProductSkuSpecCommand;
// 引入SKU应用服务。
import com.example.smartmall.catalog.application.ProductSkuWriteService;
// 引入新 SKU ID 与写入后的商品详情。
import com.example.smartmall.catalog.application.ProductSkuWriteService.SkuMutationResult;
// 引入SKU写入命令。
import com.example.smartmall.catalog.application.ReplaceProductSkuCommand;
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
@RequestMapping(ApiPaths.BASE + "/admin/products/{productId}/skus")
// 提供管理端SKU HTTP 接口，接收校验后的请求、取得操作者身份并委托应用服务执行业务规则。
public class AdminProductSkuController {

    // 目录查询应用服务。
    private final ProductSkuWriteService service;
    // 当前认证身份提供器。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 注入SKU处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AdminProductSkuController(
            // 目录查询应用服务。
            ProductSkuWriteService service,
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
    // 接收创建SKU请求，转换为命令后返回新资源及其访问位置。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> create(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody CreateProductSkuRequest request) {
        // 创建 SKU 并取得新 SKU ID 与变更后的商品详情，供响应和 Location 使用。
        SkuMutationResult result = service.create(
                parseId(productId, "productId"),
                new CreateProductSkuCommand(
                        // 向当前命令、记录或响应传入SKU 编码、SKU 条码、规格属性和值。
                        request.skuCode(), request.barcode(), toSpecs(request.specs()),
                        // 向当前命令、记录或响应传入销售价、市场参考价、SKU 重量（克）。
                        request.salePrice(), request.marketPrice(), request.weightGrams(),
                        // 向当前命令、记录或响应传入是否启用、排序规则、调用方持有的父商品版本。
                        request.enabled(), request.sort(), request.productVersion(), currentUserId()));
        // 设置新资源的访问 URI：从当前请求路径开始构造新资源的访问 URI。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{skuId}").buildAndExpand(Long.toUnsignedString(result.skuId())).toUri();
        // 返回HTTP 201 创建成功响应，并在 Location 中给出新资源地址，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.created(location).header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(AdminProductDetailResponse.from(result.product())));
    }

    // 将此操作映射到 PUT 完整替换 路由。
    @PutMapping("/{skuId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收SKU编辑请求，解析资源 ID 与版本并返回更新后的详情。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> replace(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // SKU ID；从路由路径取得。
            @PathVariable String skuId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody ReplaceProductSkuRequest request) {
        // 把请求、资源 ID、并发版本和当前操作者交给SKU写入服务，并读取变更后的商品详情。
        var detail = service.replace(
                parseId(productId, "productId"),
                parseId(skuId, "skuId"),
                new ReplaceProductSkuCommand(
                        // 向当前命令、记录或响应传入SKU 编码、SKU 条码、规格属性和值。
                        request.skuCode(), request.barcode(), toSpecs(request.specs()),
                        // 向当前命令、记录或响应传入销售价、市场参考价、SKU 重量（克）。
                        request.salePrice(), request.marketPrice(), request.weightGrams(),
                        // 向当前命令、记录或响应传入是否启用、排序规则、记录版本。
                        request.enabled(), request.sort(), request.version(),
                        // 向当前命令、记录或响应传入调用方持有的父商品版本。
                        request.productVersion(), currentUserId()));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(AdminProductDetailResponse.from(detail)));
    }

    // 将此操作映射到 DELETE 删除 路由。
    @DeleteMapping("/{skuId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 校验SKU当前状态、引用关系及版本，通过后删除或软删除指定记录。
    public ResponseEntity<Void> delete(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // SKU ID；从路由路径取得。
            @PathVariable String skuId,
            // 记录版本；从查询参数取得。
            @RequestParam(required = false) Long version,
            // 调用方持有的父商品版本；从查询参数取得。
            @RequestParam(required = false) Long productVersion) {
        // 设置parsedProductId：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long parsedProductId = parseId(productId, "productId");
        // 设置parsedSkuId：把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
        long parsedSkuId = parseId(skuId, "skuId");
        // 必须同时提供非负的 SKU 与父商品版本，才能删除 SKU。
        if (version == null || productVersion == null || version < 0 || productVersion < 0) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version and productVersion must be greater than or equal to 0.");
        }
        service.delete(parsedProductId, parsedSkuId, version, productVersion, currentUserId());
        // 返回HTTP 204 无响应体，表示删除操作成功。
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }

    // 把 API 层 SKU 规格请求转换为应用层规格命令。
    private List<ProductSkuSpecCommand> toSpecs(List<ProductSkuSpecRequest> specs) {
        // 返回规格属性和值的stream。
        return specs.stream()
                // 将每条已读取数据转换为所需的SKU结果结构。
                .map(spec -> new ProductSkuSpecCommand(spec.attributeId(), spec.value()))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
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
