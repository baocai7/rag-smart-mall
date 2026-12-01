// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 UserAddressRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressRepository;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 OptionalLong：使用集合、可选值、编码及文本工具。
import java.util.OptionalLong;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 用户收货地址：实现数据库、缓存或密码学等基础设施适配。
public class JdbcUserAddressRepository implements UserAddressRepository {

    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造器接收用户收货地址所需依赖，并保存供后续业务调用。
    public JdbcUserAddressRepository(JdbcTemplate jdbcTemplate) {
        // 保存JDBC 数据库访问器依赖或配置，供实例方法复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 锁定有效用户行，以串行化同一用户的地址写入。
    public boolean lockActiveUser(long userId) {
        // 查询用户；使用行锁串行化并发修改，动态值通过参数绑定传入。
        return !jdbcTemplate.queryForList("""
                SELECT id FROM sys_user
                WHERE id = ? AND status = 'ACTIVE' AND deleted_at IS NULL
                FOR UPDATE
                """, Long.class, userId).isEmpty();
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 从实时角色权限关系核实用户能否管理自己的地址。
    public boolean canAccessOwnAddresses(long actorId) {
        // 查询用户、用户角色关联、角色；动态值通过参数绑定传入。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='CUSTOMER'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 检查用户是否已有未删除地址。
    public boolean hasActiveAddress(long userId) {
        // 查询用户地址；动态值通过参数绑定传入。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address
                WHERE user_id = ? AND deleted_at IS NULL
                """, Integer.class, userId);
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return count != null && count > 0;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 读取指定用户的未删除地址。
    public List<StoredUserAddress> findActiveByOwner(long userId) {
        // 查询用户地址；动态值通过参数绑定传入。
        return jdbcTemplate.query("""
                SELECT id, user_id, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher,
                       address_label, is_default
                FROM sys_user_address
                WHERE user_id = ? AND deleted_at IS NULL
                ORDER BY is_default DESC, updated_at DESC, id DESC
                """, (resultSet, rowNumber) -> map(resultSet), userId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 同时限定所属用户和地址 ID，并锁定未删除地址。
    public Optional<StoredUserAddress> lockActiveByOwner(long userId, long addressId) {
        // 查询用户地址；使用行锁串行化并发修改，动态值通过参数绑定传入。
        List<StoredUserAddress> rows = jdbcTemplate.query("""
                SELECT id, user_id, receiver_cipher, phone_cipher, phone_hash,
                       province_code, city_code, district_code, detail_cipher,
                       address_label, is_default
                FROM sys_user_address
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                FOR UPDATE
                """, (resultSet, rowNumber) -> map(resultSet), addressId, userId);
        // 按查询是否命中返回可选记录，避免直接访问空结果。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 清除该用户现有地址的默认标记。
    public void clearDefault(long userId) {
        // 按条件更新用户地址；动态值通过参数绑定传入。
        jdbcTemplate.update("""
                UPDATE sys_user_address SET is_default = 0
                WHERE user_id = ? AND is_default = 1 AND deleted_at IS NULL
                """, userId);
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 创建用户收货地址记录。
    public void create(StoredUserAddress address) {
        // 向用户地址写入记录；动态值通过参数绑定传入。
        requireSingleRow(jdbcTemplate.update("""
                INSERT INTO sys_user_address
                  (id, user_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher,
                   address_label, is_default)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, address.id(), address.userId(), address.receiverCipher(),
                // 传入收货地址记录中的联系电话密文、收货地址记录中的联系电话查询摘要、收货地址记录中的省级行政区编码，按上方方法或记录构造器的参数顺序绑定。
                address.phoneCipher(), address.phoneHash(), address.provinceCode(),
                // 传入收货地址记录中的市级行政区编码、收货地址记录中的区县行政区编码、收货地址记录中的详细地址密文，按上方方法或记录构造器的参数顺序绑定。
                address.cityCode(), address.districtCode(), address.detailCipher(),
                // 传入收货地址记录中的地址标签、根据该地址的默认标记满足本次分支条件选择一或当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                address.addressLabel(), address.defaultAddress() ? 1 : 0), "address");
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 更新用户收货地址记录。
    public void update(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收地址 ID，供本方法或记录组件使用。
            long addressId,
            // 接收收件人姓名密文，供本方法或记录组件使用。
            byte[] receiverCipher,
            // 接收联系电话密文，供本方法或记录组件使用。
            byte[] phoneCipher,
            // 接收联系电话查询摘要，供本方法或记录组件使用。
            byte[] phoneHash,
            // 接收省级行政区编码，供本方法或记录组件使用。
            String provinceCode,
            // 接收市级行政区编码，供本方法或记录组件使用。
            String cityCode,
            // 接收区县行政区编码，供本方法或记录组件使用。
            String districtCode,
            // 接收详细地址密文，供本方法或记录组件使用。
            byte[] detailCipher,
            // 接收地址标签，供本方法或记录组件使用。
            String addressLabel) {
        // 按条件更新用户地址；动态值通过参数绑定传入。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE sys_user_address
                SET receiver_cipher = ?, phone_cipher = ?, phone_hash = ?,
                    province_code = ?, city_code = ?, district_code = ?,
                    detail_cipher = ?, address_label = ?
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, receiverCipher, phoneCipher, phoneHash, provinceCode, cityCode,
                // 传入区县行政区编码、详细地址密文、地址标签、地址 ID、当前表达式确定的业务值，按上方方法或记录构造器的参数顺序绑定。
                districtCode, detailCipher, addressLabel, addressId, userId), "address");
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 将指定用户所属地址设为默认地址。
    public void makeDefault(long userId, long addressId) {
        // 按条件更新用户地址；动态值通过参数绑定传入。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE sys_user_address SET is_default = 1
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, addressId, userId), "default address");
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 标记地址已删除并取消默认标记。
    public void softDelete(long userId, long addressId) {
        // 按条件更新用户地址；动态值通过参数绑定传入。
        requireSingleRow(jdbcTemplate.update("""
                UPDATE sys_user_address
                SET is_default = 0, deleted_at = CURRENT_TIMESTAMP(3)
                WHERE id = ? AND user_id = ? AND deleted_at IS NULL
                """, addressId, userId), "deleted address");
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 选择另一条未删除地址作为默认地址候选。
    public OptionalLong findReplacementDefault(long userId, long excludedAddressId) {
        // 查询用户地址；按上限截取结果，动态值通过参数绑定传入。
        List<Long> rows = jdbcTemplate.queryForList("""
                SELECT id FROM sys_user_address
                WHERE user_id = ? AND id <> ? AND deleted_at IS NULL
                ORDER BY updated_at DESC, id DESC
                LIMIT 1
                """, Long.class, userId, excludedAddressId);
        // 按查询是否命中返回可选记录，避免直接访问空结果。
        return rows.isEmpty() ? OptionalLong.empty() : OptionalLong.of(rows.getFirst());
    }

    // 把数据库结果转换为业务记录。
    private StoredUserAddress map(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        // 构造并返回StoredUserAddress对象，字段按下方实参组织。
        return new StoredUserAddress(
                // 传入数据库列 id 的值，对应上方调用或结果构造中的参数。
                resultSet.getLong("id"),
                // 传入数据库列 user_id 的值，对应上方调用或结果构造中的参数。
                resultSet.getLong("user_id"),
                // 传入数据库列 receiver_cipher 的值，对应上方调用或结果构造中的参数。
                resultSet.getBytes("receiver_cipher"),
                // 传入数据库列 phone_cipher 的值，对应上方调用或结果构造中的参数。
                resultSet.getBytes("phone_cipher"),
                // 传入数据库列 phone_hash 的值，对应上方调用或结果构造中的参数。
                resultSet.getBytes("phone_hash"),
                // 传入数据库列 province_code 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("province_code"),
                // 传入数据库列 city_code 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("city_code"),
                // 传入数据库列 district_code 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("district_code"),
                // 传入数据库列 detail_cipher 的值，对应上方调用或结果构造中的参数。
                resultSet.getBytes("detail_cipher"),
                // 传入数据库列 address_label 的值，对应上方调用或结果构造中的参数。
                resultSet.getString("address_label"),
                // 传入数据库列 is_default 的值，对应上方调用或结果构造中的参数。
                resultSet.getBoolean("is_default"));
    }

    // 要求数据库恰好变更一行，防止丢失更新被当作成功。
    private void requireSingleRow(int affectedRows, String operation) {
        // 若当前数据与业务边界比较所得的判定，进入此分支处理。
        if (affectedRows != 1) {
            // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
            throw new IllegalStateException("Expected one row while writing " + operation);
        }
    }
}
