// 声明 com.example.smartmall.shared.pagination 包，归属通用分页结构。
package com.example.smartmall.shared.pagination;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

// 统一分页结果，防御性复制数据项并校验页码、页大小和总数。
public record PageResponse<T>(
        // 定义记录字段 items（数据项列表），类型为 List<T>。
        List<T> items,
        // 定义记录字段 page（页码），类型为 int。
        int page,
        // 定义记录字段 size（每页条数），类型为 int。
        int size,
        // 定义记录字段 totalElements（totalElements），类型为 long。
        long totalElements,
        // 定义记录字段 totalPages（totalPages），类型为 int。
        int totalPages) {

    // 防御性复制分页数据，并拒绝非法的页码、页大小和总数。
    public PageResponse {
        // 把 `items == null ? List.of() : List.copyOf(items)` 保存到数据项列表。
        items = items == null ? List.of() : List.copyOf(items);
        // 检查 `page < 0 || size < 1 || totalElements < 0 || totalPages < 0`；条件满足时拒绝当前输入或状态。
        if (page < 0 || size < 1 || totalElements < 0 || totalPages < 0) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Page metadata must be non-negative and size must be positive.");
        }
    }
}
