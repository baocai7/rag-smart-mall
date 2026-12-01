// 声明Health所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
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
// 管理端健康查询：在独立只读事务中取得组件和失败任务快照，读取前后核对实时平台健康权限。
public class AdminHealthService {
    // 声明健康快照查询端口依赖，由构造器注入后供业务使用。
    private final AdminHealthSnapshotPort port;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收Health所需依赖，并保存供后续业务调用。
    public AdminHealthService(AdminHealthSnapshotPort port, CurrentPrincipalProvider principals) {
        // 保存健康快照查询端口依赖或配置，供实例方法复用。
        this.port = port;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取Health并组织返回快照。
    public Bundle read() {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得读取Health快照的结果，保存为平台健康或任务快照供后续使用。
            AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = port.snapshot();
            // 取得taskSnapshot的结果，保存为任务队列与失败任务摘要供后续使用。
            AdminHealthSnapshotPort.AdminTaskSnapshot tasks = port.taskSnapshot();
            // 若任务队列与失败任务摘要为空，进入此分支处理。
            if (tasks == null) {
                // 更新任务队列与失败任务摘要为TaskSnapshot对象。
                tasks = new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of());
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 构造并返回Bundle对象，字段按下方实参组织。
            return new Bundle(snapshot, tasks);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException e) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        // 若数据库实时授权检查未通过，进入此分支处理。
        if (!port.mayRead(actor)) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
        // 返回通过授权的操作者 ID。
        return actor;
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform health permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Platform health is currently unavailable.");
    }

    // 以不可变记录承载Health的 Bundle，供层间传递或形成快照。
    public record Bundle(AdminHealthSnapshotPort.AdminHealthSnapshot snapshot,
            // 接收任务队列与失败任务摘要，供本方法或记录组件使用。
            AdminHealthSnapshotPort.AdminTaskSnapshot tasks) {
    }
}
