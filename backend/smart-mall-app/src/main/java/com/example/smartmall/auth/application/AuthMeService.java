// 声明当前登录用户资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 AuthMeRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthMeRepository;
// 引入 AuthMeRecord：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthMeRepository.AuthMeRecord;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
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
// 当前用户查询：读取有效用户基础资料，在查询前后核对当前身份及数据库授权，防止撤权期间继续返回资料。
public class AuthMeService {

    // 声明当前登录用户资料数据仓储依赖，由构造器注入后供业务使用。
    private final AuthMeRepository repository;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收当前登录用户资料所需依赖，并保存供后续业务调用。
    public AuthMeService(AuthMeRepository repository, CurrentPrincipalProvider principals) {
        // 保存当前登录用户资料数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 更新isolation为当前表达式确定的业务值。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源。
    public AuthUserView current() {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得读取当前有效用户的基础资料的结果，保存为me供后续使用。
            AuthMeRecord me = repository.findActiveMe(actor).orElse(null);
            // 若me为空，进入此分支处理。
            if (me == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Current user was not found.");
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 取得当前请求的有效认证主体，保存为当前认证主体供后续使用。
            CurrentPrincipal principal = principals.current()
                    // 缺少所需记录时抛出约定异常。
                    .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
            // 构造并返回AuthUser对象，字段按下方实参组织。
            return new AuthUserView(
                    // 传入me中的记录 ID，对应上方调用或结果构造中的参数。
                    me.id(),
                    // 传入me中的规范化用户名，对应上方调用或结果构造中的参数。
                    me.username(),
                    // 传入按映射、过滤或排序规则处理后的集合，对应上方调用或结果构造中的参数。
                    principal.roles().stream().sorted().toList(),
                    // 传入按映射、过滤或排序规则处理后的集合，对应上方调用或结果构造中的参数。
                    principal.permissions().stream().sorted().toList());
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认有效的认证主体取得用户 ID。
                .userId();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 若数据库实时授权检查未通过，进入此分支处理。
            if (!repository.canReadCatalog(actor)) {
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog read permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Current user is currently unavailable.");
    }

    // 以不可变记录承载当前登录用户资料的 AuthUserView，供层间传递或形成快照。
    public record AuthUserView(long id, String username, List<String> roles, List<String> permissions) {
        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public AuthUserView {
            // 更新角色集合为集合的不可变副本，防止外部修改快照。
            roles = List.copyOf(roles);
            // 更新有效权限编码集合为集合的不可变副本，防止外部修改快照。
            permissions = List.copyOf(permissions);
        }
    }
}
