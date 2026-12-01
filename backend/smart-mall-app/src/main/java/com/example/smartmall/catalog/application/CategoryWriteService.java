// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入类目主键分配端口。
import com.example.smartmall.catalog.domain.CategoryIdGenerator;
// 引入类目层级、状态与版本记录。
import com.example.smartmall.catalog.domain.CategoryRecord;
// 引入类目持久化访问端口。
import com.example.smartmall.catalog.domain.CategoryRepository;
// 引入类目的标识、父节点、层级、启停、引用数量和版本。
import com.example.smartmall.catalog.domain.ManagedCategory;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入有序列表。
import java.util.List;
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
// 维护类目创建、移动、启停与软删除；校验五层深度、祖先启用链与并发版本，移动时同步后代路径。
public class CategoryWriteService {

    // 限制业务编码为大写字母开头，后续仅允许大写字母、数字和下划线，长度不超过 64。
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");
    // 类目树最多允许五层。
    private static final int MAX_DEPTH = 5;

    // 目录数据访问端口。
    private final CategoryRepository repository;
    // 业务标识生成器。
    private final CategoryIdGenerator idGenerator;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入类目处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public CategoryWriteService(CategoryRepository repository, CategoryIdGenerator idGenerator,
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
    // 校验类目创建输入与当前权限，写入数据后重新读取完整管理结果。
    public ManagedCategory create(CreateCategoryCommand command) {
        // 设置业务编码：将业务编码去空白并转成大写，校验固定字符集合与长度。
        String code = normalizeCode(command.code());
        // 设置显示名称：去掉名称两端空白，并要求 1 到 128 个字符。
        String name = normalizeName(command.name());
        // 设置父类目 ID：将可选的 ID 文本转换为支持范围内的非负 long；空输入表示没有筛选条件或引用。
        Long parentId = parseNullableId(command.parentId(), "parentId");
        // 向当前命令、记录或响应传入显示排序值。
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        // 在事务内检查当前权限并完成类目读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置父类目记录：空值，表示该可选字段未设置。
            CategoryRecord parent = null;
            // 请求指定了父类目，需要读取并校验其状态与层级。
            if (parentId != null) {
                // 设置父类目记录：加行锁读取目标类目，未命中时保留空结果。
                parent = repository.findForUpdate(parentId).orElse(null);
                // 指定的父类目不存在，先复核权限再返回错误。
                if (parent == null) {
                    // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                    recheck(actor);
                    // 抛出错误：目标目录资源不存在。
                    throw notFound();
                }
            }
            // 设置类目层级：父节点计算出的层级或祖先路径，未指定父节点时使用根类目规则。
            int level = parent == null ? 1 : parent.level() + 1;
            // 新类目层级超过五层，拒绝创建或移动。
            if (level > MAX_DEPTH) {
                // 抛出错误：类目及其后代的深度不能超过五层。
                throw business("Category depth cannot exceed 5.");
            }
            // 设置记录标识：为本次新资源或事件生成唯一标识。
            long id = idGenerator.nextId();
            // 业务编码已被其他有效记录占用，复核权限后报告唯一性冲突。
            if (repository.existsCode(code, id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：类目编码已存在。
                throw conflict("Category code already exists.");
            }
            // 设置类目祖先路径：根据父类目的祖先路径和 ID 生成子类目的祖先路径；根类目使用斜杠。
            String path = pathFor(parent);
            // 在事务内检查当前权限并完成类目读写，统一处理持久化故障。
            try {
                // 将已校验的类目字段写入数据库。
                repository.insert(id, parentId, code, name, level, path, sortOrder);
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 抛出错误：类目编码已存在。
                throw conflict("Category code already exists.");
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
    // 校验当前权限、类目状态与期望版本，按请求语义更新字段并回读结果。
    public ManagedCategory update(long id, UpdateCategoryCommand command) {
        // 设置调用方持有的记录版本：要求请求提供版本值，用于后续并发更新校验。
        long expectedVersion = requireVersion(command.expectedVersion());
        // 未提供名称、父类目或排序中的任何一项，拒绝无实际内容的更新。
        if (command.name() == null && !command.parentSpecified() && command.sortOrder() == null) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "At least one category field must be provided.");
        }
        // 向当前命令、记录或响应传入显示名称。
        String parsedName = command.name() == null ? null : normalizeName(command.name());
        // 设置请求中新提供的父类目 ID：应用层写入命令的是否显式提供父类目字段。
        Long parsedParent = command.parentSpecified()
                ? parseNullableId(command.parentId(), "parentId") : null;
        // 在事务内检查当前权限并完成类目读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标类目，未命中时保留空结果。
            CategoryRecord current = repository.findForUpdate(id).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：类目版本已被其他请求修改。
                throw conflict("Category was changed by another request.");
            }
            // 设置显示名称：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
            String name = parsedName == null ? current.name() : parsedName;
            // 向当前命令、记录或响应传入显示排序值。
            int sort = command.sortOrder() == null ? current.sortOrder() : command.sortOrder();
            // 向当前命令、记录或响应传入是否显式提供父类目字段、父类目 ID。
            Long parentId = command.parentSpecified() ? parsedParent : current.parentId();
            // 设置父类目记录：空值，表示该可选字段未设置。
            CategoryRecord parent = null;
            // 请求指定了父类目，需要读取并校验其状态与层级。
            if (parentId != null) {
                // 设置父类目记录：加行锁读取目标类目，未命中时保留空结果。
                parent = repository.findForUpdate(parentId).orElse(null);
                // 指定的父类目不存在，先复核权限再返回错误。
                if (parent == null) {
                    // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                    recheck(actor);
                    // 抛出错误：目标目录资源不存在。
                    throw notFound();
                }
            }
            // 新父节点就是当前类目，拒绝自引用。
            if (parent != null && parent.id() == id) {
                // 抛出错误：类目不能成为自己的父节点。
                throw business("Category cannot be its own parent.");
            }
            // 向当前命令、记录或响应传入类目祖先路径、记录标识。
            String currentDescendantPrefix = current.path() + Long.toUnsignedString(current.id()) + "/";
            // 新父节点位于当前类目子树内，拒绝形成循环。
            if (parent != null && parent.path().startsWith(currentDescendantPrefix)) {
                // 抛出错误：类目不能移动到自己的后代下面形成循环。
                throw business("Category cannot be moved below its own descendant.");
            }
            // 启用类目被挂到新父节点前，要求新祖先链全部启用。
            if ("ENABLED".equals(current.status()) && parent != null) {
                // 逐级校验父类目及所有祖先均启用且层级路径一致。
                requireEnabledChain(parent, actor);
            }
            // 设置类目层级：父节点计算出的层级或祖先路径，未指定父节点时使用根类目规则。
            int level = parent == null ? 1 : parent.level() + 1;
            // 新类目层级超过五层，拒绝创建或移动。
            if (level > MAX_DEPTH) {
                // 抛出错误：类目及其后代的深度不能超过五层。
                throw business("Category depth cannot exceed 5.");
            }
            // 向当前命令、记录或响应传入是否显式提供父类目字段、类目祖先路径。
            String path = command.parentSpecified() ? pathFor(parent) : current.path();
            // 向当前命令、记录或响应传入是否显式提供父类目字段、类目祖先路径。
            List<CategoryRecord> subtree = command.parentSpecified() && !path.equals(current.path())
                    ? repository.findSubtreeForUpdate(currentDescendantPrefix)
                    : List.of();
            // 先检查整个移动子树的新深度都不会超过五层。
            validateSubtreeDepth(current, subtree, level);
            // 在事务内检查当前权限并完成类目读写，统一处理持久化故障。
            try {
                // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
                if (!repository.update(id, parentId, name, level, path, sort, expectedVersion)) {
                    // 抛出错误：类目版本已被其他请求修改。
                    throw conflict("Category was changed by another request.");
                }
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 抛出错误：类目编码已存在。
                throw conflict("Category code already exists.");
            }
            // 本次移动包含后代类目，逐个同步层级与祖先路径。
            if (!subtree.isEmpty()) {
                // 逐项处理后代类目记录，同步检查或更新移动后的子树结构。
                for (CategoryRecord descendant : subtree) {
                    // 保留后代与当前类目的相对层级差，计算移动后的后代层级。
                    int descendantLevel = level + descendant.level() - current.level();
                    // 取出后代路径中位于移动根以下的相对部分，使子树内部结构保持一致。
                    String suffix = descendant.path().substring(currentDescendantPrefix.length());
                    // 把新祖先路径与移动根 ID 组合为子树的新前缀。
                    String newDescendantPrefix = path + Long.toUnsignedString(current.id()) + "/";
                    // 写入后代类目的新层级与祖先路径，维护整棵子树一致性。
                    repository.updateHierarchy(descendant.id(), descendantLevel, newDescendantPrefix + suffix);
                }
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
    // 在检查当前权限、状态约束与期望版本后更新类目的启停状态。
    public ManagedCategory updateStatus(long id, UpdateCategoryStatusCommand command) {
        // 设置调用方持有的记录版本：要求请求提供版本值，用于后续并发更新校验。
        long expectedVersion = requireVersion(command.expectedVersion());
        // 在事务内检查当前权限并完成类目读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标类目，未命中时保留空结果。
            CategoryRecord current = repository.findForUpdate(id).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：类目版本已被其他请求修改。
                throw conflict("Category was changed by another request.");
            }
            // 请求启用类目，必须先校验完整祖先链。
            if (command.enabled()) {
                // 启用类目前核验祖先状态及根路径、父子层级的一致性。
                requireEnabledAncestors(current, actor);
                // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
                if (!repository.updateStatus(id, "ENABLED", expectedVersion)) {
                    // 抛出错误：类目版本已被其他请求修改。
                    throw conflict("Category was changed by another request.");
                }
            // 请求禁用类目，先检查所有后代均已禁用，再写入当前状态。
            } else {
                // 向当前命令、记录或响应传入类目祖先路径、记录标识。
                String descendantPrefix = current.path() + Long.toUnsignedString(current.id()) + "/";
                // 锁定当前类目的所有后代，检查是否仍有启用节点阻止禁用。
                List<CategoryRecord> descendants = repository.findSubtreeForUpdate(descendantPrefix);
                // 仍有启用的后代类目，必须先逐级禁用后代。
                if (descendants.stream().anyMatch(category -> "ENABLED".equals(category.status()))) {
                    // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                    recheck(actor);
                    // 抛出错误：禁用父类目前必须先禁用所有启用后代。
                    throw business("Disable enabled descendant categories first.");
                }
                // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
                if (!repository.updateStatus(id, "DISABLED", expectedVersion)) {
                    // 抛出错误：类目版本已被其他请求修改。
                    throw conflict("Category was changed by another request.");
                }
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
    // 校验类目当前状态、引用关系及版本，通过后删除或软删除指定记录。
    public void delete(long id, long expectedVersion, long actorUserId) {
        // 期望版本不能为负数，拒绝本次写入。
        if (expectedVersion < 0) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "version must be greater than or equal to 0.");
        }
        // 在事务内检查当前权限并完成类目读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 传入操作者与当前登录用户不一致，拒绝身份冒用。
            if (actor != actorUserId) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置当前已读取的记录：加行锁读取目标类目，未命中时保留空结果。
            CategoryRecord current = repository.findForUpdate(id).orElse(null);
            // 目标记录不存在，先复核权限再返回不存在错误。
            if (current == null) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标目录资源不存在。
                throw notFound();
            }
            // 请求版本与当前记录不一致，阻止覆盖并发修改。
            if (current.version() != expectedVersion) {
                // 抛出错误：类目版本已被其他请求修改。
                throw conflict("Category was changed by another request.");
            }
            // 当前品牌或类目仍启用，按相应操作检查限制。
            if ("ENABLED".equals(current.status())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：类目必须先禁用才能删除。
                throw business("Disable the category before deleting it.");
            }
            // 类目仍有未删除的直接子节点，不允许软删除。
            if (repository.hasActiveChild(id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：仍有子类目的类目不能删除。
                throw business("Category cannot be deleted while it has child categories.");
            }
            // 类目仍被未删除商品引用，不允许软删除。
            if (repository.hasActiveProduct(id)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：仍有商品引用的类目不能删除。
                throw business("Category cannot be deleted while it has product references.");
            }
            // 使用 ID 与期望版本执行条件更新；没有修改成功时按并发版本冲突处理。
            if (!repository.softDelete(id, expectedVersion)) {
                // 抛出错误：类目版本已被其他请求修改。
                throw conflict("Category was changed by another request.");
            }
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 检查移动类目后所有后代仍处于五层深度限制内。
    private void validateSubtreeDepth(CategoryRecord current, List<CategoryRecord> subtree, int newLevel) {
        // 逐项处理后代类目记录，同步检查或更新移动后的子树结构。
        for (CategoryRecord descendant : subtree) {
            // 按相对层级计算的后代新深度超过五层，拒绝移动整棵子树。
            if (newLevel + descendant.level() - current.level() > MAX_DEPTH) {
                // 抛出错误：类目及其后代的深度不能超过五层。
                throw business("Category depth cannot exceed 5.");
            }
        }
    }

    // 校验待启用类目的根或父子层级关系，再检查整条祖先链均启用。
    private void requireEnabledAncestors(CategoryRecord category, long actor) {
        // 当前为根类目，走根节点处理规则。
        if (category.parentId() == null) {
            // 根类目的层级或根路径不正确，按层级数据不一致处理。
            if (category.level() != 1 || !"/".equals(category.path())) {
                // 抛出错误：类目根、父子层级或祖先路径不一致。
                throw business("Category hierarchy is inconsistent.");
            }
            // 当前条件已满足，无需继续处理此方法。
            return;
        }
        // 设置父类目记录：加行锁读取类目，记录缺失前先复核操作者权限。
        CategoryRecord parent = requireForUpdate(category.parentId(), actor);
        // 类目层级或祖先路径不能与父节点对应，拒绝沿错误链启用。
        if (category.level() != parent.level() + 1 || !category.path().equals(pathFor(parent))) {
            // 抛出错误：类目根、父子层级或祖先路径不一致。
            throw business("Category hierarchy is inconsistent.");
        }
        // 逐级校验父类目及所有祖先均启用且层级路径一致。
        requireEnabledChain(parent, actor);
    }

    // 逐级加锁检查祖先状态和路径一致性，同时限制遍历次数以拒绝异常层级。
    private void requireEnabledChain(CategoryRecord category, long actor) {
        // 设置当前已读取的记录：类目记录或标签。
        CategoryRecord current = category;
        // 初始化已访问的类目集合或计数，为后续计数或条件判断提供起点。
        int visited = 0;
        // 沿父类目逐级向根遍历，验证状态、祖先路径并限制层数。
        while (true) {
            // 当前检查到的祖先未启用，拒绝在其下启用或移动类目。
            if (!"ENABLED".equals(current.status())) {
                // 抛出错误：启用或移动类目前要求所有祖先均启用。
                throw business("All category ancestors must be enabled first.");
            }
            // 已经到达根类目，校验根层级和根路径后终止遍历。
            if (current.parentId() == null) {
                // 根节点必须为第一级且祖先路径为斜杠，否则拒绝此层级数据。
                if (current.level() != 1 || !"/".equals(current.path())) {
                    // 抛出错误：类目根、父子层级或祖先路径不一致。
                    throw business("Category hierarchy is inconsistent.");
                }
                // 当前条件已满足，无需继续处理此方法。
                return;
            }
            // 向上遍历次数达到深度上限，拒绝循环或超深的祖先链。
            if (++visited >= MAX_DEPTH) {
                // 抛出错误：类目根、父子层级或祖先路径不一致。
                throw business("Category hierarchy is inconsistent.");
            }
            // 设置父类目记录：加行锁读取类目，记录缺失前先复核操作者权限。
            CategoryRecord parent = requireForUpdate(current.parentId(), actor);
            // 当前节点的层级或路径与父节点不一致，拒绝此祖先链。
            if (current.level() != parent.level() + 1 || !current.path().equals(pathFor(parent))) {
                // 抛出错误：类目根、父子层级或祖先路径不一致。
                throw business("Category hierarchy is inconsistent.");
            }
            // 设置当前已读取的记录：父类目记录。
            current = parent;
        }
    }

    // 加行锁读取类目，记录缺失前先复核操作者权限。
    private CategoryRecord requireForUpdate(long id, long actor) {
        // 设置查询到的记录：加行锁读取目标类目，未命中时保留空结果。
        var found = repository.findForUpdate(id).orElse(null);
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

    // 回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
    private ManagedCategory requireManaged(long id, long actor) {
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
                    "Category code must match [A-Z][A-Z0-9_]{0,63}.");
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
            // 抛出错误：类目名称需为 1 到 128 个字符。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Category name must contain 1 to 128 characters.");
        }
        // 返回显示名称。
        return name;
    }

    // 将可选的 ID 文本转换为支持范围内的非负 long；空输入表示没有筛选条件或引用。
    private Long parseNullableId(String value, String field) {
        // 未提供输入或输入为空白，使用当前字段的缺省处理。
        if (value == null || value.isBlank()) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置记录标识：把 ID 或分页文本解析为整数，并保留溢出检查。
            long id = Long.parseUnsignedLong(value.trim());
            // 无符号 ID 超出当前支持的正 long 范围，拒绝该参数。
            if (id < 0) {
                // 抛出错误：数值格式或范围非法，交由外层统一转换为参数错误。
                throw new NumberFormatException();
            }
            // 返回记录标识。
            return id;
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException exception) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, field + " must be an unsigned integer.");
        }
    }

    // 根据父类目的祖先路径和 ID 生成子类目的祖先路径；根类目使用斜杠。
    private String pathFor(CategoryRecord parent) {
        // 返回父节点计算出的层级或祖先路径，未指定父节点时使用根类目规则。
        return parent == null ? "/"
                : parent.path() + Long.toUnsignedString(parent.id()) + "/";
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
                "Category administration is currently unavailable.");
    }

    // 构建当前目录资源不存在错误。
    private ApiException notFound() {
        // 返回目标资源不存在对应的统一 API 异常。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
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
