// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 定义商品持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface ProductSearchVersionRepository {
    /** Record a verified ES projection without decreasing the previously confirmed version. */
    // 确认搜索索引已应用的版本，拒绝超前确认并保证已确认版本不会回退。
    boolean acknowledge(long productId, long appliedVersion);
}
