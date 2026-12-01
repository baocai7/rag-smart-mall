// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 引入 FulfillmentQueueCriteria，用于封装接口原始履约筛选文本，交给应用服务解析。
import com.example.smartmall.fulfillment.application.FulfillmentQueueCriteria;
// 引入 FulfillmentClaimService，用于在实时仓库授权下认领订单预占分组，生成发货单并推进订单拣货状态。
import com.example.smartmall.fulfillment.application.FulfillmentClaimService;
// 引入 FulfillmentShipmentService，用于锁定订单发货单及库存，原子扣减库存并记录运单，最后一组发出时推进订单。
import com.example.smartmall.fulfillment.application.FulfillmentShipmentService;
// 引入 FulfillmentQueueService，用于查询授权仓库尚待履约的订单分组，解密并脱敏收件信息后返回分页视图。
import com.example.smartmall.fulfillment.application.FulfillmentQueueService;
// 引入 ShipFulfillmentCommand，用于封装发货操作的发货单版本承运商和运单资料。
import com.example.smartmall.fulfillment.application.ShipFulfillmentCommand;
// 引入 AppendShipmentEventCommand，用于封装追加物流事件的发货单类型时间地点说明和可见性。
import com.example.smartmall.fulfillment.application.AppendShipmentEventCommand;
// 引入 ShipmentEventService，用于规范化物流事件时间，按事件内容去重，覆盖新增与重放路径的最终权限复验。
import com.example.smartmall.fulfillment.application.ShipmentEventService;
// 引入 ApiPaths，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiResponse;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 URI，供本文件的接口绑定与业务结果封装使用。
import java.net.URI;
// 引入 HttpStatus，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.HttpStatus;
// 引入 ResponseEntity，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.ResponseEntity;
// 使用 PreAuthorize 限制接口权限或表达请求认证信息。
import org.springframework.security.access.prepost.PreAuthorize;
// 使用 GetMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.GetMapping;
// 使用 PathVariable 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PathVariable;
// 使用 PostMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.PostMapping;
// 使用 RequestBody 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestBody;
// 使用 RequestMapping 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestMapping;
// 使用 RequestParam 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RequestParam;
// 使用 RestController 绑定 HTTP 路由和请求参数。
import org.springframework.web.bind.annotation.RestController;

// 将公开方法作为返回 JSON 的 HTTP 接口。
@RestController
// 声明该控制器的统一请求路径。
@RequestMapping(ApiPaths.BASE + "/admin/fulfillment")
// 提供履约队列认领发货及普通和模拟物流事件写入接口。
public class AdminFulfillmentController {

    // 保存履约待处理队列服务依赖或数据，供本类方法复用。
    private final FulfillmentQueueService queueService;
    // 保存仓库认领处理服务依赖或数据，供本类方法复用。
    private final FulfillmentClaimService claimService;
    // 保存发货处理服务依赖或数据，供本类方法复用。
    private final FulfillmentShipmentService shipmentService;
    // 保存物流事件写入服务依赖或数据，供本类方法复用。
    private final ShipmentEventService eventService;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public AdminFulfillmentController(
            // 声明履约待处理队列服务。
            FulfillmentQueueService queueService,
            // 声明仓库认领处理服务。
            FulfillmentClaimService claimService,
            // 声明发货处理服务。
            FulfillmentShipmentService shipmentService,
            // 声明物流事件写入服务。
            ShipmentEventService eventService) {
        // 保存构造注入的履约待处理队列服务，供后续业务步骤复用。
        this.queueService = queueService;
        // 保存构造注入的仓库认领处理服务，供后续业务步骤复用。
        this.claimService = claimService;
        // 保存构造注入的发货处理服务，供后续业务步骤复用。
        this.shipmentService = shipmentService;
        // 保存构造注入的物流事件写入服务，供后续业务步骤复用。
        this.eventService = eventService;
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/orders")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            // 要求同时具备读取授权订单的权限，与上一行的履约管理权限共同生效。
            + "hasAuthority('order:read-authorized')")
    // 查询脱敏履约队列，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<FulfillmentQueuePageResponse>> listOrders(
            // 从查询字符串读取仓库编号。
            @RequestParam(required = false) String warehouseId,
            // 从查询字符串读取当前状态。
            @RequestParam(required = false) String status,
            // 从查询字符串读取支付时间范围下界。
            @RequestParam(required = false) String paidFrom,
            // 从查询字符串读取支付时间范围上界。
            @RequestParam(required = false) String paidTo,
            // 从查询字符串读取请求页码。
            @RequestParam(required = false) String page,
            // 从查询字符串读取每页条数。
            @RequestParam(required = false) String size) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok(ApiResponse.ok(FulfillmentQueuePageResponse.from(
                // 把仓库状态支付时间与分页参数交给履约队列应用服务解析并执行授权查询。
                queueService.list(new FulfillmentQueueCriteria(
                        // 按调用顺序传入仓库编号、当前状态、支付时间范围下界、支付时间范围上界、请求页码、每页条数。
                        warehouseId, status, paidFrom, paidTo, page, size)))));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/orders/{orderId}/warehouses/{warehouseId}/claim")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            // 要求同时具备读取授权订单的权限，与上一行的履约管理权限共同生效。
            + "hasAuthority('order:read-authorized')")
    // 校验仓库授权并认领订单预占分组，建立拣货发货单。
    public ResponseEntity<ApiResponse<FulfillmentClaimResponse>> claim(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId,
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String warehouseId) {
        // 准备接口响应数据：将业务对象映射为接口传输结构所得结果。
        FulfillmentClaimResponse response = FulfillmentClaimResponse.from(
                // 校验仓库授权并认领订单预占分组，建立拣货发货单。
                claimService.claim(orderId, warehouseId));
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.status(HttpStatus.CREATED)
                // 在 Location 响应头中返回本次新建发货单事件或支付资源的地址。
                .location(URI.create(ApiPaths.BASE + "/admin/fulfillment/shipments/"
                        // 按当前表达式继续组合接口响应数据中的发货单编号。
                        + response.shipmentId()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(response));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/shipments/{shipmentId}/ship")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            // 要求同时具备读取授权订单的权限，与上一行的履约管理权限共同生效。
            + "hasAuthority('order:read-authorized')")
    // 校验仓库与版本后扣减库存，保存发货信息，全部发完时推进订单状态。
    public ResponseEntity<ApiResponse<FulfillmentShipmentResponse>> ship(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String shipmentId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody ShipFulfillmentRequest request) {
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok(ApiResponse.ok(FulfillmentShipmentResponse.from(
                // 校验仓库与版本后扣减库存，保存发货信息，全部发完时推进订单状态。
                shipmentService.ship(new ShipFulfillmentCommand(
                        // 在当前参数位置传入发货单编号。
                        shipmentId,
                        // 在当前参数位置传入本次接口请求中的承运商编码。
                        request.carrierCode(),
                        // 在当前参数位置传入本次接口请求中的承运商名称。
                        request.carrierName(),
                        // 在当前参数位置传入本次接口请求中的物流运单号。
                        request.trackingNo(),
                        // 在当前参数位置传入本次接口请求中的数据版本号。
                        request.version())))));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/shipments/{shipmentId}/events")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAuthority('fulfillment:manage') and "
            // 要求同时具备读取授权订单的权限，与上一行的履约管理权限共同生效。
            + "hasAuthority('order:read-authorized')")
    // 提交普通来源物流事件，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<ShipmentEventResponse>> appendEvent(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String shipmentId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody AppendShipmentEventRequest request) {
        // 准备本次处理结果：按指定来源校验并去重追加物流事件，返回前复验权限所得结果。
        var result = eventService.append(new AppendShipmentEventCommand(
                // 在当前参数位置传入发货单编号。
                shipmentId,
                // 在当前参数位置传入本次接口请求中的物流事件类型。
                request.eventType(),
                // 在当前参数位置传入本次接口请求中的物流事件发生时间。
                request.eventTime(),
                // 在当前参数位置传入本次接口请求中的物流事件发生地点。
                request.location(),
                // 在当前参数位置传入本次接口请求中的业务补充说明。
                request.description(),
                // 在当前参数位置传入本次接口请求中的物流事件是否向顾客展示。
                request.visibleToUser()));
        // 准备接口响应数据：将业务对象映射为接口传输结构所得结果。
        var response = ShipmentEventResponse.from(result);
        // 当本次处理结果中的是否重放此前的处理结果时处理此分支。
        if (result.replayed()) {
            // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
            return ResponseEntity.ok(ApiResponse.ok(response));
        }
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.status(HttpStatus.CREATED)
                // 在 Location 响应头中返回本次新建发货单事件或支付资源的地址。
                .location(URI.create(ApiPaths.BASE + "/admin/fulfillment/shipments/"
                        // 按当前表达式继续组合接口响应数据中的发货单编号加固定文本“/events/”加接口响应数据中的消息事件编号。
                        + response.shipmentId() + "/events/" + response.eventId()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(response));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/shipments/{shipmentId}/mock-events")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('PLATFORM_ADMIN') and hasAuthority('fulfillment:manage')")
    // 提交模拟物流来源事件，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<ShipmentEventResponse>> appendMockEvent(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String shipmentId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody AppendShipmentEventRequest request) {
        // 准备本次处理结果：通过模拟物流专用授权路径追加物流事件所得结果。
        var result = eventService.appendFromMockLogistics(new AppendShipmentEventCommand(
                // 在当前参数位置传入发货单编号。
                shipmentId,
                // 在当前参数位置传入本次接口请求中的物流事件类型。
                request.eventType(),
                // 在当前参数位置传入本次接口请求中的物流事件发生时间。
                request.eventTime(),
                // 在当前参数位置传入本次接口请求中的物流事件发生地点。
                request.location(),
                // 在当前参数位置传入本次接口请求中的业务补充说明。
                request.description(),
                // 在当前参数位置传入本次接口请求中的物流事件是否向顾客展示。
                request.visibleToUser()));
        // 准备接口响应数据：将业务对象映射为接口传输结构所得结果。
        var response = ShipmentEventResponse.from(result);
        // 当本次处理结果中的是否重放此前的处理结果时处理此分支。
        if (result.replayed()) {
            // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
            return ResponseEntity.ok(ApiResponse.ok(response));
        }
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.status(HttpStatus.CREATED)
                // 在 Location 响应头中返回本次新建发货单事件或支付资源的地址。
                .location(URI.create(ApiPaths.BASE + "/admin/fulfillment/shipments/"
                        // 按当前表达式继续组合接口响应数据中的发货单编号加固定文本“/mock-events/”加接口响应数据中的消息事件编号。
                        + response.shipmentId() + "/mock-events/" + response.eventId()))
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(response));
    }
}
