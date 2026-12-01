// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 FulfillmentReadService，用于按当前仓库范围查询仓库库存余额和流水，在返回前复验授权。
import com.example.smartmall.fulfillment.application.FulfillmentReadService;
// 引入 AdjustInventoryCommand，用于封装库存调整的编号数量版本原因与幂等键。
import com.example.smartmall.fulfillment.application.AdjustInventoryCommand;
// 引入 InventoryAdjustmentResult，用于封装库存调整流水和幂等重放标记。
import com.example.smartmall.fulfillment.application.InventoryAdjustmentResult;
// 引入 InventoryAdjustmentService，用于按仓库范围与乐观版本调整现存库存，记录审计流水并校验幂等重放。
import com.example.smartmall.fulfillment.application.InventoryAdjustmentService;
// 引入 InventoryLedgerCriteria，用于封装接口原始库存流水分页文本。
import com.example.smartmall.fulfillment.application.InventoryLedgerCriteria;
// 引入 InventoryListCriteria，用于封装接口原始库存列表筛选与分页文本。
import com.example.smartmall.fulfillment.application.InventoryListCriteria;
// 引入 ApiHeaders，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiHeaders;
// 引入 ApiPaths，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiResponse;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 ResponseEntity，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.ResponseEntity;
// 使用 PreAuthorize 限制接口权限或表达请求认证信息。
import org.springframework.security.access.prepost.PreAuthorize;
// 使用 GetMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.GetMapping;
// 使用 PostMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PostMapping;
// 使用 PathVariable 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PathVariable;
// 使用 RequestBody 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestBody;
// 使用 RequestHeader 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestHeader;
// 使用 RequestMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestMapping;
// 使用 RequestParam 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestParam;
// 使用 RestController 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RestController;

// 将公开方法作为返回 JSON 的 HTTP 接口。
@RestController
// 声明该控制器的统一请求路径。
@RequestMapping(ApiPaths.ADMIN)
// 提供库存管理仓库列表库存查询流水和库存调整接口。
public class AdminInventoryController {

    // 保存当前被测业务服务依赖或数据，供本类方法复用。
    private final FulfillmentReadService service;
    // 保存库存调整服务依赖或数据，供本类方法复用。
    private final InventoryAdjustmentService adjustmentService;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public AdminInventoryController(
            // 声明当前被测业务服务。
            FulfillmentReadService service,
            // 声明库存调整服务。
            InventoryAdjustmentService adjustmentService) {
        // 保存构造注入的当前被测业务服务，供后续业务步骤复用。
        this.service = service;
        // 保存构造注入的库存调整服务，供后续业务步骤复用。
        this.adjustmentService = adjustmentService;
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/warehouses")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('inventory:manage')")
    // 列出当前可访问仓库，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<WarehouseListResponse>> warehouses() {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok(ApiResponse.ok(
                // 将业务对象映射为接口传输结构。
                WarehouseListResponse.from(service.listWarehouses())));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/inventory")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('inventory:manage')")
    // 查询当前范围的库存分页，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<InventoryPageResponse>> inventory(
            // 从查询字符串读取仓库编号。
            @RequestParam(required = false) String warehouseId,
            // 从查询字符串读取规格商品编号。
            @RequestParam(required = false) String skuId,
            // 从查询字符串读取搜索关键字。
            @RequestParam(required = false) String q,
            // 从查询字符串读取请求页码。
            @RequestParam(required = false) String page,
            // 从查询字符串读取每页条数。
            @RequestParam(required = false) String size) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok(ApiResponse.ok(InventoryPageResponse.from(
                // 解析库存筛选分页参数并按实时仓库范围读取余额列表。
                service.listInventory(new InventoryListCriteria(
                        // 按调用顺序传入仓库编号、规格商品编号、搜索关键字、请求页码、每页条数。
                        warehouseId, skuId, q, page, size)))));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/inventory/{inventoryId}/logs")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('inventory:manage')")
    // 查询指定库存的流水分页，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<InventoryLedgerPageResponse>> inventoryLogs(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String inventoryId,
            // 从查询字符串读取请求页码。
            @RequestParam(required = false) String page,
            // 从查询字符串读取每页条数。
            @RequestParam(required = false) String size) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok(ApiResponse.ok(InventoryLedgerPageResponse.from(
                // 校验库存可访问性，按当前仓库范围读取流水并在读取后再次检查。
                service.listInventoryLedger(
                        // 按调用顺序传入库存余额编号、封装接口原始库存流水分页文本。
                        inventoryId, new InventoryLedgerCriteria(page, size)))));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/inventory/{inventoryId}/adjustments")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('inventory:manage')")
    // 提交库存调整命令，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<InventoryAdjustmentResponse>> adjustInventory(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String inventoryId,
            // 按 RequestHeader 声明本字段或方法的框架约束。
            @RequestHeader(value = ApiHeaders.IDEMPOTENCY_KEY, required = false)
            // 声明防止重复处理的幂等键。
            String idempotencyKey,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody AdjustInventoryRequest request) {
        // 准备本次处理结果：校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放所得结果。
        InventoryAdjustmentResult result = adjustmentService.adjust(new AdjustInventoryCommand(
                // 在当前参数位置传入库存余额编号。
                inventoryId,
                // 在当前参数位置传入本次接口请求中的现存量增减值。
                request.deltaOnHand(),
                // 在当前参数位置传入本次接口请求中的数据版本号。
                request.version(),
                // 在当前参数位置传入本次接口请求中的本次操作原因。
                request.reason(),
                // 在当前参数位置传入防止重复处理的幂等键。
                idempotencyKey));
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 附加幂等重放标记或本次请求需要的 HTTP 头。
                .header(ApiHeaders.IDEMPOTENT_REPLAYED, Boolean.toString(result.replayed()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(InventoryAdjustmentResponse.from(result.adjustment())));
    }
}
