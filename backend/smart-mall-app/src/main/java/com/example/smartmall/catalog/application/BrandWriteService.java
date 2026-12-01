// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入品牌主键分配端口。
import com.example.smartmall.catalog.domain.BrandIdGenerator;
// 引入品牌的状态与版本记录。
import com.example.smartmall.catalog.domain.BrandRecord;
// 引入品牌持久化访问端口。
import com.example.smartmall.catalog.domain.BrandRepository;
// 引入品牌的标识、名称、描述、启停、引用数量和版本。
import com.example.smartmall.catalog.domain.ManagedBrand;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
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
// 维护品牌创建、编辑、启停与软删除，校验实时目录管理权限、并发版本以及商品对品牌的引用。
public class BrandWriteService {

    // 限制业务编码为大写字母开头，后续仅允许大写字母、数字和下划线，长度不超过 64。
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");

    // 目录数据访问端口。
    private final BrandRepository repository;
    // 业务标识生成器。
    private final BrandIdGenerator idGenerator;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入品牌处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public BrandWriteService(BrandRepository repository, BrandIdGenerator idGenerator,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository, CurrentPrincipalProvider principals) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
        // 保存注入的业务标识生成器。
        this.idGenerator = idGenerator;
        // 保存注入的商品管理详情与实时权限读取端口。
        this.administrationRepository = administrationRepository;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验品牌创建输入与当前权限，写入数据后重新读取完整管理结果。
    public ManagedBrand create(CreateBrandCommand command) {
        // 设置业务编码：将业务编码去空白并转成大写，校验固定字符集合与长度。
        String code = normalizeCode(command.code());
        // 设置显示名称：去掉名称两端空白，并要求 1 到 128 个字符。
        String name = normalizeName(command.name());
        // 设置描述文本：规范化可选描述，把空白文本视为未填写，并限制最大长度。
        String description = normalizeDescription(command.description());
        // 向当前命令、记录或响应传入显示排序值。
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        // 在事务内检查当前权限并完成品牌读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置记录标识：为本次新资源或事件生成唯一标识。
            long id = idGenerator.nextId();
            // 业务编码已被其他有效记录占用，复核权限后报告唯一性冲突。
            if (repository.existsCode(code, id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：品牌编码已存在。
                throw conflict("Brand code already exists.");
            }
            // 在事务内检查当前权限并完成品牌读写，统一处理持久化故障。
            try {
                // 将已校验的品牌字段写入数据库。
                repository.insert(id, code, name, description, sortOrder);
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 抛出错误：品牌编码已存在。
                throw conflict("Brand code already exists.");
            }
            // 设置创建后重新读取的完整记录：回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
            var created = requireManaged(id, actor);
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
    // 校验当前权限、品牌状态与期望版本，按请求语义更新字段并回读结果。
    public ManagedBrand update(long id, UpdateBrandCommand command) {
        // 设置调用方持有的记录版本：要求请求提供版本值，用于后续并发更新校验。
        long expectedVersion = requireVersion(command.expectedVersion());
        // 没有提供品牌名称、描述或排序中的任何可更新字段，拒绝空更新。
        if (command.name() == null && !command.descriptionSpecified()
                && command.sortOrder() == null) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "At least one brand field must be provided.");
        }
        // 向当前命令、记录或响应传入显示名称。
        String parsedName = command.name() == null ? null : normalizeName(command.name());
        // 设置parsedDescription：应用层写入命令的是否显式提供描述字段。
        String parsedDescription = command.descriptionSpecified()
                ? normalizeDescription(command.description()) : null;
        // 设置parsedSort：应用层写入命令的显示排序值。
        Integer parsedSort = command.sortOrder();
        // 在事务内检查当前权限并完成品牌读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标品牌，未命中时保留空结果。
            BrandRecord current = repository.findForUpdate(id).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：品牌版本已被其他请求修改。
                throw conflict("Brand was changed by another request.");
            }
            // 设置显示名称：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
            String name = parsedName == null ? current.name() : parsedName;
            // 向当前命令、记录或响应传入是否显式提供描述字段、描述文本。
            String description = command.descriptionSpecified() ? parsedDescription : current.description();
            // 设置显示排序值：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
            int sortOrder = parsedSort == null ? current.sortOrder() : parsedSort;
            // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
            if (!repository.update(id, name, description, sortOrder, expectedVersion)) {
                // 抛出错误：品牌版本已被其他请求修改。
                throw conflict("Brand was changed by another request.");
            }
            // 设置更新后重新读取的完整记录：回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
            var updated = requireManaged(id, actor);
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
    // 在检查当前权限、状态约束与期望版本后更新品牌的启停状态。
    public ManagedBrand updateStatus(long id, UpdateBrandStatusCommand command) {
        // 设置调用方持有的记录版本：要求请求提供版本值，用于后续并发更新校验。
        long expectedVersion = requireVersion(command.expectedVersion());
        // 在事务内检查当前权限并完成品牌读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标品牌，未命中时保留空结果。
            BrandRecord current = repository.findForUpdate(id).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：品牌版本已被其他请求修改。
                throw conflict("Brand was changed by another request.");
            }
            // 准备禁用的品牌仍有上架商品，必须先下架这些商品。
            if (!command.enabled() && repository.hasOnSaleProduct(id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：品牌下仍有上架商品时不能禁用品牌。
                throw business("Take all on-sale products off sale before disabling the brand.");
            }
            // 设置状态：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
            String status = command.enabled() ? "ENABLED" : "DISABLED";
            // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
            if (!repository.updateStatus(id, status, expectedVersion)) {
                // 抛出错误：品牌版本已被其他请求修改。
                throw conflict("Brand was changed by another request.");
            }
            // 设置更新后重新读取的完整记录：回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
            var updated = requireManaged(id, actor);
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
    // 校验品牌当前状态、引用关系及版本，通过后删除或软删除指定记录。
    public void delete(long id, long expectedVersion, long actorUserId) {
        // 期望版本不能为负数，拒绝本次写入。
        if (expectedVersion < 0) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version must be greater than or equal to 0.");
        }
        // 在事务内检查当前权限并完成品牌读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 传入操作者与当前登录用户不一致，拒绝身份冒用。
            if (actor != actorUserId) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标品牌，未命中时保留空结果。
            BrandRecord current = repository.findForUpdate(id).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：品牌版本已被其他请求修改。
                throw conflict("Brand was changed by another request.");
            }
            // 当前品牌或类目仍启用，按相应操作检查限制。
            if ("ENABLED".equals(current.status())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：品牌必须先禁用才能删除。
                throw business("Disable the brand before deleting it.");
            }
            // 品牌仍被未删除商品引用，不允许软删除。
            if (repository.hasProductReference(id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：仍有商品引用的品牌不能删除。
                throw business("Brand cannot be deleted while it has product references.");
            }
            // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
            if (!repository.softDelete(id, expectedVersion)) {
                // 抛出错误：品牌版本已被其他请求修改。
                throw conflict("Brand was changed by another request.");
            }
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
    private ManagedBrand requireManaged(long id, long actor) {
        // 设置查询到的记录：读取指定 ID 的管理端目录记录。
        var found = repository.findManagedById(id).orElse(null);
        // 回查记录不存在，先复核权限再处理缺失。
        if (found == null) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：目标目录资源不存在。
            throw notFound();
        }
        // 返回查询到的记录。
        return found;
    }

    // 将业务编码去空白并转成大写，校验固定字符集合与长度。
    private String normalizeCode(String value) {
        // 设置业务编码：去掉两端空白并按固定区域规则统一为大写。
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        // 编码不符合大写字母开头及后续大写字母、数字、下划线的规则。
        if (!CODE.matcher(code).matches()) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Brand code must match [A-Z][A-Z0-9_]{0,63}.");
        }
        // 返回业务编码。
        return code;
    }

    // 去掉名称两端空白，并要求 1 到 128 个字符。
    private String normalizeName(String value) {
        // 设置显示名称：去掉两端空白的输入文本；未提供时使用空字符串。
        String name = value == null ? "" : value.trim();
        // 名称去空白后为空或超过 128 个字符，拒绝保存。
        if (name.isEmpty() || name.length() > 128) {
            // 抛出错误：品牌名称需为 1 到 128 个字符。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Brand name must contain 1 to 128 characters.");
        }
        // 返回显示名称。
        return name;
    }

    // 规范化可选描述，把空白文本视为未填写，并限制最大长度。
    private String normalizeDescription(String value) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置描述文本：去掉输入文本两端的空白。
        String description = value.trim();
        // 品牌描述超过 1000 个字符，拒绝保存。
        if (description.length() > 1000) {
            // 抛出错误：品牌描述最多 1000 个字符。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Brand description must not exceed 1000 characters.");
        }
        // 返回非空品牌描述，空白描述统一为 null。
        return description.isEmpty() ? null : description;
    }

    // 要求请求提供版本值，用于后续并发更新校验。
    private long requireVersion(Long version) {
        // 缺少并发控制所需的版本值，拒绝更新。
        if (version == null) {
            // 抛出错误：更新必须提供期望版本。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "version is required.");
        }
        // 返回记录版本。
        return version;
    }

    // 重新读取登录用户及当前目录管理权限，拒绝未登录或权限已失效的操作者。
    private long authorize() {
        // 设置已通过权限校验的操作者 ID：当前请求中已认证且用户 ID 有效的登录主体。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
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
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Brand administration is currently unavailable.");
    }

    // 构建当前目录资源不存在错误。
    private ApiException notFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Brand was not found.");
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
}
