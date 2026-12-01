// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入ProductIndexJobQueryService，用于向管理端提供增量索引任务分页、详情与人工重试。
import com.example.smartmall.search.application.ProductIndexJobQueryService;
// 引入ProductIndexFailure，用于增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入ApiPaths，提供当前搜索实现需要的ApiPaths类型契约。
import com.example.smartmall.shared.api.ApiPaths;
// 引入ApiResponse，提供当前搜索实现需要的ApiResponse类型契约。
import com.example.smartmall.shared.api.ApiResponse;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入HttpStatus，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.HttpStatus;
// 引入ResponseEntity，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.ResponseEntity;
// 引入PreAuthorize，提供当前搜索实现需要的PreAuthorize类型契约。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入GetMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.GetMapping;
// 引入PathVariable，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.PathVariable;
// 引入PostMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.PostMapping;
// 引入RequestMapping，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入RequestParam，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RequestParam;
// 引入RestController，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.RestController;

// 注册JSON HTTP控制器，返回值由Spring序列化为响应体。
@RestController
// 限定本控制器的HTTP资源路径。
@RequestMapping(ApiPaths.ADMIN + "/catalog/index-jobs")
// 管理端增量索引任务列表、详情和重试接口，响应仅公开受支持的固定错误码与安全错误说明。
public class AdminProductIndexJobController {

    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final ProductIndexJobQueryService service;

    // 注入AdminProductIndexJobController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public AdminProductIndexJobController(ProductIndexJobQueryService service) {
        // 保存当前HTTP用例应用服务，供该对象后续业务步骤使用。
        this.service = service;
    }

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
    @PreAuthorize("hasAuthority('index-job:manage')")
    // 校验分页参数并查询当前权限范围内的任务或日志。
    public ResponseEntity<ApiResponse<ProductIndexJobPageResponse>> list(
            // 接收可选HTTP查询参数商品标识，由应用层按固定规则解析。
            @RequestParam(required = false) String productId,
            // 接收可选HTTP查询参数索引任务类型，由应用层按固定规则解析。
            @RequestParam(required = false) String jobType,
            // 接收可选HTTP查询参数当前状态，由应用层按固定规则解析。
            @RequestParam(required = false) String status,
            // 接收可选HTTP查询参数索引任务处理阶段，由应用层按固定规则解析。
            @RequestParam(required = false) String stage,
            // 接收可选HTTP查询参数页码或单路结果页，由应用层按固定规则解析。
            @RequestParam(required = false) String page,
            // 接收可选HTTP查询参数，由应用层按固定规则解析。
            @RequestParam(required = false) String size) {
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResponse.ok(ProductIndexJobPageResponse.from(
                // 校验分页参数并查询当前权限范围内的任务或日志。
                service.list(productId, jobType, status, stage, page, size))));
    }

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping("/{jobId}")
    // 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
    @PreAuthorize("hasAuthority('index-job:manage')")
    // 在当前权限与命名空间范围内读取任务详情。
    public ResponseEntity<ApiResponse<ProductIndexJobResponse>> detail(
            // 声明或传递jobId（索引任务标识），保持调用参数与当前业务范围一致。
            @PathVariable String jobId) {
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResponse.ok(ProductIndexJobResponse.from(service.detail(jobId))));
    }

    // 把下方操作映射到声明的HTTP方法和路径。
    @PostMapping("/{jobId}/retry")
    // 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
    @PreAuthorize("hasAuthority('index-job:manage')")
    // 核验任务与关联事件满足重试规则后重新排队，权限复核与审计一起提交。
    public ResponseEntity<ApiResponse<ProductIndexJobRetryResponse>> retry(
            // 声明或传递jobId（索引任务标识），保持调用参数与当前业务范围一致。
            @PathVariable String jobId) {
        // 以HTTP 202表示后台任务或重试已受理，响应设置no-store。
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(org.springframework.http.CacheControl.noStore()).body(ApiResponse.ok(
                // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
                ProductIndexJobRetryResponse.from(service.retry(jobId))));
    }

    // 接口输出模型，将任务或搜索领域结果转换为安全、稳定的HTTP字段。
    public record ProductIndexJobPageResponse(
            // 声明或传递items（结果列表），保持调用参数与当前业务范围一致。
            List<ProductIndexJobResponse> items,
            // 声明或传递total（检索总数），保持调用参数与当前业务范围一致。
            long total,
            // 声明或传递page（页码或单路结果页），保持调用参数与当前业务范围一致。
            int page,
            // 声明或传递size（每页条数），保持调用参数与当前业务范围一致。
            int size) {

        // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
        static ProductIndexJobPageResponse from(
                // 声明或传递page（页码或单路结果页），保持调用参数与当前业务范围一致。
                com.example.smartmall.search.domain.ProductIndexJobPage page) {
            // 返回ProductIndexJobPageResponse对象。
            return new ProductIndexJobPageResponse(
                    // 从当前候选提取结果列表并转换为下一步需要的模型。
                    page.items().stream().map(ProductIndexJobResponse::from).toList(),
                    // 传递检索总数、页码或单路结果页、每页条数，用于当前结果组装或下一步核验。
                    page.total(), page.page(), page.size());
        }
    }

    // 接口输出模型，将任务或搜索领域结果转换为安全、稳定的HTTP字段。
    public record ProductIndexJobResponse(
            // 声明或传递id（业务标识），保持调用参数与当前业务范围一致。
            String id,
            // 声明或传递jobNo（索引任务编号），保持调用参数与当前业务范围一致。
            String jobNo,
            // 声明或传递jobType（索引任务类型），保持调用参数与当前业务范围一致。
            String jobType,
            // 声明或传递productId（商品标识），保持调用参数与当前业务范围一致。
            String productId,
            // 声明或传递outboxEventId（关联商品事件标识），保持调用参数与当前业务范围一致。
            String outboxEventId,
            // 声明或传递stage（索引任务处理阶段），保持调用参数与当前业务范围一致。
            String stage,
            // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
            String status,
            // 声明或传递progressPercent（任务完成百分比），保持调用参数与当前业务范围一致。
            int progressPercent,
            // 声明或传递retryCount（累计重试次数），保持调用参数与当前业务范围一致。
            int retryCount,
            // 声明或传递maxRetry（最大重试次数），保持调用参数与当前业务范围一致。
            int maxRetry,
            // 声明或传递targetVersion（事件目标业务版本），保持调用参数与当前业务范围一致。
            String targetVersion,
            // 声明或传递errorCode（固定错误码），保持调用参数与当前业务范围一致。
            String errorCode,
            // 声明或传递errorMessage（安全错误说明），保持调用参数与当前业务范围一致。
            String errorMessage,
            // 声明或传递startedAt（分路开始时间），保持调用参数与当前业务范围一致。
            LocalDateTime startedAt,
            // 声明或传递finishedAt（终态完成时间），保持调用参数与当前业务范围一致。
            LocalDateTime finishedAt,
            // 声明或传递createdAt（创建时间），保持调用参数与当前业务范围一致。
            LocalDateTime createdAt,
            // 声明或传递updatedAt（最后更新时间），保持调用参数与当前业务范围一致。
            LocalDateTime updatedAt) {

        // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
        static ProductIndexJobResponse from(
                // 声明或传递job（当前已读取的重建任务快照），保持调用参数与当前业务范围一致。
                com.example.smartmall.search.domain.ProductIndexJobSummary job) {
            // 返回ProductIndexJobResponse对象。
            return new ProductIndexJobResponse(
                    // 传递业务标识，用于当前结果组装或下一步核验。
                    Long.toUnsignedString(job.id()),
                    // 传递索引任务编号，用于当前结果组装或下一步核验。
                    job.jobNo(),
                    // 传递索引任务类型，用于当前结果组装或下一步核验。
                    job.jobType(),
                    // 传递商品标识，用于当前结果组装或下一步核验。
                    Long.toUnsignedString(job.productId()),
                    // 传递关联商品事件标识，用于当前结果组装或下一步核验。
                    job.outboxEventId() == null ? null : Long.toUnsignedString(job.outboxEventId()),
                    // 传递索引任务处理阶段，用于当前结果组装或下一步核验。
                    job.stage(),
                    // 传递当前状态，用于当前结果组装或下一步核验。
                    job.status(),
                    // 传递任务完成百分比，用于当前结果组装或下一步核验。
                    job.progressPercent(),
                    // 传递累计重试次数，用于当前结果组装或下一步核验。
                    job.retryCount(),
                    // 传递最大重试次数，用于当前结果组装或下一步核验。
                    job.maxRetry(),
                    // 传递事件目标业务版本，用于当前结果组装或下一步核验。
                    job.targetVersion() == null ? null : Long.toUnsignedString(job.targetVersion()),
                    // 仅允许已知固定任务错误码进入HTTP响应。
                    safeErrorCode(job.errorCode()),
                    // 由固定错误码选择安全说明，不返回存储在任务中的任意底层异常文本。
                    safeErrorMessage(job.errorCode()),
                    // 传递分路开始时间，用于当前结果组装或下一步核验。
                    job.startedAt(),
                    // 传递终态完成时间，用于当前结果组装或下一步核验。
                    job.finishedAt(),
                    // 传递创建时间，用于当前结果组装或下一步核验。
                    job.createdAt(),
                    // 传递最后更新时间，用于当前结果组装或下一步核验。
                    job.updatedAt());
        }

        // 仅允许已知固定任务错误码进入HTTP响应。
        private static String safeErrorCode(String errorCode) {
            // 固定错误码缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if (errorCode == null) {
                // 返回未设置值。
                return null;
            }
            // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
            try {
                // 返回本步骤结果：仅允许已知固定任务错误码进入HTTP响应。
                return ProductIndexFailure.valueOf(errorCode).name();
            // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
            } catch (IllegalArgumentException exception) {
                // 返回本步骤结果：仅允许已知固定任务错误码进入HTTP响应。
                return "INDEXING_FAILED";
            }
        }

        // 由固定错误码选择安全说明，不返回存储在任务中的任意底层异常文本。
        private static String safeErrorMessage(String errorCode) {
            // 固定错误码缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if (errorCode == null) {
                // 返回未设置值。
                return null;
            }
            // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
            try {
                // 返回本步骤结果：由固定错误码选择安全说明，不返回存储在任务中的任意底层异常文本。
                return switch (ProductIndexFailure.valueOf(errorCode)) {
                    // 此固定分支返回对应枚举或状态，外部输入不会变成动态执行表达式。
                    case EMBEDDING_UNAVAILABLE -> "Embedding service is currently unavailable.";
                    // 此固定分支返回对应枚举或状态，外部输入不会变成动态执行表达式。
                    case INDEX_UNAVAILABLE -> "Search index service is currently unavailable.";
                    // 保留模型额度耗尽的固定失败语义。
                    case MODEL_QUOTA_EXHAUSTED -> "Embedding provider quota is exhausted.";
                    // 将模型每日调用限额映射成固定重建失败码。
                    case MODEL_DAILY_CALL_LIMIT -> "The daily model call limit has been reached.";
                    // 此固定分支返回对应枚举或状态，外部输入不会变成动态执行表达式。
                    case WORKER_TIMEOUT -> "The product index worker exceeded its time limit.";
                    // 保留模型与索引维度不一致的固定失败语义。
                    case EMBEDDING_DIMENSION_MISMATCH -> "Embedding dimensions do not match the index.";
                    // 此固定分支返回对应枚举或状态，外部输入不会变成动态执行表达式。
                    case INVALID_PRODUCT_DOCUMENT -> "Product index document is invalid.";
                    // 此固定分支返回对应枚举或状态，外部输入不会变成动态执行表达式。
                    case LEASE_EXPIRED -> "The product index worker lease expired.";
                };
            // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
            } catch (IllegalArgumentException exception) {
                // 返回本步骤结果：由固定错误码选择安全说明，不返回存储在任务中的任意底层异常文本。
                return "Product indexing failed. Contact an administrator.";
            }
        }
    }

    // 接口输出模型，将任务或搜索领域结果转换为安全、稳定的HTTP字段。
    public record ProductIndexJobRetryResponse(
            // 声明或传递jobId（索引任务标识），保持调用参数与当前业务范围一致。
            String jobId,
            // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
            String status,
            // 声明或传递nextRetryAt（人工重试计划时间），保持调用参数与当前业务范围一致。
            LocalDateTime nextRetryAt) {

        // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
        static ProductIndexJobRetryResponse from(
                // 声明或传递result（当前业务处理结果），保持调用参数与当前业务范围一致。
                com.example.smartmall.search.domain.ProductIndexJobRetryResult result) {
            // 返回ProductIndexJobRetryResponse对象。
            return new ProductIndexJobRetryResponse(
                    // 传递索引任务标识、当前状态、人工重试计划时间，用于当前结果组装或下一步核验。
                    Long.toUnsignedString(result.jobId()), result.status(), result.nextRetryAt());
        }
    }
}
