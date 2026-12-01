// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义商品投影状态、游标扫描及统计契约，为重建和发布校验提供目录事实。
public interface ProductProjectionStateRepository {
    // 读取商品当前版本、状态及软删除标记，供索引判断是否保留文档。
    Optional<State> find(long productId);

    // 按 ID 递增扫描游标后的商品 ID，包含用于处理删除状态的投影记录。
    java.util.List<Long> scanAfter(long afterId,int limit);
    // 统计商品总量与未删除的上架商品数量。
    Counts counts();
    // 定义商品总数与未删除上架商品数量。
    record Counts(long products,long onSaleProducts) { }

    // 定义商品投影的标识、版本、状态和删除标记。
    record State(long id, long version, String status, boolean deleted) { }
}
