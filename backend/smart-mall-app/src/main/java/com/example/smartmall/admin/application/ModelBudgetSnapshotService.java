// 声明模型预算使用快照所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 ModelBudgetSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.ModelBudgetSettingsRepository;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 ModelCallBudgetSnapshot：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
// 引入 ModelCallBudgetStatusPort：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 TransactionException：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 模型预算使用快照：编排业务校验、授权检查与依赖调用。
public class ModelBudgetSnapshotService {
    // 声明状态编码依赖，由构造器注入后供业务使用。
    private final ModelCallBudgetStatusPort status;
    // 声明模型调用预算配置数据仓储依赖，由构造器注入后供业务使用。
    private final ModelBudgetSettingsRepository repository;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收模型预算使用快照所需依赖，并保存供后续业务调用。
    public ModelBudgetSnapshotService(
            // 接收状态编码，供本方法或记录组件使用。
            ModelCallBudgetStatusPort status,
            // 接收模型调用预算配置数据仓储，供本方法或记录组件使用。
            ModelBudgetSettingsRepository repository,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 保存状态编码依赖或配置，供实例方法复用。
        this.status = status;
        // 保存模型调用预算配置数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取模型预算使用快照并组织返回快照。
    public ModelCallBudgetSnapshot read() {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得状态编码中的本次读取结果快照，保存为本次读取结果快照供后续使用。
            ModelCallBudgetSnapshot snapshot = status.snapshot();
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回本次读取结果快照。
            return snapshot;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认有效的认证主体取得用户 ID。
                .userId();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 若数据库实时授权检查未通过，进入此分支处理。
            if (!repository.mayManage(actor)) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 返回通过授权的操作者 ID。
            return actor;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor) {
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if (authorize() != actor) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
    }

    // 构造当前业务权限不足的 API 异常。
    private ApiException denied() {
        // 返回权限不足错误对应的异常对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform configuration permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Model budget status is currently unavailable.");
    }
}
