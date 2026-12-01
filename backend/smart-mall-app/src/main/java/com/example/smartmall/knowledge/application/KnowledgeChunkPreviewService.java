// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeChunk：含原始页码、正文和摘要的分块结果。
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** Builds a bounded admin preview without persisting chunks or calling ES. */
// 注册由 Spring 注入的业务服务。
@Service
// 读取并校验版本原文，按页返回有限分块预览；需人工复核的文档不暴露片段正文。
public class KnowledgeChunkPreviewService {

    // 未传页码时从第一页开始。
    private static final int DEFAULT_PAGE = 1;
    // 未传分页大小时使用固定默认条数。
    private static final int DEFAULT_SIZE = 20;
    // 限制最大页码，避免无界偏移查询。
    private static final int MAX_PAGE = 10_000;
    // 限制单页结果数量，避免过量读取或暴露正文。
    private static final int MAX_SIZE = 50;

    // 声明或接收 documentService：版本原文读取与校验服务。
    private final KnowledgeVersionDocumentService documentService;
    // 声明或接收 chunkingService：文档分块服务。
    private final KnowledgeChunkingService chunkingService;
    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;

    // 构造KnowledgeChunkPreviewService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeChunkPreviewService(KnowledgeVersionDocumentService documentService,
            // 声明或接收 chunkingService：文档分块服务；authorization：知识管理实时权限校验服务。
            KnowledgeChunkingService chunkingService, KnowledgeManagementAuthorization authorization) {
        // 保存构造依赖：版本原文读取与校验服务。
        this.documentService = documentService;
        // 保存构造依赖：文档分块服务。
        this.chunkingService = chunkingService;
        // 保存构造依赖：知识管理实时权限校验服务。
        this.authorization = authorization;
    }

    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation = Propagation.NEVER)
    // 校验版本与分页并读取受保护原文，返回有限分块预览。
    public KnowledgeChunkPreview preview(String versionId, String page, String size) {
        // 计算并保存 id（记录标识）：parseId(versionId)（知识版本标识）。
        long id = parseId(versionId);
        // 计算并保存 pageNumber（文档原始页码）：parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE)（页码）。
        int pageNumber = parseBoundedInteger(page, "page", DEFAULT_PAGE, MAX_PAGE);
        // 计算并保存 pageSize（每页条数）：parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE)（每页条数）。
        int pageSize = parseBoundedInteger(size, "size", DEFAULT_SIZE, MAX_SIZE);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor=authorization.requireManager();
            // 声明或接收 document：解析后的文档。
            ParsedKnowledgeDocument document;
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 更新 document（解析后的文档）为优先解析内联原文，否则校验并解析已登记的私有文件。
                document = documentService.parseVersion(id);
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (KnowledgeDocumentParseException exception) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 向上层传播本次失败，避免报告业务成功。
                throw exception;
            }
            // 需人工复核的文档不进入自动分块或索引。
            if (document.requiresReview()) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 返回固定样本或只读集合。
                return new KnowledgeChunkPreview(document.title(), true, 0, List.of(),
                        // 声明或接收 pageSize：每页条数。
                        pageNumber, pageSize);
            }
            // 计算并保存 chunks（含原始页码、正文和摘要的分块结果查询结果集合）：文档分块服务中的当前知识片段。
            List<KnowledgeChunk> chunks = chunkingService.chunk(document);
            // 计算并保存 from（分页切片起始下标）：Math.min((pageNumber - 1) * pageSize, chunks.size())（文档原始页码、每页条数、含原始页码、正文和摘要的分块结果查询结果集合）。
            int from = Math.min((pageNumber - 1) * pageSize, chunks.size());
            // 计算并保存 to（分页切片结束下标）：Math.min(from + pageSize, chunks.size())（分页切片起始下标、每页条数、含原始页码、正文和摘要的分块结果查询结果集合）。
            int to = Math.min(from + pageSize, chunks.size());
            // 计算并保存 items（本页返回条目）：chunks.subList(from, to).stream()（含原始页码、正文和摘要的分块结果查询结果集合、分页切片起始下标、分页切片结束下标）。
            List<KnowledgeChunkPreviewItem> items = chunks.subList(from, to).stream()
                    // 把当前条目转换为目标响应或片段数据，保留标识、正文来源与状态对应关系。
                    .map(KnowledgeChunkPreviewItem::from)
                    // 将当前转换后的条目收集为业务结果列表。
                    .toList();
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            authorization.recheck(actor);
            // 返回KnowledgeChunkPreview 数据。
            return new KnowledgeChunkPreview(document.title(), false, chunks.size(), items,
                    // 声明或接收 pageSize：每页条数。
                    pageNumber, pageSize);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch(DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }

    // 解析支持范围内的标识，拒绝格式错误或溢出。
    private long parseId(String value) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 请求参数校验失败的错误。
            throw validation("versionId is required.");
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 id（记录标识）：Long.parseUnsignedLong(value.trim())（待校验值）。
            long id=Long.parseUnsignedLong(value.trim());
            // 条件 id<=0 决定当前分支；条件触发则把格式、符号或数值溢出纳入标识校验失败处理。
            if(id<=0)throw new NumberFormatException();
            // 返回记录标识。
            return id;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 请求参数校验失败的错误。
            throw validation("versionId must be an unsigned integer within the supported ID range.");
        }
    }

    // 未传时使用默认值，已传时要求整数且落在分页边界内。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回未传参数时的默认值。
            return defaultValue;
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 number（解析后的整数）：Integer.parseInt(value.trim())（待校验值）。
            int number = Integer.parseInt(value.trim());
            // 根据允许上限判断是否进入本分支（number < 1 || number > maximum)）。
            if (number < 1 || number > maximum) {
                // 把格式、符号或数值溢出纳入标识校验失败处理。
                throw new NumberFormatException();
            }
            // 返回解析后的整数。
            return number;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 请求参数校验失败的错误。
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    // 构造请求参数校验失败的错误。
    private ApiException validation(String message) {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 带标题、复核标记与分页边界的分块预览。
    public record KnowledgeChunkPreview(
            // 声明或接收 title：知识标题。
            String title,
            // 声明 requiresReview，承载当前方法或结果结构的对应业务数据。
            boolean requiresReview,
            // 声明或接收 total：总量。
            int total,
            // 声明或接收 items：本页返回条目。
            List<KnowledgeChunkPreviewItem> items,
            // 声明或接收 page：页码。
            int page,
            // 声明或接收 size：每页条数。
            int size) {

        // 构造KnowledgeChunkPreview，保存依赖或校验数据快照，供后续业务处理使用。
        public KnowledgeChunkPreview {
            // 保存集合不可变副本，避免外部修改已经核验的业务快照。
            items = List.copyOf(items);
        }
    }

    // 有限预览中的片段序号、原始页码、正文及摘要。
    public record KnowledgeChunkPreviewItem(
            // 声明或接收 chunkNo：从 1 起的片段序号。
            int chunkNo,
            // 声明或接收 pageNumber：文档原始页码。
            Integer pageNumber,
            // 声明或接收 content：知识正文。
            String content,
            // 声明或接收 contentHash：内容摘要。
            String contentHash) {

        // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
        static KnowledgeChunkPreviewItem from(KnowledgeChunk chunk) {
            // 返回KnowledgeChunkPreviewItem 数据。
            return new KnowledgeChunkPreviewItem(chunk.chunkNo(), chunk.pageNumber(),
                    // 传入当前知识片段的知识正文，供当前对象映射或边界校验使用。
                    chunk.content(), chunk.contentHash());
        }
    }
}
