// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 定义本人收货地址版本与当前下单权限查询的数据访问契约。
public interface CheckoutRepository {

    // 检查账号当前是否具有顾客下单权限。
    boolean canCreateOwnOrder(long actorId);

    // 查询属于该用户且未删除的地址版本与密文。
    Optional<CheckoutAddressRevision> findOwnedAddressRevision(long userId, long addressId);
}
