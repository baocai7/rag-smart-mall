// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 FulfillmentManagementAccess，用于分别读取普通履约和模拟物流当前授权的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过数据库分别核对普通履约双权限和模拟物流管理员权限，生成当前仓库范围。
public class JdbcFulfillmentManagementAccess implements FulfillmentManagementAccess {
    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbc;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcFulfillmentManagementAccess(JdbcTemplate jdbc) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbc = jdbc;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 依据有效账号角色与权限计算当前仓库访问范围。
    public Optional<WarehouseAccessScope> findCurrentScope(long userId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return jdbc.query("""
                SELECT MAX(CASE WHEN r.role_code='PLATFORM_ADMIN' THEN 1 ELSE 0 END)
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id=u.id
                JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                  AND 2=(
                    SELECT COUNT(DISTINCT p.permission_code)
                    FROM sys_user_role granted
                    JOIN sys_role gr ON gr.id=granted.role_id AND gr.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=gr.id
                    JOIN sys_permission p ON p.id=rp.permission_id
                    WHERE granted.user_id=u.id
                      AND p.permission_code IN ('fulfillment:manage','order:read-authorized')
                  )
                HAVING COUNT(*)>0
                """, rs -> rs.next()
                        // 读取构造当前测试声明的值或参数组合所得结果并填入当前业务对象。
                        ? Optional.of(new WarehouseAccessScope(userId, rs.getInt(1)==1))
                        // 按调用顺序传入构造没有商品条目的购物车快照所得结果、用户编号。
                        : Optional.empty(), userId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 依据模拟物流专用权限计算当前仓库访问范围。
    public Optional<WarehouseAccessScope> findMockLogisticsScope(long userId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权；在数据库内限制返回条数或分页范围。
        return jdbc.query("""
                SELECT 1
                FROM sys_user u
                JOIN sys_user_role ur ON ur.user_id=u.id
                JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  AND r.role_code='PLATFORM_ADMIN'
                WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1 FROM sys_user_role granted
                    JOIN sys_role gr ON gr.id=granted.role_id AND gr.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=gr.id
                    JOIN sys_permission p ON p.id=rp.permission_id
                    WHERE granted.user_id=u.id AND p.permission_code='fulfillment:manage'
                  )
                LIMIT 1
                """, rs -> rs.next()
                        // 按当前表达式继续组合构造当前测试声明的值或参数组合所得结果。
                        ? Optional.of(new WarehouseAccessScope(userId,true))
                        // 按调用顺序传入构造没有商品条目的购物车快照所得结果、用户编号。
                        : Optional.empty(), userId);
    }
}
