// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入商品媒体主键分配端口。
import com.example.smartmall.catalog.domain.ProductMediaIdGenerator;
// 引入商品媒体持久化访问端口。
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
// 引入有效商品媒体文件及 MIME 类型。
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository.FileRecord;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductWriteRepository;
// 引入商品数据库记录。
import com.example.smartmall.catalog.domain.ProductWriteRepository.ProductRecord;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入去重集合。
import java.util.Set;
// 引入统一处理数据库访问故障。
import org.springframework.dao.DataAccessException;
// 引入将数据库唯一键冲突转换为业务冲突。
import org.springframework.dao.DuplicateKeyException;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入统一处理事务故障。
import org.springframework.transaction.TransactionException;
// 引入事务隔离级别。
import org.springframework.transaction.annotation.Isolation;
// 引入事务传播方式。
import org.springframework.transaction.annotation.Propagation;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 维护商品与有效媒体文件的关联：限制可编辑状态、校验 MIME 类型与唯一主图，并同步提升商品版本。
public class ProductMediaWriteService {

    // 仅允许草稿与下架商品编辑 SKU 或媒体。
    private static final Set<String> EDITABLE_PRODUCT_STATUSES = Set.of("DRAFT", "OFF_SALE");
    // 支持图片、视频和 PDF 文档三种媒体类型。
    private static final Set<String> MEDIA_TYPES = Set.of("IMAGE", "VIDEO", "DOCUMENT");

    // 商品主体写入端口。
    private final ProductWriteRepository productRepository;
    // 商品媒体关联写入端口。
    private final ProductMediaWriteRepository mediaRepository;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 业务标识生成器。
    private final ProductMediaIdGenerator idGenerator;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入商品媒体处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public ProductMediaWriteService(
            // 商品主体写入端口。
            ProductWriteRepository productRepository,
            // 商品媒体关联写入端口。
            ProductMediaWriteRepository mediaRepository,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository,
            // 业务标识生成器。
            ProductMediaIdGenerator idGenerator,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的商品主体写入端口。
        this.productRepository = productRepository;
        // 保存注入的商品媒体关联写入端口。
        this.mediaRepository = mediaRepository;
        // 保存注入的商品管理详情与实时权限读取端口。
        this.administrationRepository = administrationRepository;
        // 保存注入的业务标识生成器。
        this.idGenerator = idGenerator;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验商品媒体创建输入与当前权限，写入数据后重新读取完整管理结果。
    public ManagedProductDetail create(long productId, CreateProductMediaCommand command) {
        // 设置媒体类型：将媒体类型转成大写，并限定为图片、视频或文档。
        String mediaType = normalizeMediaType(command.mediaType());
        // 显示排序值不能为负，拒绝该写入请求。
        if (command.sortOrder() < 0) {
            // 抛出错误：显示排序值不能为负。
            throw validation("sort must be greater than or equal to 0.");
        }
        // 非图片媒体被设置为主图，拒绝该关联。
        if (command.main() && !"IMAGE".equals(mediaType)) {
            // 抛出错误：只有图片可以被设置为商品主图。
            throw validation("Only an image can be the product main media.");
        }
        // 设置媒体替代说明：规范化可选媒体替代文本，并限制最多 255 个字符。
        String altText = normalizeAltText(command.altText());
        // 在事务内检查当前权限并完成商品媒体读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置商品记录：加行锁读取父商品，供子资源操作检查状态与商品版本。
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            // 商品不存在，先复核权限再返回不存在错误。
            if (product == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：指定商品不存在。
                throw productNotFound();
            }
            // 父商品版本与请求不一致，拒绝修改子资源。
            if (product.version() != command.expectedProductVersion()) {
                // 抛出错误：商品版本已被其他请求修改。
                throw conflict("Product was changed by another request.");
            }
            // 商品处于待审核或上架状态，禁止修改 SKU 或媒体。
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：只有草稿或下架商品允许修改媒体。
                throw business("Media changes require a DRAFT or OFF_SALE product.");
            }
            // 设置已读取的有效媒体文件：只读取有效且未删除的 PRODUCT_MEDIA 文件及 MIME 类型。
            FileRecord file = mediaRepository.findActiveProductMediaFile(command.fileId()).orElse(null);
            // 没有找到有效商品媒体文件，拒绝关联。
            if (file == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：必须使用当前有效的商品媒体文件。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Active product media file was not found.");
            }
            // 声明的媒体类型与已上传文件 MIME 不匹配，拒绝关联。
            if (!contentTypeMatches(mediaType, file.contentType())) {
                // 抛出错误：媒体类型必须和文件 MIME 类型匹配。
                throw validation("mediaType does not match the file content type.");
            }
            // 补齐条件更新的字段与版本参数，失败分支按当前资源或版本冲突处理。
            if (mediaRepository.existsAssociation(productId, command.fileId())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：同一文件不能重复关联同一商品。
                throw conflict("The file is already associated with this product.");
            }
            // 在事务内检查当前权限并完成商品媒体读写，统一处理持久化故障。
            try {
                // 本次关联要成为主图，先清除已有主图标记。
                if (command.main()) {
                    // 清除已有主图标志，保证本次主图替换满足唯一性约束。
                    mediaRepository.clearMain(productId);
                }
                // 将已校验的商品媒体字段写入数据库。
                mediaRepository.insert(
                        // 向当前命令、记录或响应传入文件 ID。
                        idGenerator.nextId(), productId, command.fileId(), mediaType,
                        // 向当前命令、记录或响应传入是否作为商品主图、显示排序值。
                        command.main(), command.sortOrder(), altText);
                // 向当前命令、记录或响应传入调用方持有的商品版本、命令中的操作者 ID。
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：媒体关联或主图唯一性发生冲突。
                throw conflict("The product media association or main image conflicts.");
            }
            // 设置创建后重新读取的完整记录：重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
            var created = requireDetail(productId, actor);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回创建后重新读取的完整记录。
            return created;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验当前权限、商品媒体状态与期望版本，按请求语义更新字段并回读结果。
    public ManagedProductDetail replace(
            // 商品 ID。
            long productId, long fileId, ReplaceProductMediaCommand command) {
        // 设置媒体类型：将媒体类型转成大写，并限定为图片、视频或文档。
        String mediaType = normalizeMediaType(command.mediaType());
        // 显示排序值不能为负，拒绝该写入请求。
        if (command.sortOrder() < 0) {
            // 抛出错误：显示排序值不能为负。
            throw validation("sort must be greater than or equal to 0.");
        }
        // 非图片媒体被设置为主图，拒绝该关联。
        if (command.main() && !"IMAGE".equals(mediaType)) {
            // 抛出错误：只有图片可以被设置为商品主图。
            throw validation("Only an image can be the product main media.");
        }
        // 设置媒体替代说明：规范化可选媒体替代文本，并限制最多 255 个字符。
        String altText = normalizeAltText(command.altText());
        // 在事务内检查当前权限并完成商品媒体读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置商品记录：加行锁读取父商品，供子资源操作检查状态与商品版本。
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            // 商品不存在，先复核权限再返回不存在错误。
            if (product == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：指定商品不存在。
                throw productNotFound();
            }
            // 父商品版本与请求不一致，拒绝修改子资源。
            if (product.version() != command.expectedProductVersion()) {
                // 抛出错误：商品版本已被其他请求修改。
                throw conflict("Product was changed by another request.");
            }
            // 商品处于待审核或上架状态，禁止修改 SKU 或媒体。
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：只有草稿或下架商品允许修改媒体。
                throw business("Media changes require a DRAFT or OFF_SALE product.");
            }
            // 加锁后没有找到该商品媒体关联，复核权限后报告不存在。
            if (mediaRepository.findForUpdate(productId, fileId).isEmpty()) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：商品与该文件的媒体关联不存在。
                throw mediaNotFound();
            }
            // 设置已读取的有效媒体文件：只读取有效且未删除的 PRODUCT_MEDIA 文件及 MIME 类型。
            FileRecord file = mediaRepository.findActiveProductMediaFile(fileId).orElse(null);
            // 没有找到有效商品媒体文件，拒绝关联。
            if (file == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：必须使用当前有效的商品媒体文件。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Active product media file was not found.");
            }
            // 声明的媒体类型与已上传文件 MIME 不匹配，拒绝关联。
            if (!contentTypeMatches(mediaType, file.contentType())) {
                // 抛出错误：媒体类型必须和文件 MIME 类型匹配。
                throw validation("mediaType does not match the file content type.");
            }
            // 在事务内检查当前权限并完成商品媒体读写，统一处理持久化故障。
            try {
                // 本次关联要成为主图，先清除已有主图标记。
                if (command.main()) {
                    // 清除已有主图标志，保证本次主图替换满足唯一性约束。
                    mediaRepository.clearMain(productId);
                }
                // 尝试更新指定商品媒体关联，没有匹配关联时返回不存在错误。
                if (!mediaRepository.update(
                        // 向当前命令、记录或响应传入是否作为商品主图、显示排序值。
                        productId, fileId, mediaType, command.main(), command.sortOrder(), altText)) {
                    // 抛出错误：商品与该文件的媒体关联不存在。
                    throw mediaNotFound();
                }
                // 向当前命令、记录或响应传入调用方持有的商品版本、命令中的操作者 ID。
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：主图唯一性发生冲突。
                throw conflict("The product main image conflicts.");
            }
            // 设置更新后重新读取的完整记录：重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
            var updated = requireDetail(productId, actor);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回更新后重新读取的完整记录。
            return updated;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 解除商品媒体关联，校验商品版本并提升父商品版本。
    public void delete(long productId, long fileId, long expectedProductVersion, long actorUserId) {
        // 期望商品版本不能为负数，拒绝修改子资源。
        if (expectedProductVersion < 0) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation("productVersion must be greater than or equal to 0.");
        }
        // 在事务内检查当前权限并完成商品媒体读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 传入操作者与当前登录用户不一致，拒绝身份冒用。
            if (actor != actorUserId) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置商品记录：加行锁读取父商品，供子资源操作检查状态与商品版本。
            ProductRecord product = productRepository.findForUpdate(productId).orElse(null);
            // 商品不存在，先复核权限再返回不存在错误。
            if (product == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：指定商品不存在。
                throw productNotFound();
            }
            // 父商品版本与请求不一致，拒绝修改子资源。
            if (product.version() != expectedProductVersion) {
                // 抛出错误：商品版本已被其他请求修改。
                throw conflict("Product was changed by another request.");
            }
            // 商品处于待审核或上架状态，禁止修改 SKU 或媒体。
            if (!EDITABLE_PRODUCT_STATUSES.contains(product.status())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：只有草稿或下架商品允许修改媒体。
                throw business("Media changes require a DRAFT or OFF_SALE product.");
            }
            // 加锁后没有找到该商品媒体关联，复核权限后报告不存在。
            if (mediaRepository.findForUpdate(productId, fileId).isEmpty()) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：商品与该文件的媒体关联不存在。
                throw mediaNotFound();
            }
            // 未删除到指定商品媒体关联，按关联不存在处理。
            if (!mediaRepository.delete(productId, fileId)) {
                // 抛出错误：商品与该文件的媒体关联不存在。
                throw mediaNotFound();
            }
            // 提升父商品版本，把本次 SKU 或媒体变化纳入商品并发控制。
            bumpProduct(productId, expectedProductVersion, actorUserId);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 统一校验并整理商品媒体写入所需字段，生成规范化的内部结果。
    private NormalizedMedia normalize(
            // 原始媒体类型。
            String rawMediaType,
            // 是否作为商品主图。
            boolean main,
            // 显示排序值。
            int sortOrder,
            // 原始媒体替代说明。
            String rawAltText,
            // 已读取的有效媒体文件。
            FileRecord file) {
        // 设置媒体类型：将媒体类型转成大写，并限定为图片、视频或文档。
        String mediaType = normalizeMediaType(rawMediaType);
        // 显示排序值不能为负，拒绝该输入。
        if (sortOrder < 0) {
            // 抛出错误：显示排序值不能为负。
            throw validation("sort must be greater than or equal to 0.");
        }
        // 只有图片能作为主媒体，拒绝视频或文档的主图标记。
        if (main && !"IMAGE".equals(mediaType)) {
            // 抛出错误：只有图片可以被设置为商品主图。
            throw validation("Only an image can be the product main media.");
        }
        // 声明的媒体类型与已上传文件 MIME 不匹配，拒绝关联。
        if (!contentTypeMatches(mediaType, file.contentType())) {
            // 抛出错误：媒体类型必须和文件 MIME 类型匹配。
            throw validation("mediaType does not match the file content type.");
        }
        // 返回规范化商品媒体写入字段。
        return new NormalizedMedia(mediaType, main, sortOrder, normalizeAltText(rawAltText));
    }

    // 将媒体类型转成大写，并限定为图片、视频或文档。
    private String normalizeMediaType(String rawMediaType) {
        // 媒体类型缺省时设为空串供后续拒绝，否则去空白并统一大写。
        String mediaType = rawMediaType == null
                ? ""
                : rawMediaType.trim().toUpperCase(Locale.ROOT);
        // 媒体类型不属于 IMAGE、VIDEO 或 DOCUMENT，拒绝保存。
        if (!MEDIA_TYPES.contains(mediaType)) {
            // 抛出错误：媒体类型只能是图片、视频或文档。
            throw validation("mediaType must be IMAGE, VIDEO, or DOCUMENT.");
        }
        // 返回媒体类型。
        return mediaType;
    }

    // 规范化可选媒体替代文本，并限制最多 255 个字符。
    private String normalizeAltText(String rawAltText) {
        // 设置媒体替代说明：去掉两端空白的替代文本，未提供时保留 null。
        String altText = rawAltText == null ? null : rawAltText.trim();
        // 替代文本去空白后为空，将其统一为 null。
        if (altText != null && altText.isEmpty()) {
            // 设置媒体替代说明：空值，表示该可选字段未设置。
            altText = null;
        }
        // 替代文本超过 255 个字符，拒绝保存。
        if (altText != null && altText.length() > 255) {
            // 抛出错误：媒体替代文本最多 255 个字符。
            throw validation("altText must not exceed 255 characters.");
        }
        // 返回媒体替代说明。
        return altText;
    }

    // 按媒体类型核验文件 MIME：图片 image/、视频 video/、文档 application/pdf。
    private boolean contentTypeMatches(String mediaType, String rawContentType) {
        // 文件 MIME 缺省时视为空串，否则去空白并统一小写后匹配媒体类型。
        String contentType = rawContentType == null
                ? ""
                : rawContentType.trim().toLowerCase(Locale.ROOT);
        // 返回根据受控枚举或属性类型选择对应的处理分支。
        return switch (mediaType) {
            // 对图片媒体使用对应的规范化、显示或排序规则。
            case "IMAGE" -> contentType.startsWith("image/");
            // 对视频媒体使用对应的规范化、显示或排序规则。
            case "VIDEO" -> contentType.startsWith("video/");
            // 对文档媒体使用对应的规范化、显示或排序规则。
            case "DOCUMENT" -> "application/pdf".equals(contentType);
            // 其余取值按当前字段的默认转换规则处理。
            default -> false;
        };
    }

    // 用期望商品版本提升父商品版本，防止 SKU 或媒体变更覆盖并发编辑。
    private void bumpProduct(long productId, long expectedVersion, long actorUserId) {
        // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
        if (!productRepository.bumpVersion(productId, expectedVersion, actorUserId)) {
            // 抛出错误：商品版本已被其他请求修改。
            throw conflict("Product was changed by another request.");
        }
    }

    // 重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
    private ManagedProductDetail requireDetail(long productId) {
        // 返回从商品管理或公开仓储重新读取商品完整详情。
        return administrationRepository.findDetail(productId)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(this::productNotFound);
    }

    // 重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
    private ManagedProductDetail requireDetail(long productId, long actor) {
        // 设置商品详情：从商品管理或公开仓储重新读取商品完整详情。
        var detail = administrationRepository.findDetail(productId).orElse(null);
        // 写入后无法重新读取商品详情，先复核权限再返回错误。
        if (detail == null) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：指定商品不存在。
            throw productNotFound();
        }
        // 返回商品详情。
        return detail;
    }

    // 重新读取登录用户及当前目录管理权限，拒绝未登录或权限已失效的操作者。
    private long authorize() {
        // 设置已通过权限校验的操作者 ID：当前请求中已认证且用户 ID 有效的登录主体。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已通过校验的登录主体取得用户 ID。
                .userId();
        // 当前用户已不具备目录管理权限，拒绝操作。
        if (!administrationRepository.mayManage(actor)) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
        // 返回已通过权限校验的操作者 ID。
        return actor;
    }

    // 再次授权并核对操作者未变化，使权限撤销或身份切换不会被本次查询结果掩盖。
    private void recheck(long actor) {
        // 再次授权后用户身份发生变化，拒绝本次结果。
        if (authorize() != actor) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
    }

    // 构建目录管理权限不足错误。
    private ApiException denied() {
        // 返回目录管理权限不足对应的统一 API 异常。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 把数据库或事务故障转换为依赖暂不可用错误。
    private ApiException unavailable() {
        // 返回数据库、事务或依赖暂时不可用对应的统一 API 异常。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product administration is currently unavailable.");
    }

    // 构建商品不存在错误。
    private ApiException productNotFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Product was not found.");
    }

    // 构建商品媒体关联不存在错误。
    private ApiException mediaNotFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,
                "Product media association was not found.");
    }

    // 构建参数校验失败错误，并保留具体字段原因。
    private ApiException validation(String message) {
        // 返回输入不满足字段约束对应的统一 API 异常。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 构建版本或唯一性冲突错误。
    private ApiException conflict(String message) {
        // 返回数据版本或唯一性冲突对应的统一 API 异常。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }

    // 构建当前状态或引用关系不允许操作的业务规则错误。
    private ApiException business(String message) {
        // 返回当前业务状态不允许该操作对应的统一 API 异常。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    // 定义规范化商品媒体写入字段。
    private record NormalizedMedia(
            // 媒体类型。
            String mediaType, boolean main, int sortOrder, String altText) {
    }
}
