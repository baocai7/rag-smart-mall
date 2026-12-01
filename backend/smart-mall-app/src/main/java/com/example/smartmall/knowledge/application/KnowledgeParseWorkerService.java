// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeParseResultRepository：定义KnowledgeParse的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeParseResultRepository;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 Logger：业务日志记录。
import org.slf4j.Logger;
// 引入 LoggerFactory：业务日志记录。
import org.slf4j.LoggerFactory;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;

/** Executes only the parse stage for a worker-owned knowledge indexing lease. */
// 注册由 Spring 注入的业务服务。
@Service
// 仅处理持有租约任务的解析阶段，区分解析成功、不可读文档与需人工复核的结果。
public class KnowledgeParseWorkerService {

    // 计算并保存 LOG（本类日志记录器）：LoggerFactory.getLogger(KnowledgeParseWorkerService.class)。
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeParseWorkerService.class);

    // 声明或接收 documentService：版本原文读取与校验服务。
    private final KnowledgeVersionDocumentService documentService;
    // 声明或接收 resultRepository：带租约保护的文档解析结果仓储。
    private final KnowledgeParseResultRepository resultRepository;

    // 构造KnowledgeParseWorkerService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeParseWorkerService(KnowledgeVersionDocumentService documentService,
            // 声明或接收 resultRepository：带租约保护的文档解析结果仓储。
            KnowledgeParseResultRepository resultRepository) {
        // 保存构造依赖：版本原文读取与校验服务。
        this.documentService = documentService;
        // 保存构造依赖：带租约保护的文档解析结果仓储。
        this.resultRepository = resultRepository;
    }

    // 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
    public ParseWorkerResult process(KnowledgeIndexJobClaim claim, String workerId) {
        // 计算并保存 normalizedWorkerId（校验后的 worker 标识）：normalizeWorkerId(workerId)（本次领取任务的唯一 worker 标识）。
        String normalizedWorkerId = normalizeWorkerId(workerId);
        // 根据知识版本标识判断是否进入本分支（claim == null || claim.versionId() <= 0 || claim.id() <= 0)）。
        if (claim == null || claim.versionId() <= 0 || claim.id() <= 0) {
            // 请求参数校验失败的错误。
            throw validation("A valid knowledge index job claim is required.");
        }
        // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.PENDING）。
        if (claim.stage() != KnowledgeIndexStage.PENDING
                // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.PARSE)）；此项与上方条件共同决定是否允许继续。
                && claim.stage() != KnowledgeIndexStage.PARSE) {
            // 请求参数校验失败的错误。
            throw validation("Only pending or parse-stage knowledge jobs can be parsed.");
        }
        // 计算并保存 startedAt（开始时间）：now()（当前 UTC 时间）。
        LocalDateTime startedAt = now();
        // 根据校验后的 worker 标识判断是否进入本分支（!resultRepository.markParsing(claim.id(), claim.versionId(), normalizedWorkerId, startedAt))）。
        if (!resultRepository.markParsing(claim.id(), claim.versionId(), normalizedWorkerId, startedAt)) {
            // 当前状态或并发版本与预期不符。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "The knowledge index job lease is no longer valid for parsing.");
        }
        // 声明或接收 document：解析后的文档。
        ParsedKnowledgeDocument document;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 更新 document（解析后的文档）为优先解析内联原文，否则校验并解析已登记的私有文件。
            document = documentService.parseVersion(claim.versionId());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (KnowledgeDocumentParseException exception) {
            // 在有效 worker 租约保护下保存固定解析失败码和说明。
            recordFailure(claim, normalizedWorkerId, exception.code(), safeMessage(exception));
            // 返回解析后状态及页数和字符统计。
            return new ParseWorkerResult("FAILED", 0, 0);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (RuntimeException exception) {
            // 根据本次捕获的异常判断是否进入本分支（exception instanceof ApiException apiException）。
            if (exception instanceof ApiException apiException
                    // 根据稳定业务错误码判断是否进入本分支（apiException.errorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE)）；此项与上方条件共同决定是否允许继续。
                    && apiException.errorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE) {
                // The executor owns bounded dependency retries; corrupt documents still fail below.
                // 向上层传播本次失败，避免报告业务成功。
                throw apiException;
            }
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            LOG.warn("knowledge_parse_worker_failed jobId={} versionId={} exceptionType={}",
                    // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段在有效领取凭据下处理当前 worker 对应的知识索引阶段。
                    Long.toUnsignedString(claim.id()), Long.toUnsignedString(claim.versionId()),
                    // 读取本次捕获的异常提供的 getClass 值，供当前校验或结果映射使用。
                    exception.getClass().getSimpleName());
            // 在有效 worker 租约保护下保存固定解析失败码和说明。
            recordFailure(claim, normalizedWorkerId, "DOCUMENT_PARSE_FAILED", "Knowledge document could not be parsed.");
            // 返回解析后状态及页数和字符统计。
            return new ParseWorkerResult("FAILED", 0, 0);
        }
        // 需人工复核的文档不进入自动分块或索引。
        if (document.requiresReview()) {
            // 根据校验后的 worker 标识判断是否进入本分支（!resultRepository.recordNeedsReview(claim.id(), claim.versionId(), normalizedWorkerId,）。
            if (!resultRepository.recordNeedsReview(claim.id(), claim.versionId(), normalizedWorkerId,
                    // 为当前构造或调用提供解析后的文档。
                    "DOCUMENT_NEEDS_REVIEW", "Knowledge document requires manual review.",
                    // 传入解析后的文档的文档解析器版本标识，供当前对象映射或边界校验使用。
                    document.parserVersion(), document.pages().size(), document.charCount(), now())) {
                //  worker 已不再持有有效任务租约的冲突错误。
                throw leaseConflict();
            }
            // 返回解析后状态及页数和字符统计。
            return new ParseWorkerResult("NEEDS_REVIEW", document.pages().size(), document.charCount());
        }
        // 根据校验后的 worker 标识判断是否进入本分支（!resultRepository.recordSuccess(claim.id(), claim.versionId(), normalizedWorkerId,）。
        if (!resultRepository.recordSuccess(claim.id(), claim.versionId(), normalizedWorkerId,
                // 传入解析后的文档的文档解析器版本标识，供当前对象映射或边界校验使用。
                document.parserVersion(), document.pages().size(), document.charCount(), now())) {
            //  worker 已不再持有有效任务租约的冲突错误。
            throw leaseConflict();
        }
        // 返回解析后状态及页数和字符统计。
        return new ParseWorkerResult("INDEXING", document.pages().size(), document.charCount());
    }

    // 在有效 worker 租约保护下保存固定解析失败码和说明。
    private void recordFailure(KnowledgeIndexJobClaim claim, String workerId,
            // 声明或接收 code：业务编码或错误码；message：错误说明。
            String code, String message) {
        // 根据带租约保护的文档解析结果仓储判断是否进入本分支（!resultRepository.recordFailure(claim.id(), claim.versionId(), workerId,）。
        if (!resultRepository.recordFailure(claim.id(), claim.versionId(), workerId,
                // 读取 UTC 时间用于数据库状态或租约比较。
                code, message, now())) {
            //  worker 已不再持有有效任务租约的冲突错误。
            throw leaseConflict();
        }
    }

    // 为解析异常补默认消息并限制存储长度。
    private String safeMessage(Exception exception) {
        // 计算并保存 message（错误说明）：exception.getMessage()（本次捕获的异常）。
        String message = exception.getMessage();
        // 根据错误说明判断是否进入本分支（message == null || message.isBlank())）。
        if (message == null || message.isBlank()) {
            // 返回"Knowledge document could not be parsed."。
            return "Knowledge document could not be parsed.";
        }
        // 返回message.length() > 2000 ? message.substring(0, 2000) : message（错误说明）。
        return message.length() > 2000 ? message.substring(0, 2000) : message;
    }

    // 规范化 worker 标识并要求长度为 1 到 128 字符。
    private String normalizeWorkerId(String workerId) {
        // 计算并保存 normalized（规范化后的值）：workerId == null ? "" : workerId.trim()（本次领取任务的唯一 worker 标识）。
        String normalized = workerId == null ? "" : workerId.trim();
        // 根据规范化后的值判断是否进入本分支（normalized.isEmpty() || normalized.length() > 128)）。
        if (normalized.isEmpty() || normalized.length() > 128) {
            // 请求参数校验失败的错误。
            throw validation("workerId must contain 1 to 128 characters.");
        }
        // 返回规范化后的值。
        return normalized;
    }

    // 读取 UTC 时间用于数据库状态或租约比较。
    private LocalDateTime now() {
        // 返回LocalDateTime中的当前 UTC 时间。
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    // 构造请求参数校验失败的错误。
    private ApiException validation(String message) {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 构造 worker 已不再持有有效任务租约的冲突错误。
    private ApiException leaseConflict() {
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "The knowledge index job lease is no longer valid.");
    }

    // 解析后版本状态和页数、字符数统计。
    public record ParseWorkerResult(String versionStatus, int pageCount, int charCount) {
    }
}
