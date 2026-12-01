// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;

/** Exact, bounded lookup of current catalog definitions, never product search. */
// 为导购提供有界的当前目录精确查询；返回至多两个匹配以便上层检测名称歧义，不执行商品搜索。
public interface GuideCatalogRepository {
    // 按名称精确查找祖先链均启用、层级有效的叶子类目 ID，保留多结果以发现歧义。
    List<Long> findLeafCategoryIds(String label);
    // 按类目与名称或编码读取启用的 SKU 属性定义。
    List<Attribute> findSkuAttributes(long categoryId, String label);
    // 按名称精确读取启用且未删除品牌的正式名称，保留多结果以发现歧义。
    List<String> findBrandNames(String label);
    // 按 ID 读取当前启用类目名称，供导购确认时反向校验。
    List<String> findCategoryNames(long id);
    // 按正式品牌名称读取启用品牌 ID，检测同名歧义或实体替换。
    List<Long> findBrandIds(String label);
    // 规格属性编码、值类型及预定义选项 JSON，供导购检查受控规格。
    record Attribute(String code, String valueType, String optionJson) { }
}
