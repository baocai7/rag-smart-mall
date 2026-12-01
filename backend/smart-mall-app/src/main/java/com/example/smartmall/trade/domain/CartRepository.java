// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 OptionalInt 保存集合可选结果或处理编码。
import java.util.OptionalInt;
// 使用 OptionalLong 保存集合可选结果或处理编码。
import java.util.OptionalLong;

// 定义有效购物车和条目写入、实时商品库存查询以及顾客权限校验的数据访问契约。
public interface CartRepository {

    // 检查账号当前是否具有顾客购物车权限。
    boolean canAccessOwnCart(long actorId);

    // 锁定有效用户记录，协调同一用户的购物车和下单写入。
    boolean lockActiveUser(long userId);

    // 查找该用户当前有效购物车的编号。
    OptionalLong findActiveCartId(long userId);

    // 为用户创建有效购物车主记录。
    void createActiveCart(long cartId, long userId);

    // 读取规格当前可售状态与启用仓库中的可用库存。
    Optional<CartSkuAvailability> findSkuAvailability(long skuId);

    // 锁定购物车商品条目并读取当前数量。
    OptionalInt lockItemQuantity(long cartId, long skuId);

    // 新建购物车商品条目。
    void createItem(long itemId, long cartId, long skuId, int quantity);

    // 修改购物车商品数量。
    void updateItemQuantity(long cartId, long skuId, int quantity);

    // 修改购物车商品是否勾选。
    void updateItemSelection(long cartId, long skuId, boolean selected);

    // 删除指定购物车商品条目。
    void deleteItem(long cartId, long skuId);

    // 读取有效购物车并重新计算商品有效性和金额。
    CartSnapshot findActiveCart(long userId);
}
