// 声明角色权限所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 AuthorizationSnapshot：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
// 引入 RbacRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RbacRepository;
// 引入 LinkedHashSet：使用集合、可选值、编码及文本工具。
import java.util.LinkedHashSet;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 角色权限：实现数据库、缓存或密码学等基础设施适配。
public class MybatisRbacRepository implements RbacRepository {

    // 声明角色、权限和用户状态的数据库映射数据库映射器依赖，由构造器注入后供业务使用。
    private final RbacMapper mapper;

    // 通过构造器接收角色权限所需依赖，并保存供后续业务调用。
    public MybatisRbacRepository(RbacMapper mapper) {
        // 保存角色、权限和用户状态的数据库映射数据库映射器依赖或配置，供实例方法复用。
        this.mapper = mapper;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明只读事务。
    @Transactional(readOnly = true)
    // 从数据库中关联有效用户、有效角色和权限，组装去重后的授权快照。
    public Optional<AuthorizationSnapshot> findActiveAuthorization(long userId) {
        // 取得优先取得缓存权限；未命中时加载数据库中的有效用户及角色权限的结果，保存为用户角色权限关联行列表供后续使用。
        List<RbacMapper.AuthorizationRow> rows = mapper.findActiveAuthorization(userId);
        // 若用户角色权限关联行列表中没有记录，进入此分支处理。
        if (rows.isEmpty()) {
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.empty();
        }

        // 取得用户角色权限关联行列表中的getFirst，保存为登录账号或账号记录供后续使用。
        RbacMapper.AuthorizationRow account = rows.getFirst();
        // 取得去重并保留顺序的集合，保存为角色集合供后续使用。
        Set<String> roles = new LinkedHashSet<>();
        // 取得去重并保留顺序的集合，保存为有效权限编码集合供后续使用。
        Set<String> permissions = new LinkedHashSet<>();
        // 逐项处理用户角色权限关联行列表，使每条记录遵循相同业务规则。
        for (RbacMapper.AuthorizationRow row : rows) {
            // 若当前数据与业务边界比较所得的判定，进入此分支处理。
            if (row.roleCode() != null) {
                // 向角色集合追加本条数据或绑定参数。
                roles.add(row.roleCode());
            }
            // 若当前数据与业务边界比较所得的判定，进入此分支处理。
            if (row.permissionCode() != null) {
                // 向有效权限编码集合追加本条数据或绑定参数。
                permissions.add(row.permissionCode());
            }
        }
        // 将查询命中或缺失转换为显式可选结果返回。
        return Optional.of(new AuthorizationSnapshot(
                // 传入登录账号或账号记录中的用户 ID、登录账号或账号记录中的规范化用户名、角色集合、有效权限编码集合，按上方方法或记录构造器的参数顺序绑定。
                account.userId(), account.username(), roles, permissions));
    }
}
