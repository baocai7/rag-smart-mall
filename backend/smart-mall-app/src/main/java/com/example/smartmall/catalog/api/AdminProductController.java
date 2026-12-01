// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品原始筛选条件。
import com.example.smartmall.catalog.application.AdminProductListCriteria;
// 引入商品写入命令。
import com.example.smartmall.catalog.application.CreateProductCommand;
// 引入商品应用服务。
import com.example.smartmall.catalog.application.ProductAdministrationService;
// 引入商品写入命令。
import com.example.smartmall.catalog.application.ChangeProductStatusCommand;
// 引入商品应用服务。
import com.example.smartmall.catalog.application.ProductStatusService;
// 引入商品应用服务。
import com.example.smartmall.catalog.application.ProductWriteService;
// 引入商品写入命令。
import com.example.smartmall.catalog.application.UpdateProductCommand;
// 引入统一 API 路由前缀。
import com.example.smartmall.shared.api.ApiPaths;
// 引入统一成功与错误响应结构。
import com.example.smartmall.shared.api.ApiResponse;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入JSON 字段类型及显式 null 检查。
import com.fasterxml.jackson.databind.JsonNode;
// 引入请求体级联校验。
import jakarta.validation.Valid;
// 引入有序列表。
import java.util.List;
// 引入HTTP 状态、响应头及响应体。
import org.springframework.http.ResponseEntity;
// 引入方法级访问控制。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PatchMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PostMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestBody;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.GetMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PathVariable;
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
@RequestMapping(ApiPaths.BASE + "/admin/products")
// 提供管理端商品 HTTP 接口，接收校验后的请求、取得操作者身份并委托应用服务执行业务规则。
public class AdminProductController {

    // 目录查询应用服务。
    private final ProductAdministrationService service;
    // 目录写入应用服务。
    private final ProductWriteService writeService;
    // 商品状态流转服务。
    private final ProductStatusService statusService;
    // 当前认证身份提供器。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AdminProductController(
            // 目录查询应用服务。
            ProductAdministrationService service,
            // 目录写入应用服务。
            ProductWriteService writeService,
            // 商品状态流转服务。
            ProductStatusService statusService,
            // 当前认证身份提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存注入的目录查询应用服务。
        this.service = service;
        // 保存注入的目录写入应用服务。
        this.writeService = writeService;
        // 保存注入的商品状态流转服务。
        this.statusService = statusService;
        // 保存注入的当前认证身份提供器。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 解析商品筛选条件并返回统一分页或列表响应。
    public ResponseEntity<ApiResponse<AdminProductPageResponse>> list(
            // 请求中的关键字；从查询参数取得。
            @RequestParam(required = false) String q,
            // 类目 ID；从查询参数取得。
            @RequestParam(required = false) String categoryId,
            // 状态；从查询参数取得。
            @RequestParam(required = false) String status,
            // 页码（从 1 开始）；从查询参数取得。
            @RequestParam(required = false) String page,
            // 每页条数；从查询参数取得。
            @RequestParam(required = false) String size) {
        // 设置列表筛选条件：管理端关键字、类目、状态与分页原始参数。
        AdminProductListCriteria criteria = new AdminProductListCriteria(
                q, categoryId, status, page, size);
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(AdminProductPageResponse.from(
                service.list(criteria))));
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping("/{productId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 按商品 ID 读取详情，不存在时返回资源不存在错误。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> detail(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId) {
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(AdminProductDetailResponse.from(
                service.getDetail(parseId(productId)))));
    }

    // 将此操作映射到 POST 创建或提交 路由。
    @PostMapping
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收创建商品请求，转换为命令后返回新资源及其访问位置。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> create(
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody CreateProductRequest request) {
        // 调用商品应用服务取得操作结果，再转换为管理端响应字段。
        AdminProductDetailResponse response = AdminProductDetailResponse.from(writeService.create(
                new CreateProductCommand(
                        // 向当前命令、记录或响应传入商品编号、类目 ID、品牌 ID、商品标题。
                        request.productNo(), request.categoryId(), request.brandId(), request.title(),
                        // 向当前命令、记录或响应传入商品副标题、商品卖点、描述文本。
                        request.subtitle(), request.sellingPoints(), request.description(),
                        // 向当前命令、记录或响应传入售后服务说明。
                        request.servicePolicy(), currentUserId())));
        // 设置新资源的访问 URI：从当前请求路径开始构造新资源的访问 URI。
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{productId}").buildAndExpand(response.id()).toUri();
        // 返回HTTP 201 创建成功响应，并在 Location 中给出新资源地址，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.created(location).header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 PATCH 部分更新 路由。
    @PatchMapping("/{productId}")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 接收商品编辑请求，解析资源 ID 与版本并返回更新后的详情。
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> update(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody UpdateProductRequest request) {
        // 调用商品应用服务取得操作结果，再转换为管理端响应字段。
        AdminProductDetailResponse response = AdminProductDetailResponse.from(writeService.update(
                parseId(productId), toUpdateCommand(request)));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(ApiResponse.ok(response));
    }

    // 将此操作映射到 PATCH 部分更新 路由。
    @PatchMapping("/{productId}/status")
    // 在进入业务方法前，按声明的角色或权限表达式做接口授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 提交商品目标状态、期望版本和操作者信息，执行受控状态流转。
    public ResponseEntity<ApiResponse<ProductStatusChangeResponse>> changeStatus(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId,
            // HTTP 请求体；从 JSON 请求体取得，执行字段级联校验。
            @Valid @RequestBody ChangeProductStatusRequest request) {
        // 设置当前认证主体：取得本次请求的当前认证主体。
        CurrentPrincipal principal = currentPrincipal();
        // 设置本次组装的结果：商品状态流转后的详情与同一事务写入的索引事件 ID。
        var result = statusService.change(
                parseId(productId),
                new ChangeProductStatusCommand(
                        // 向当前命令、记录或响应传入状态、记录版本。
                        request.status(), request.version(), principal.userId(), principal.roles()));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse，设置 no-store 禁止缓存管理数据。
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                // 把转换后的目录数据包装进统一成功响应体。
                .body(ApiResponse.ok(ProductStatusChangeResponse.from(result)));
    }

    // 解析部分更新字段，区分字段缺省与显式清空，再补入当前操作者。
    private UpdateProductCommand toUpdateCommand(UpdateProductRequest request) {
        // 返回商品写入命令。
        return new UpdateProductCommand(
                // 向当前命令、记录或响应传入类目 ID。
                optionalPositiveLong(request.categoryId(), "categoryId"),
                request.brandId() != null,
                // 向当前命令、记录或响应传入品牌 ID。
                nullablePositiveLong(request.brandId(), "brandId"),
                // 向当前命令、记录或响应传入商品标题。
                optionalText(request.title(), "title"),
                request.subtitle() != null,
                // 向当前命令、记录或响应传入商品副标题。
                nullableText(request.subtitle(), "subtitle"),
                request.sellingPoints() != null,
                // 向当前命令、记录或响应传入商品卖点。
                optionalStringList(request.sellingPoints(), "sellingPoints"),
                request.description() != null,
                // 向当前命令、记录或响应传入描述文本。
                nullableText(request.description(), "description"),
                request.servicePolicy() != null,
                // 向当前命令、记录或响应传入售后服务说明。
                nullableText(request.servicePolicy(), "servicePolicy"),
                // 向当前命令、记录或响应传入记录版本。
                request.version(),
                currentUserId());
    }

    // 读取可选正整数 JSON 字段；缺省时不产生更新值。
    private Long optionalPositiveLong(JsonNode node, String field) {
        // 未提供该字段时返回 null；提供时读取并校验允许清空的正整数值。
        return node == null ? null : nullablePositiveLong(node, field);
    }

    // 读取可显式置空的正整数 JSON 字段，拒绝不合法的 JSON 类型。
    private Long nullablePositiveLong(JsonNode node, String field) {
        // 字段缺省或显式为 JSON null，按本方法约定执行清空或空列表处理。
        if (node == null || node.isNull()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 字段必须是正整数 JSON 数值，拒绝其他类型及非正值。
        if (!node.isIntegralNumber() || node.longValue() <= 0) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be a positive integer or null.");
        }
        // 返回通过正整数类型检查后的 JSON long 值。
        return node.longValue();
    }

    // 读取可选文本 JSON 字段，拒绝非字符串输入。
    private String optionalText(JsonNode node, String field) {
        // 未提供该字段时返回 null；提供时要求文本或显式 null。
        return node == null ? null : nullableText(node, field);
    }

    // 读取允许清空的文本 JSON 字段，保持显式 null 的语义。
    private String nullableText(JsonNode node, String field) {
        // 字段缺省或显式为 JSON null，按本方法约定执行清空或空列表处理。
        if (node == null || node.isNull()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 字段不是 JSON 字符串，拒绝按文本字段解释。
        if (!node.isTextual()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be a string or null.");
        }
        // 返回通过 JSON 字符串类型检查后的文本值。
        return node.textValue();
    }

    // 读取可选的字符串数组，拒绝数组之外的类型及非文本元素。
    private List<String> optionalStringList(JsonNode node, String field) {
        // 字段缺省或显式为 JSON null，按本方法约定执行清空或空列表处理。
        if (node == null || node.isNull()) {
            // 返回空的不可变列表。
            return List.of();
        }
        // 卖点请求字段必须是 JSON 数组，拒绝把其他类型当作列表。
        if (!node.isArray()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be an array of strings or null.");
        }
        // 设置属性值集合：可按顺序追加的列表。
        List<String> values = new java.util.ArrayList<>();
        // 逐项检查请求数组的元素类型，要求每项都是 JSON 字符串。
        node.forEach(item -> {
            // 数组包含非文本元素，拒绝当前字符串列表。
            if (!item.isTextual()) {
                // 抛出错误：请求参数不满足格式、范围或必填约束。
                throw validation(field + " must contain strings only.");
            }
            // 把已经确认是字符串的 JSON 元素加入待更新的文本列表。
            values.add(item.textValue());
        });
        // 返回保持元素顺序的不可修改集合副本，防止调用方更改快照。
        return List.copyOf(values);
    }

    // 从当前认证身份取得操作者 ID，未登录则返回认证错误。
    private long currentUserId() {
        // 返回当前已认证用户的 ID。
        return currentPrincipal().userId();
    }

    // 取得本次请求的当前认证主体。
    private CurrentPrincipal currentPrincipal() {
        // 返回本次 HTTP 请求的当前认证身份。
        return currentPrincipalProvider.current()
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
    }

    // 构建参数校验失败错误，并保留具体字段原因。
    private ApiException validation(String message) {
        // 返回输入不满足字段约束对应的统一 API 异常。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
    private long parseId(String productId) {
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置记录标识：把 ID 或分页文本解析为整数，并保留溢出检查。
            long id = Long.parseUnsignedLong(productId);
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
                    "productId must be an unsigned integer within the supported ID range.");
        }
    }
}
