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
// 引入有序列表。
import java.util.List;
// 引入统一处理数据库访问故障。
import org.springframework.dao.DataAccessException;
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
// 读取指定有效类目绑定的属性，查询前后均核验目录管理权限。
public class CategoryAttributeAdministrationService {

    // 目录数据访问端口。
    private final CategoryAttributeRepository repository;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入类目属性绑定处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public CategoryAttributeAdministrationService(CategoryAttributeRepository repository,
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

    // 使用只读事务，每次开启独立事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务仅读取已提交数据，超时五秒后由事务管理器终止等待。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取类目属性绑定管理列表，查询前后均复核实时目录管理权限。
    public List<ManagedCategoryAttribute> list(long categoryId) {
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 目标类目不存在或已删除，复核权限后返回资源不存在。
            if (!repository.existsActiveCategory(categoryId)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：目标资源不存在。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "category not found.");
            }
            // 读取此类目的属性绑定、属性定义和排序标记。
            var result = repository.findManagedByCategory(categoryId);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回已重新核验当前权限的类目属性绑定查询结果。
            return result;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 再次授权并核对操作者未变化，使权限撤销或身份切换不会被本次查询结果掩盖。
    private void recheck(long actor) {
        // 再次授权后用户身份发生变化，拒绝本次结果。
        if (authorize() != actor) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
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
}
