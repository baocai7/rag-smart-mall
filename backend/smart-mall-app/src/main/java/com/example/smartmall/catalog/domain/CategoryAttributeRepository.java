// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义类目属性绑定持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface CategoryAttributeRepository {

    // 检查绑定目标类目未删除。
    boolean existsActiveCategory(long categoryId);

    // 检查属性定义存在。
    boolean existsAttribute(long attributeId);

    // 检查类目与属性是否已经建立绑定。
    boolean existsBinding(long categoryId, long attributeId);

    // 读取指定类目的属性绑定与属性定义。
    List<ManagedCategoryAttribute> findManagedByCategory(long categoryId);

    // 按类目和属性 ID 回查绑定结果。
    Optional<ManagedCategoryAttribute> findManagedByCategoryAndAttribute(
            // 类目 ID。
            long categoryId, long attributeId);

    // 创建类目属性绑定，写入必填、SKU 规格及排序标记。
    void insertBinding(long categoryId, long attributeId,
            // 该属性是否必填。
            boolean required, boolean sku, int sortOrder);
}
