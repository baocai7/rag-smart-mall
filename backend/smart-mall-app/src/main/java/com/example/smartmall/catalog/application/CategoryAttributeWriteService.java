// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入类目属性绑定持久化访问端口。
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
// 引入属性定义与类目绑定标记。
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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
// 把已有属性绑定到有效类目，防止重复绑定，并保存必填、SKU 规格与排序配置。
public class CategoryAttributeWriteService {

    // 目录数据访问端口。
    private final CategoryAttributeRepository repository;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入类目属性绑定处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public CategoryAttributeWriteService(CategoryAttributeRepository repository,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
        // 保存注入的商品管理详情与实时权限读取端口。
        this.administrationRepository = administrationRepository;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验类目属性绑定创建输入与当前权限，写入数据后重新读取完整管理结果。
    public ManagedCategoryAttribute create(CreateCategoryAttributeCommand command) {
        // 显示排序值不能为负，拒绝该写入请求。
        if (command.sortOrder() < 0) {
            // 抛出错误：类目属性排序值不能为负。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "sortOrder must be at least 0.");
        }
        // 在事务内检查当前权限并完成类目属性绑定读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 绑定目标类目不存在或已删除，拒绝创建绑定。
            if (!repository.existsActiveCategory(command.categoryId())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：引用类目不存在。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Category was not found.");
            }
            // 待绑定属性不存在，拒绝创建绑定。
            if (!repository.existsAttribute(command.attributeId())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：引用属性不存在。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Attribute was not found.");
            }
            // 补齐条件更新的字段与版本参数，失败分支按当前资源或版本冲突处理。
            if (repository.existsBinding(command.categoryId(), command.attributeId())) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：并发版本变化或唯一性约束冲突。
                throw conflict();
            }
            // 在事务内检查当前权限并完成类目属性绑定读写，统一处理持久化故障。
            try {
                // 写入类目和属性的关联及必填、SKU 标记。
                repository.insertBinding(
                        // 向当前命令、记录或响应传入类目 ID。
                        command.categoryId(),
                        // 向当前命令、记录或响应传入属性 ID。
                        command.attributeId(),
                        // 向当前命令、记录或响应传入该属性是否必填。
                        command.required(),
                        // 向当前命令、记录或响应传入SKU 记录或查询条件。
                        command.sku(),
                        // 向当前命令、记录或响应传入显示排序值。
                        command.sortOrder());
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：并发版本变化或唯一性约束冲突。
                throw conflict();
            }
            // 向当前命令、记录或响应传入类目 ID、属性 ID。
            var created = requireManaged(command.categoryId(), command.attributeId(), actor);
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

    // 回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
    private ManagedCategoryAttribute requireManaged(long categoryId, long attributeId, long actor) {
        // 按类目与属性 ID 回查刚创建的绑定，确认其可作为完整管理结果返回。
        var found = repository.findManagedByCategoryAndAttribute(categoryId, attributeId).orElse(null);
        // 回查记录不存在，先复核权限再处理缺失。
        if (found == null) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "Created category attribute binding could not be loaded.");
        }
        // 返回查询到的记录。
        return found;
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
                "Category attribute administration is currently unavailable.");
    }

    // 构建版本或唯一性冲突错误。
    private ApiException conflict() {
        // 返回数据版本或唯一性冲突对应的统一 API 异常。
        return new ApiException(ErrorCode.STATE_CONFLICT,
                "Category attribute binding already exists.");
    }
}
