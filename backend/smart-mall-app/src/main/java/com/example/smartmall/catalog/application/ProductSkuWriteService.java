// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入SKU主键分配端口。
import com.example.smartmall.catalog.domain.ProductSkuIdGenerator;
// 引入SKU持久化访问端口。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
// 引入类目绑定的 SKU 属性类型、选项及必填定义。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuAttributeDefinition;
// 引入SKU数据库记录。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuRecord;
// 引入待写入规格明细表的属性和值。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository.SkuSpecValue;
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
// 引入JSON 编解码失败处理。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入JSON 泛型目标类型。
import com.fasterxml.jackson.core.type.TypeReference;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入禁止价格发生隐式舍入。
import java.math.RoundingMode;
// 引入固定 UTF-8 文本编码。
import java.nio.charset.StandardCharsets;
// 引入SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入摘要算法不可用时的失败处理。
import java.security.NoSuchAlgorithmException;
// 引入可扩展列表。
import java.util.ArrayList;
// 引入稳定的多字段排序规则。
import java.util.Comparator;
// 引入按键查询的数据索引。
import java.util.HashMap;
// 引入保持插入顺序的映射。
import java.util.LinkedHashMap;
// 引入有序列表。
import java.util.List;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入键值映射。
import java.util.Map;
// 引入去重集合。
import java.util.Set;
// 引入正则表达式规则。
import java.util.regex.Pattern;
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
// 维护商品 SKU 与规格明细：仅允许草稿或下架商品修改，按类目模板校验规格，并以规范 JSON 摘要阻止重复规格组合。
public class ProductSkuWriteService {

    // 限制 SKU 编码为字母、数字、下划线或连字符，长度不超过 64。
    private static final Pattern SKU_CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,63}");
    // 校验非负价格的十进制格式，最多保留两位小数。
    private static final Pattern PRICE = Pattern.compile("[0-9]{1,10}(\\.[0-9]{1,2})?");
    // 数据库价格字段允许的最大值。
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    // 仅允许草稿与下架商品编辑 SKU 或媒体。
    private static final Set<String> EDITABLE_PRODUCT_STATUSES = Set.of("DRAFT", "OFF_SALE");

    // 商品主体写入端口。
    private final ProductWriteRepository productRepository;
    // SKU 与规格明细写入端口。
    private final ProductSkuWriteRepository skuRepository;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 业务标识生成器。
    private final ProductSkuIdGenerator idGenerator;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入SKU处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public ProductSkuWriteService(
            // 商品主体写入端口。
            ProductWriteRepository productRepository,
            // SKU 与规格明细写入端口。
            ProductSkuWriteRepository skuRepository,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository,
            // 业务标识生成器。
            ProductSkuIdGenerator idGenerator,
            // JSON 序列化与解析工具。
            ObjectMapper objectMapper,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的商品主体写入端口。
        this.productRepository = productRepository;
        // 保存注入的SKU 与规格明细写入端口。
        this.skuRepository = skuRepository;
        // 保存注入的商品管理详情与实时权限读取端口。
        this.administrationRepository = administrationRepository;
        // 保存注入的业务标识生成器。
        this.idGenerator = idGenerator;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验SKU创建输入与当前权限，写入数据后重新读取完整管理结果。
    public SkuMutationResult create(long productId, CreateProductSkuCommand command) {
        // 设置SKU 编码：统一 SKU 编码为大写，检查允许字符与最大长度。
        String skuCode = normalizeSkuCode(command.skuCode());
        // 设置SKU 条码：规范化可选 SKU 条码，空白条码转为 null，最多 64 个字符。
        String barcode = normalizeBarcode(command.barcode());
        // 设置销售价：校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
        BigDecimal salePrice = normalizePrice(command.salePrice(), false, "salePrice");
        // 设置市场参考价：校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
        BigDecimal marketPrice = normalizePrice(command.marketPrice(), true, "marketPrice");
        // SKU 重量未提供或为负，拒绝保存。
        if (command.weightGrams() == null || command.weightGrams() < 0) {
            // 抛出错误：重量必须提供且不能为负。
            throw validation("weightGrams must be greater than or equal to 0.");
        }
        // 向当前命令、记录或响应传入显示排序值。
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        // 显示排序值不能为负，拒绝该输入。
        if (sortOrder < 0) {
            // 抛出错误：显示排序值不能为负。
            throw validation("sort must be greater than or equal to 0.");
        }
        // 向当前命令、记录或响应传入是否启用。
        boolean enabled = command.enabled() == null || command.enabled();
        // 在事务内检查当前权限并完成SKU读写，统一处理持久化故障。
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
                // 抛出错误：只有草稿或下架商品允许修改 SKU。
                throw business("SKU changes require a DRAFT or OFF_SALE product.");
            }
            // 设置SKU ID：为本次新资源或事件生成唯一标识。
            long skuId = idGenerator.nextId();
            // 向当前命令、记录或响应传入类目 ID、规格属性和值。
            NormalizedSpecs specs = normalizeSpecs(product.categoryId(), command.specs());
            // 设置规范化后的值：规范化 SKU 写入字段及规格。
            NormalizedSku normalized = new NormalizedSku(
                    skuCode, barcode, specs.json(), sha256(specs.json()), salePrice, marketPrice,
                    command.weightGrams(), enabled ? "ENABLED" : "DISABLED", sortOrder, specs.values());
            // 在写入前检查 SKU 编码、条码和规范规格摘要不存在冲突。
            requireUnique(productId, skuId, normalized, actor);
            // 在事务内检查当前权限并完成SKU读写，统一处理持久化故障。
            try {
                // 将已校验的SKU字段写入数据库。
                skuRepository.insert(
                        // 向当前命令、记录或响应传入SKU 编码、SKU 条码。
                        skuId, productId, normalized.skuCode(), normalized.barcode(),
                        // 向当前命令、记录或响应传入规范化的规格 JSON、规格 JSON 的 SHA-256 摘要、销售价。
                        normalized.specJson(), normalized.specHash(), normalized.salePrice(),
                        // 向当前命令、记录或响应传入市场参考价、SKU 重量（克）、状态。
                        normalized.marketPrice(), normalized.weightGrams(), normalized.status(),
                        // 向当前命令、记录或响应传入显示排序值。
                        normalized.sortOrder());
                // 向当前命令、记录或响应传入规格属性和值。
                skuRepository.insertSpecs(skuId, normalized.specs());
                // 向当前命令、记录或响应传入调用方持有的商品版本、命令中的操作者 ID。
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：SKU 编码、条码或规格组合重复。
                throw conflict("SKU code, barcode, or specification combination already exists.");
            }
            // 设置创建后重新读取的完整记录：重新读取写入后的商品完整详情，缺失时抛出资源不存在错误。
            var created = requireDetail(productId, actor);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回新 SKU ID 与写入后的商品详情。
            return new SkuMutationResult(skuId, created);
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验当前权限、SKU状态与期望版本，按请求语义更新字段并回读结果。
    public ManagedProductDetail replace(
            // 商品 ID。
            long productId, long skuId, ReplaceProductSkuCommand command) {
        // 设置SKU 编码：统一 SKU 编码为大写，检查允许字符与最大长度。
        String skuCode = normalizeSkuCode(command.skuCode());
        // 设置SKU 条码：规范化可选 SKU 条码，空白条码转为 null，最多 64 个字符。
        String barcode = normalizeBarcode(command.barcode());
        // 设置销售价：校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
        BigDecimal salePrice = normalizePrice(command.salePrice(), false, "salePrice");
        // 设置市场参考价：校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
        BigDecimal marketPrice = normalizePrice(command.marketPrice(), true, "marketPrice");
        // SKU 重量为负，拒绝保存。
        if (command.weightGrams() < 0) {
            // 抛出错误：重量必须提供且不能为负。
            throw validation("weightGrams must be greater than or equal to 0.");
        }
        // 显示排序值不能为负，拒绝该写入请求。
        if (command.sortOrder() < 0) {
            // 抛出错误：显示排序值不能为负。
            throw validation("sort must be greater than or equal to 0.");
        }
        // 在事务内检查当前权限并完成SKU读写，统一处理持久化故障。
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
                // 抛出错误：只有草稿或下架商品允许修改 SKU。
                throw business("SKU changes require a DRAFT or OFF_SALE product.");
            }
            // 设置当前已读取的记录：加行锁读取指定商品下的 SKU，供 SKU 版本与状态检查。
            SkuRecord current = skuRepository.findForUpdate(productId, skuId).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：指定 SKU 不存在。
                throw skuNotFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != command.expectedVersion()) {
                // 抛出错误：SKU 版本已被其他请求修改。
                throw conflict("SKU was changed by another request.");
            }
            // 向当前命令、记录或响应传入类目 ID、规格属性和值。
            NormalizedSpecs specs = normalizeSpecs(product.categoryId(), command.specs());
            // 设置规范化后的值：规范化 SKU 写入字段及规格。
            NormalizedSku normalized = new NormalizedSku(
                    skuCode, barcode, specs.json(), sha256(specs.json()), salePrice, marketPrice,
                    // 向当前命令、记录或响应传入SKU 重量（克）、是否启用。
                    command.weightGrams(), command.enabled() ? "ENABLED" : "DISABLED",
                    // 向当前命令、记录或响应传入显示排序值。
                    command.sortOrder(), specs.values());
            // 在写入前检查 SKU 编码、条码和规范规格摘要不存在冲突。
            requireUnique(productId, skuId, normalized, actor);
            // 在事务内检查当前权限并完成SKU读写，统一处理持久化故障。
            try {
                // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
                if (!skuRepository.update(
                        // 向当前命令、记录或响应传入SKU 编码、SKU 条码。
                        skuId, productId, normalized.skuCode(), normalized.barcode(),
                        // 向当前命令、记录或响应传入规范化的规格 JSON、规格 JSON 的 SHA-256 摘要、销售价。
                        normalized.specJson(), normalized.specHash(), normalized.salePrice(),
                        // 向当前命令、记录或响应传入市场参考价、SKU 重量（克）、状态。
                        normalized.marketPrice(), normalized.weightGrams(), normalized.status(),
                        // 补齐条件更新的字段与版本参数，失败分支按当前资源或版本冲突处理。
                        normalized.sortOrder(), command.expectedVersion())) {
                    // 抛出错误：SKU 版本已被其他请求修改。
                    throw conflict("SKU was changed by another request.");
                }
                // 清除旧规格明细，后续以本次完整规格重新写入。
                skuRepository.deleteSpecs(skuId);
                // 向当前命令、记录或响应传入规格属性和值。
                skuRepository.insertSpecs(skuId, normalized.specs());
                // 向当前命令、记录或响应传入调用方持有的商品版本、命令中的操作者 ID。
                bumpProduct(productId, command.expectedProductVersion(), command.actorUserId());
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：SKU 编码、条码或规格组合重复。
                throw conflict("SKU code, barcode, or specification combination already exists.");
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
    // 校验SKU当前状态、引用关系及版本，通过后删除或软删除指定记录。
    public void delete(
            // 商品 ID。
            long productId,
            // SKU ID。
            long skuId,
            // 调用方持有的记录版本。
            long expectedVersion,
            // 调用方持有的商品版本。
            long expectedProductVersion,
            // 命令中的操作者 ID。
            long actorUserId) {
        // SKU 或父商品的期望版本为负，拒绝本次操作。
        if (expectedVersion < 0 || expectedProductVersion < 0) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation("version and productVersion must be greater than or equal to 0.");
        }
        // 在事务内检查当前权限并完成SKU读写，统一处理持久化故障。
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
                // 抛出错误：只有草稿或下架商品允许修改 SKU。
                throw business("SKU changes require a DRAFT or OFF_SALE product.");
            }
            // 设置当前已读取的记录：加行锁读取指定商品下的 SKU，供 SKU 版本与状态检查。
            SkuRecord current = skuRepository.findForUpdate(productId, skuId).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：指定 SKU 不存在。
                throw skuNotFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：SKU 版本已被其他请求修改。
                throw conflict("SKU was changed by another request.");
            }
            // 目标 SKU 尚未禁用，不允许删除。
            if (!"DISABLED".equals(current.status())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：SKU 必须先禁用才能删除。
                throw business("Disable the SKU before deleting it.");
            }
            // 历史订单引用了此 SKU，必须保留该 SKU 并保持禁用。
            if (skuRepository.hasOrderReference(skuId)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：历史订单引用的 SKU 必须保留，不能删除。
                throw business("A traded SKU cannot be deleted and must remain disabled.");
            }
            // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
            if (!skuRepository.softDelete(skuId, productId, expectedVersion)) {
                // 抛出错误：SKU 版本已被其他请求修改。
                throw conflict("SKU was changed by another request.");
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

    // 统一校验并整理SKU写入所需字段，生成规范化的内部结果。
    private NormalizedSku normalize(
            // 类目 ID。
            long categoryId,
            // 原始SKU 编码。
            String rawSkuCode,
            // 原始SKU 条码。
            String rawBarcode,
            // 请求中未规范化的规格项。
            List<ProductSkuSpecCommand> rawSpecs,
            // 请求中的原始销售价。
            String rawSalePrice,
            // 请求中的原始市场价。
            String rawMarketPrice,
            // SKU 重量（克）。
            Integer weightGrams,
            // 是否启用。
            boolean enabled,
            // 显示排序值。
            Integer sortOrder) {
        // 设置SKU 编码：统一 SKU 编码为大写，检查允许字符与最大长度。
        String skuCode = normalizeSkuCode(rawSkuCode);
        // 设置SKU 条码：规范化可选 SKU 条码，空白条码转为 null，最多 64 个字符。
        String barcode = normalizeBarcode(rawBarcode);
        // 设置销售价：校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
        BigDecimal salePrice = normalizePrice(rawSalePrice, false, "salePrice");
        // 设置市场参考价：校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
        BigDecimal marketPrice = normalizePrice(rawMarketPrice, true, "marketPrice");
        // SKU 重量必须提供且不能为负。
        if (weightGrams == null || weightGrams < 0) {
            // 抛出错误：重量必须提供且不能为负。
            throw validation("weightGrams must be greater than or equal to 0.");
        }
        // SKU 排序值必须提供且不能为负。
        if (sortOrder == null || sortOrder < 0) {
            // 抛出错误：显示排序值不能为负。
            throw validation("sort must be greater than or equal to 0.");
        }
        // 设置规格属性和值：按商品类目的 SKU 模板校验属性归属、必填与去重，再按固定顺序生成规格 JSON 和明细。
        NormalizedSpecs specs = normalizeSpecs(categoryId, rawSpecs);
        // 返回规范化 SKU 写入字段及规格。
        return new NormalizedSku(
                // 传入SKU 编码。
                skuCode,
                // 传入SKU 条码。
                barcode,
                // 传入JSON 文本或序列化工具字段。
                specs.json(),
                sha256(specs.json()),
                // 传入销售价。
                salePrice,
                // 传入市场参考价。
                marketPrice,
                // 传入SKU 重量（克）。
                weightGrams,
                enabled ? "ENABLED" : "DISABLED",
                // 传入显示排序值。
                sortOrder,
                // 传入属性值集合字段。
                specs.values());
    }

    // 按商品类目的 SKU 模板校验属性归属、必填与去重，再按固定顺序生成规格 JSON 和明细。
    private NormalizedSpecs normalizeSpecs(
            // 类目 ID。
            long categoryId, List<ProductSkuSpecCommand> rawSpecs) {
        // 读取本商品类目绑定的启用 SKU 属性模板，作为请求规格的白名单。
        List<SkuAttributeDefinition> definitions =
                skuRepository.findSkuAttributeDefinitions(categoryId);
        // 设置按 ID 建立的索引：按键查询的映射。
        Map<Long, SkuAttributeDefinition> byId = new HashMap<>();
        // 按属性 ID 建立模板索引，供请求规格快速校验归属。
        definitions.forEach(definition -> byId.put(definition.attributeId(), definition));

        // 设置属性值集合：按键查询的映射。
        Map<Long, String> values = new HashMap<>();
        // 逐项处理原始规格项，依照类目规格模板校验并整理属性值。
        for (ProductSkuSpecCommand rawSpec : rawSpecs == null ? List.<ProductSkuSpecCommand>of() : rawSpecs) {
            // 规格属性 ID 必须是正数，拒绝无效属性引用。
            if (rawSpec.attributeId() == null || rawSpec.attributeId() <= 0) {
                // 抛出错误：请求参数不满足格式、范围或必填约束。
                throw validation("specs.attributeId must be a positive integer.");
            }
            // 按请求属性 ID 读取此类目的 SKU 模板定义，随后拒绝不属于模板的属性。
            SkuAttributeDefinition definition = byId.get(rawSpec.attributeId());
            // 当前规格属性不在此商品类目的 SKU 模板中，拒绝越界属性。
            if (definition == null) {
                // 抛出错误：请求规格必须属于商品类目的 SKU 模板。
                throw validation("Every SKU specification must belong to the product category SKU template.");
            }
            // 设置待处理的值：按属性定义分派文本、数值、布尔或选项值的规范化规则。
            String value = normalizeSpecValue(definition, rawSpec.value());
            // 同一属性重复出现在请求规格中，拒绝覆盖前一项。
            if (values.putIfAbsent(rawSpec.attributeId(), value) != null) {
                // 抛出错误：同一规格请求不能重复提供同一属性。
                throw validation("SKU specifications cannot repeat an attribute.");
            }
        }
        // 逐项处理当前 SKU 属性模板定义，依照类目规格模板校验并整理属性值。
        for (SkuAttributeDefinition definition : definitions) {
            // 类目 SKU 模板的必填属性未出现在请求中，拒绝不完整规格。
            if (definition.required() && !values.containsKey(definition.attributeId())) {
                // 抛出错误：类目模板中的必填规格必须全部提供。
                throw validation("All required SKU specifications must be provided.");
            }
        }

        // 设置按显示顺序整理的属性定义：类目绑定的 SKU 属性模板的stream。
        List<SkuAttributeDefinition> orderedDefinitions = definitions.stream()
                // 只保留满足当前业务条件的元素。
                .filter(definition -> values.containsKey(definition.attributeId()))
                // 继续确定相同排序值下的稳定顺序，保证规范结果可重复。
                .sorted(Comparator.comparingInt(SkuAttributeDefinition::sortOrder)
                        // 继续确定相同排序值下的稳定顺序，保证规范结果可重复。
                        .thenComparingLong(SkuAttributeDefinition::attributeId))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 设置保持固定字段顺序的规格映射：保持插入顺序的映射。
        LinkedHashMap<String, String> canonical = new LinkedHashMap<>();
        // 设置需要写入规格明细表的属性值：可按顺序追加的列表。
        List<SkuSpecValue> specValues = new ArrayList<>();
        // 逐项处理当前 SKU 属性模板定义，依照类目规格模板校验并整理属性值。
        for (SkuAttributeDefinition definition : orderedDefinitions) {
            // 取得当前模板属性已通过校验的规范值，按固定模板顺序生成规格 JSON。
            String value = values.get(definition.attributeId());
            // 按固定模板顺序写入属性 ID 与规范值，保证规格 JSON 和摘要稳定。
            canonical.put(Long.toUnsignedString(definition.attributeId()), value);
            // 收集当前属性的选项编码、文本和排序，用于结构化规格明细。
            specValues.add(new SkuSpecValue(
                    // 传入属性 ID字段。
                    definition.attributeId(),
                    "OPTION".equals(definition.valueType()) ? value : null,
                    // 传入待处理的值。
                    value,
                    // 传入显示排序值字段。
                    definition.sortOrder()));
        }
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 返回规范化规格 JSON 与待写入明细。
            return new NormalizedSpecs(
                    objectMapper.writeValueAsString(canonical), List.copyOf(specValues));
        // JSON 编解码失败不能产生完整目录数据，按内部错误终止。
        } catch (JsonProcessingException exception) {
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "SKU specifications could not be encoded.");
        }
    }

    // 按属性定义分派文本、数值、布尔或选项值的规范化规则。
    private String normalizeSpecValue(SkuAttributeDefinition definition, String rawValue) {
        // 设置待处理的值：去掉两端空白的输入文本；未提供时使用空字符串。
        String value = rawValue == null ? "" : rawValue.trim();
        // 规格值去空白后为空或超过 255 个字符，拒绝保存。
        if (value.isEmpty() || value.length() > 255) {
            // 抛出错误：规格值去空白后需为 1 到 255 个字符。
            throw validation("Each SKU specification must contain 1 to 255 characters.");
        }
        // 返回根据受控枚举或属性类型选择对应的处理分支。
        return switch (definition.valueType()) {
            // 对选项属性使用对应的规范化、显示或排序规则，解析模板定义的选项 JSON，并要求规格值属于允许列表。
            case "OPTION" -> normalizeOption(definition.optionJson(), value);
            // 对数值属性使用对应的规范化、显示或排序规则，将数值规格转为不含多余末尾零的十进制文本。
            case "NUMBER" -> normalizeNumber(value);
            // 对布尔属性使用对应的规范化、显示或排序规则，规范化布尔规格，仅接受 true 或 false。
            case "BOOLEAN" -> normalizeBoolean(value);
            // 对文本属性使用对应的规范化、显示或排序规则，待处理的值。
            case "TEXT" -> value;
            // 该取值不在受支持范围内，返回具体的参数或业务错误。
            default -> throw validation("SKU specification has an unsupported attribute type.");
        };
    }

    // 解析模板定义的选项 JSON，并要求规格值属于允许列表。
    private String normalizeOption(String optionJson, String value) {
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 设置允许的属性选项：按目标类型反序列化已存储的 JSON。
            List<String> options = objectMapper.readValue(
                    optionJson == null ? "[]" : optionJson,
                    new TypeReference<List<String>>() { });
            // 请求规格值不属于该属性预定义的选项列表。
            if (!options.contains(value)) {
                // 抛出错误：规格值必须属于属性定义的选项。
                throw validation("SKU option is not defined by its attribute.");
            }
            // 返回待处理的值。
            return value;
        // JSON 编解码失败不能产生完整目录数据，按内部错误终止。
        } catch (JsonProcessingException exception) {
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "SKU attribute options could not be decoded.");
        }
    }

    // 将数值规格转为不含多余末尾零的十进制文本。
    private String normalizeNumber(String value) {
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置规范化后的值：由十进制文本精确解析的金额或数值。
            String normalized = new BigDecimal(value).stripTrailingZeros().toPlainString();
            // 去掉数值末尾零后的文本仍超过 255 个字符，拒绝保存。
            if (normalized.length() > 255) {
                // 抛出错误：规范化后的数值规格文本过长。
                throw validation("Numeric SKU specification is too long.");
            }
            // 返回规范化后的值。
            return normalized;
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException exception) {
            // 抛出错误：数值规格必须能解析为十进制数字。
            throw validation("Numeric SKU specification must be a decimal number.");
        }
    }

    // 规范化布尔规格，仅接受 true 或 false。
    private String normalizeBoolean(String value) {
        // 返回根据受控枚举或属性类型选择对应的处理分支。
        return switch (value.toLowerCase(Locale.ROOT)) {
            // 对真值使用对应的规范化、显示或排序规则。
            case "true" -> "true";
            // 对假值使用对应的规范化、显示或排序规则。
            case "false" -> "false";
            // 该取值不在受支持范围内，返回具体的参数或业务错误。
            default -> throw validation("Boolean SKU specification must be true or false.");
        };
    }

    // 统一 SKU 编码为大写，检查允许字符与最大长度。
    private String normalizeSkuCode(String value) {
        // 设置SKU 编码：去掉两端空白并按固定区域规则统一为大写。
        String skuCode = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        // SKU 编码格式或长度不符合约束，拒绝保存。
        if (!SKU_CODE.matcher(skuCode).matches()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation("skuCode must match [A-Z0-9][A-Z0-9_-]{0,63}.");
        }
        // 返回SKU 编码。
        return skuCode;
    }

    // 规范化可选 SKU 条码，空白条码转为 null，最多 64 个字符。
    private String normalizeBarcode(String value) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置SKU 条码：去掉输入文本两端的空白。
        String barcode = value.trim();
        // SKU 条码超过 64 个字符，拒绝保存。
        if (barcode.length() > 64) {
            // 抛出错误：条码最多 64 个字符。
            throw validation("barcode must not exceed 64 characters.");
        }
        // 返回非空条码文本，空白条码统一为 null。
        return barcode.isEmpty() ? null : barcode;
    }

    // 校验必填或可选价格的格式和范围，使用两位小数且不执行舍入。
    private BigDecimal normalizePrice(String value, boolean nullable, String field) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 该价格字段允许为空，返回 null 而不报必填错误。
            if (nullable) {
                // 返回空值，表示该可选字段未设置。
                return null;
            }
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " is required.");
        }
        // 设置规范化后的值：去掉输入文本两端的空白。
        String normalized = value.trim();
        // 价格不是非负十进制文本或小数超过两位，拒绝解析。
        if (!PRICE.matcher(normalized).matches()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be a decimal with at most 2 digits after the point.");
        }
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置商品或 SKU 的价格：由十进制文本精确解析的金额或数值。
            BigDecimal price = new BigDecimal(normalized);
            // 价格为负、小数超过两位或超过数据库最大金额，拒绝保存。
            if (price.scale() > 2 || price.signum() < 0 || price.compareTo(MAX_PRICE) > 0) {
                // 抛出错误：请求参数不满足格式、范围或必填约束。
                throw validation(field + " must be between 0 and 9999999999.99 with at most 2 decimals.");
            }
            // 返回固定为两位小数，若必须舍入则拒绝该价格。
            return price.setScale(2, RoundingMode.UNNECESSARY);
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException | ArithmeticException exception) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation(field + " must be a decimal with at most 2 digits after the point.");
        }
    }

    // 检查 SKU 编码、条码及同商品规格组合均不重复，冲突时重新核验权限。
    private void requireUnique(long productId, long skuId, NormalizedSku normalized) {
        // 在写入前检查 SKU 编码、条码和规范规格摘要不存在冲突。
        requireUnique(productId, skuId, normalized, 0);
    }

    // 检查 SKU 编码、条码及同商品规格组合均不重复，冲突时重新核验权限。
    private void requireUnique(long productId, long skuId, NormalizedSku normalized, long actor) {
        // SKU 编码已被其他有效 SKU 使用，报告唯一性冲突。
        if (skuRepository.existsSkuCode(normalized.skuCode(), skuId)) {
            // 调用方提供了有效操作者，在暴露唯一性冲突前重新核验权限。
            if (actor > 0) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
            }
            // 抛出错误：SKU 编码重复。
            throw conflict("SKU code already exists.");
        }
        // 非空条码已被其他有效 SKU 使用，报告唯一性冲突。
        if (normalized.barcode() != null && skuRepository.existsBarcode(normalized.barcode(), skuId)) {
            // 调用方提供了有效操作者，在暴露唯一性冲突前重新核验权限。
            if (actor > 0) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
            }
            // 抛出错误：SKU 条码重复。
            throw conflict("SKU barcode already exists.");
        }
        // 同商品存在其他 SKU 使用相同规格摘要，拒绝重复规格组合。
        if (skuRepository.existsSpecHash(productId, normalized.specHash(), skuId)) {
            // 调用方提供了有效操作者，在暴露唯一性冲突前重新核验权限。
            if (actor > 0) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
            }
            // 抛出错误：同一商品存在重复的规格组合。
            throw conflict("SKU specification combination already exists for this product.");
        }
    }

    // 对规范规格 JSON 的 UTF-8 字节计算 SHA-256，使相同规格组合拥有相同摘要。
    private byte[] sha256(String value) {
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 对规范规格 JSON 的 UTF-8 字节计算 SHA-256，使相同规格组合拥有相同摘要。
            return MessageDigest.getInstance("SHA-256")
                    // 对规范内容的 UTF-8 字节计算摘要。
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        // 捕获此处解析或内部处理异常，并按当前操作约定返回错误。
        } catch (NoSuchAlgorithmException exception) {
            // 抛出错误：目录数据或内部处理状态不一致。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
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

    // 构建 SKU 不存在错误。
    private ApiException skuNotFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "SKU was not found.");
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

    // 定义新 SKU ID 与写入后的商品详情。
    public record SkuMutationResult(long skuId, ManagedProductDetail product) {
    }

    // 定义规范化规格 JSON 与待写入明细。
    private record NormalizedSpecs(String json, List<SkuSpecValue> values) {
    }

    // 定义规范化 SKU 写入字段及规格。
    private record NormalizedSku(
            // SKU 编码。
            String skuCode,
            // SKU 条码。
            String barcode,
            // 规范化的规格 JSON。
            String specJson,
            // 规格 JSON 的 SHA-256 摘要。
            byte[] specHash,
            // 销售价。
            BigDecimal salePrice,
            // 市场参考价。
            BigDecimal marketPrice,
            // SKU 重量（克）。
            int weightGrams,
            // 状态。
            String status,
            // 显示排序值。
            int sortOrder,
            // 规格属性和值。
            List<SkuSpecValue> specs) {
    }
}
