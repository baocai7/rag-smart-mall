// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;

// 保存字典类型的编码、名称、说明和有序条目，构造时固定条目列表。
public record DictionaryDefinition(
        // 字典类型编码。
        String typeCode,
        // 字典类型名称。
        String typeName,
        // 描述文本。
        String description,
        // 当前页数据。
        List<DictionaryItem> items) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public DictionaryDefinition {
        // 设置当前页数据：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        items = List.copyOf(items);
    }

    // 定义字典条目编码、显示名称及排序值。
    public record DictionaryItem(String code, String name, int sortOrder) {
    }
}
