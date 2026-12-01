// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;

// 保存类目相关的不可变字段，作为目录业务各层之间传递的数据载体。
public record CategoryTreeNode(
        // 记录标识。
        long id,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 类目层级。
        int level,
        // 子类目节点。
        List<CategoryTreeNode> children) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public CategoryTreeNode {
        // 设置子类目节点：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        children = List.copyOf(children);
    }
}
