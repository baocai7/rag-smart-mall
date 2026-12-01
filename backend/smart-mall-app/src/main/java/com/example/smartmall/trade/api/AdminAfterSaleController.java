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
// 引入 ReviewAfterSaleCommand，供本文件的接口绑定与业务结果封装使用。
import com.example.smartmall.trade.application.AfterSaleService.ReviewAfterSaleCommand;
// 引入 AfterSaleRecord，用于售后主信息退款金额商品附件与操作事件的聚合记录。
import com.example.smartmall.trade.domain.AfterSaleRecord;
// 引入 AfterSaleStatus，用于列出售后状态并解析外部传入的状态编码。
import com.example.smartmall.trade.domain.AfterSaleStatus;
// 使用 Valid 校验接口入参。
import jakarta.validation.Valid;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 引入 CacheControl，供本文件的接口绑定与业务结果封装使用。
import org.springframework.http.CacheControl;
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
@RequestMapping(ApiPaths.BASE + "/admin/after-sales")
// 提供管理端售后筛选详情审核和退货收货接口，通过注解限制调用权限。
public class AdminAfterSaleController {

    // 保存售后申请审核和退货处理服务依赖或数据，供本类方法复用。
    private final AfterSaleService afterSaleService;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public AdminAfterSaleController(
            // 声明售后申请审核和退货处理服务。
            AfterSaleService afterSaleService,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存构造注入的售后申请审核和退货处理服务，供后续业务步骤复用。
        this.afterSaleService = afterSaleService;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAnyAuthority('order:read-authorized', 'cs-conversation:read', 'shipment:manage', 'PLATFORM_ADMIN')")
    // 分页读取业务列表，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<List<AfterSaleResponse>>> list(
            // 从查询字符串读取当前状态。
            @RequestParam(required = false) String status,
            // 从查询字符串读取请求页码。
            @RequestParam(defaultValue = "0") int page,
            // 从查询字符串读取每页条数。
            @RequestParam(defaultValue = "20") int size) {
        // 准备售后状态筛选条件：空值。
        AfterSaleStatus filterStatus = null;
        // 当当前状态不等于空值，且不满足“输入文本没有非空白内容的判断，且不满足“按当前字段或状态进行的相等判断””时处理此分支。
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
            try {
                // 准备售后状态筛选条件：清理外部状态编码并解析为受支持的枚举所得结果。
                filterStatus = AfterSaleStatus.fromCode(status);
            // 捕获 IllegalArgumentException ex，按该业务入口的失败语义处理。
            } catch (IllegalArgumentException ex) {
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.VALIDATION_FAILED, ex.getMessage());
            }
        }
        // 准备售后单集合：按筛选条件分页读取管理端售后申请所得结果。
        List<AfterSaleRecord> records = afterSaleService.listAdmin(filterStatus, page, size);
        // 准备接口响应列表：按声明方法逐项转换records.stream().map(AfterSaleResponse数据。
        List<AfterSaleResponse> responses = records.stream().map(AfterSaleResponse::from).toList();
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(responses));
    }

    // 将下方方法映射为 HTTP GET 读取接口。
    @GetMapping("/{afterSaleId}")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAnyAuthority('order:read-authorized', 'cs-conversation:read', 'shipment:manage', 'PLATFORM_ADMIN')")
    // 读取指定业务详情，将应用服务结果封装为标准 HTTP 响应。
    public ResponseEntity<ApiResponse<AfterSaleResponse>> detail(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String afterSaleId) {
        // 准备记录编号：校验接口传入的非零编号所得结果。
        long id = parseId(afterSaleId, "afterSaleId");
        // 准备售后单数据：按编号读取管理端售后申请详情所得结果。
        AfterSaleRecord record = afterSaleService.getById(id);
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/{afterSaleId}/review")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAnyAuthority('order:read-authorized', 'cs-conversation:takeover', 'shipment:manage', 'PLATFORM_ADMIN')")
    // 审核售后申请，拒绝时退回售后数量占用，批准时推进对应状态。
    public ResponseEntity<ApiResponse<AfterSaleResponse>> review(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String afterSaleId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody ReviewAfterSaleRequest request) {
        // 准备审核人员编号：从已认证登录主体提取用户编号所得结果。
        long reviewerId = currentUserId();
        // 准备记录编号：校验接口传入的非零编号所得结果。
        long id = parseId(afterSaleId, "afterSaleId");

        // 创建本次写操作的业务参数：封装售后审核动作同意金额及说明。
        ReviewAfterSaleCommand command = new ReviewAfterSaleCommand(
                // 在当前参数位置传入本次接口请求中的售后审核动作。
                request.action(),
                // 在当前参数位置传入本次接口请求中的审核同意退款金额。
                request.approvedAmount(),
                // 在此参数位置读取本次接口请求中的售后审核说明。
                request.resultText()
        );

        // 准备售后单数据：审核售后申请，拒绝时退回售后数量占用，批准时推进对应状态所得结果。
        AfterSaleRecord record = afterSaleService.review(reviewerId, id, command);
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    // 将下方方法映射为 HTTP POST 写入接口。
    @PostMapping("/{afterSaleId}/receive")
    // 在进入接口前按表达式检查角色与权限。
    @PreAuthorize("hasAnyAuthority('inventory:manage', 'shipment:manage', 'PLATFORM_ADMIN')")
    // 确认退货到仓，补充库存并将售后单推进为完成。
    public ResponseEntity<ApiResponse<AfterSaleResponse>> receiveReturn(
            // 按 PathVariable 声明本字段或方法的框架约束。
            @PathVariable String afterSaleId,
            // 触发请求对象中的字段校验。
            @Valid @RequestBody ReceiveReturnRequest request) {
        // 准备操作账号编号：从已认证登录主体提取用户编号所得结果。
        long actorId = currentUserId();
        // 准备记录编号：校验接口传入的非零编号所得结果。
        long id = parseId(afterSaleId, "afterSaleId");
        // 准备仓库编号：校验接口传入的非零编号所得结果。
        long warehouseId = parseId(request.warehouseId(), "warehouseId");

        // 准备售后单数据：确认退货到仓，补充库存并将售后单推进为完成所得结果。
        AfterSaleRecord record = afterSaleService.receiveReturn(actorId, id, warehouseId);
        // 构造 HTTP 成功或新建响应，随后附加本接口所需的缓存策略幂等头与正文。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(AfterSaleResponse.from(record)));
    }

    // 校验接口传入的非零编号。
    private long parseId(String value, String fieldName) {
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
