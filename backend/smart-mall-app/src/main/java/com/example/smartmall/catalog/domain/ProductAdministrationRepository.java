// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义商品持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface ProductAdministrationRepository {

    // 实时检查用户、角色及权限是否启用，并要求具备 catalog:manage 权限。
    boolean mayManage(long actor);

    // 按筛选条件计算总数并读取当前页商品摘要。
    ManagedProductPage findPage(ManagedProductQuery query);

    // 读取未删除的商品主体，再补齐媒体、SKU 与规格轴等详情。
    Optional<ManagedProductDetail> findDetail(long productId);
}
