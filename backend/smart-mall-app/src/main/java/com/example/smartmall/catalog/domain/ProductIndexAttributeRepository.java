// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;

/** Catalog owns the query of product attributes exported to the search read model. */
// 定义可导出到商品搜索索引的启用属性查询契约。
public interface ProductIndexAttributeRepository {
    // 读取商品关联的启用属性，返回属性编码、名称与可展示的文本值。
    List<Attribute> findEnabled(long productId);

    // 定义索引使用的属性编码、名称与文本值。
    record Attribute(String code, String name, String value) { }
}
