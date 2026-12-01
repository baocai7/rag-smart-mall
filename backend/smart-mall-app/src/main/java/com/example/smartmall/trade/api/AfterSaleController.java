// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 引入 ApiPaths，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于测试登录用户编号角色和声明权限。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 AfterSaleService，用于处理售后申请审核及退货入库，维护售后占用数量退款金额和事件。
import com.example.smartmall.trade.application.AfterSaleService;
// 引入 ApplyAfterSaleCommand，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.trade.application.AfterSaleService.ApplyAfterSaleCommand;
// 引入 ApplyItemCommand，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.trade.application.AfterSaleService.ApplyItemCommand;
// 引入 AfterSaleRecord，用于售后主信息退款金额商品附件与操作事件的聚合记录。
import com.example.smartmall.trade.domain.AfterSaleRecord;
// 引入 AfterSaleType，用于区分仅退款和退货退款两种售后处理类型。
import com.example.smartmall.trade.domain.AfterSaleType;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 引入 CacheControl，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.CacheControl;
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
@RequestMapping(ApiPaths.BASE)
// 提供顾客本人售后申请列表和详情接口，解析编号并转换申请明细。
public class AfterSaleController {

    // 保存售后申请审核和退货处理服务依赖或数据，供本类方法复用。
    private final AfterSaleService afterSaleService;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public AfterSaleController(
            // 声明售后申请审核和退货处理服务。
            AfterSaleService afterSaleService,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存构造注入的售后申请审核和退货处理服务，供后续业务步骤复用。
        this.afterSaleService = afterSaleService;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/orders/{orderId}/after-sales")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('after-sale:create-own')")
    // 校验售后资格数量和金额，事务内保存申请明细附件及事件。
    public ResponseEntity<ApiResponse<AfterSaleResponse>> apply(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody ApplyAfterSaleRequest request) {
        // 准备用户编号：从已认证登录主体提取用户编号所得结果。
        long userId = currentUserId();
        // 准备解析后的订单编号：把外部编号解析为非零无符号整数所得结果。
        long parsedOrderId = parseUnsignedLong(orderId, "orderId");

        // 声明售后处理类型。
        AfterSaleType type;
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备售后处理类型：清理外部状态编码并解析为受支持的枚举所得结果。
            type = AfterSaleType.fromCode(request.type());
        // 捕获 IllegalArgumentException ex，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException ex) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
        }

        // 初始化商品明细集合，用于按顺序收集本次数据。
        List<ApplyItemCommand> items = new ArrayList<>();
        // 逐项处理本次接口请求中的商品明细集合，每次取出一个接口传入的单项售后商品。
        for (ApplyAfterSaleRequest.ItemRequest itemReq : request.items()) {
            // 准备订单明细编号：把外部编号解析为非零无符号整数所得结果。
            long orderItemId = parseUnsignedLong(itemReq.orderItemId(), "orderItemId");
            // 向商品明细集合收集封装单项售后申请的订单明细编号与数量。
            items.add(new ApplyItemCommand(orderItemId, itemReq.quantity()));
        }

        // 准备售后附件文件编号集合：空值。
        List<Long> fileIds = null;
        // 当本次接口请求中的售后附件文件编号集合不等于空值时处理此分支。
        if (request.fileIds() != null) {
            // 准备售后附件文件编号集合：当前业务明细的逐项处理流。
            fileIds = request.fileIds().stream()
                    // 把上游每项数据转换为当前需要的字段或业务对象。
                    .map(fid -> parseUnsignedLong(fid, "fileId"))
                    // 将前面的逐项处理结果收集为列表。
                    .toList();
        }

        // 创建本次写操作的业务参数：封装售后申请的订单类型原因商品数量和附件参数。
        ApplyAfterSaleCommand command = new ApplyAfterSaleCommand(
                // 在当前参数位置传入解析后的订单编号。
                parsedOrderId,
                // 在当前参数位置传入售后处理类型。
                type,
                // 在当前参数位置传入本次接口请求中的本次操作原因。
                request.reason(),
                // 在当前参数位置传入本次接口请求中的业务补充说明。
                request.description(),
                // 在当前参数位置传入商品明细集合。
                items,
                // 在当前参数位置传入售后附件文件编号集合。
                fileIds
        );

        // 准备售后单数据：校验售后资格数量和金额，事务内保存申请明细附件及事件所得结果。
        AfterSaleRecord record = afterSaleService.apply(userId, command);
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.status(HttpStatus.CREATED)
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/orders/{orderId}/after-sales")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    // 先校验订单归属，再读取该订单售后单。
    public ResponseEntity<ApiResponse<List<AfterSaleResponse>>> listByOrder(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String orderId) {
        // 准备用户编号：从已认证登录主体提取用户编号所得结果。
        long userId = currentUserId();
        // 准备解析后的订单编号：把外部编号解析为非零无符号整数所得结果。
        long parsedOrderId = parseUnsignedLong(orderId, "orderId");

        // 准备售后单集合：先校验订单归属，再读取该订单售后单所得结果。
        List<AfterSaleRecord> records = afterSaleService.listByOrder(userId, parsedOrderId);
        // 准备接口响应列表：当前业务明细的逐项处理流。
        List<AfterSaleResponse> responses = records.stream()
                // 逐项映射为迁移前状态字段的逐项提取。
                .map(AfterSaleResponse::from)
                // 将前面的逐项处理结果收集为列表。
                .toList();

        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(responses));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/after-sales/{afterSaleId}")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    // 读取指定业务详情，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<AfterSaleResponse>> detail(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String afterSaleId) {
        // 准备用户编号：从已认证登录主体提取用户编号所得结果。
        long userId = currentUserId();
        // 准备解析后的售后编号：把外部编号解析为非零无符号整数所得结果。
        long parsedAfterSaleId = parseUnsignedLong(afterSaleId, "afterSaleId");

        // 准备售后单数据：校验归属与当前权限后读取本人业务记录所得结果。
        AfterSaleRecord record = afterSaleService.getOwned(userId, parsedAfterSaleId);
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/after-sales")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasRole('CUSTOMER') and hasAuthority('order:read-own')")
    // 分页读取业务列表，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<List<AfterSaleResponse>>> list(
            // 从查询字符串读取请求页码。
            @RequestParam(defaultValue = "0") int page,
            // 从查询字符串读取每页条数。
            @RequestParam(defaultValue = "20") int size) {
        // 准备用户编号：从已认证登录主体提取用户编号所得结果。
        long userId = currentUserId();
        // 准备售后单集合：在当前权限下分页读取本人业务记录所得结果。
        List<AfterSaleRecord> records = afterSaleService.listOwned(userId, page, size);
        // 准备接口响应列表：当前业务明细的逐项处理流。
        List<AfterSaleResponse> responses = records.stream()
                // 逐项映射为迁移前状态字段的逐项提取。
                .map(AfterSaleResponse::from)
                // 将前面的逐项处理结果收集为列表。
                .toList();

        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok()
                // 禁用此类用户业务响应的缓存存储。
                .cacheControl(CacheControl.noStore())
                // 将业务结果包装到标准接口响应正文。
                .body(ApiResponse.ok(responses));
    }

    // 把外部编号解析为非零无符号整数。
    private long parseUnsignedLong(String value, String fieldName) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, fieldName + " is required.");
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备解析后的编号：把外部编号解析为非零无符号整数所得结果。
            long parsed = Long.parseUnsignedLong(value.trim());
            // 当解析后的编号等于0 这一固定数值时处理此分支。
            if (parsed == 0) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException("zero");
            }
            // 返回解析后的编号。
            return parsed;
        // 捕获无法解析或越界的编号分页输入，统一转为参数校验失败。
        } catch (NumberFormatException ex) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, fieldName + " must be a positive unsigned integer.");
        }
    }

    // 从已认证登录主体提取用户编号。
    private long currentUserId() {
        // 准备当前登录主体：当前请求的认证主体。
        CurrentPrincipal principal = currentPrincipalProvider.current()
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        // 返回当前登录主体中的用户编号。
        return principal.userId();
    }
}
