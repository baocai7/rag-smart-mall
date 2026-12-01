// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 CheckoutAddressRevision，用于封装结算地址版本与密文，供下单发现预览后发生的地址变化。
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
// 引入 CheckoutRepository，用于定义本人收货地址版本与当前下单权限查询的数据访问契约。
import com.example.smartmall.trade.domain.CheckoutRepository;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现本人收货地址版本与当前下单权限查询。
public class JdbcCheckoutRepository implements CheckoutRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcCheckoutRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有顾客下单权限。
    public boolean canCreateOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='order:create'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 查询属于该用户且未删除的地址版本与密文。
    public Optional<CheckoutAddressRevision> findOwnedAddressRevision(
            // 声明用户编号。
            long userId,
            // 声明收货地址编号。
            long addressId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：用户地址表；问号参数由调用处按顺序绑定。
        List<CheckoutAddressRevision> rows = jdbcTemplate.query("""
                SELECT id, updated_at, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher
                FROM sys_user_address
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new CheckoutAddressRevision(
                // 读取数据库 id 列的记录编号并填入当前业务对象。
                resultSet.getLong("id"),
                // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
                resultSet.getTimestamp("updated_at").toInstant(),
                // 读取数据库 receiver_cipher 列的收货人姓名密文并填入当前业务对象。
                resultSet.getBytes("receiver_cipher"),
                // 读取数据库 phone_cipher 列的收货联系电话密文并填入当前业务对象。
                resultSet.getBytes("phone_cipher"),
                // 读取数据库 phone_hash 列的收货联系电话摘要并填入当前业务对象。
                resultSet.getBytes("phone_hash"),
                // 读取数据库 province_code 列的省级区划编码并填入当前业务对象。
                resultSet.getString("province_code"),
                // 读取数据库 city_code 列的市级区划编码并填入当前业务对象。
                resultSet.getString("city_code"),
                // 读取数据库 district_code 列的区县区划编码并填入当前业务对象。
                resultSet.getString("district_code"),
                // 读取数据库 detail_cipher 列的详细地址密文并填入当前业务对象。
                resultSet.getBytes("detail_cipher")), addressId, userId);
        // 有结果时返回第一条记录，查无结果时返回空的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }
}
