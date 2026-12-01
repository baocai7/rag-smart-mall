// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入字典类型及条目数据。
import com.example.smartmall.catalog.domain.DictionaryDefinition;
// 引入有序列表。
import java.util.List;

// 定义对外返回的字典数据结构，转换方法负责将领域结果映射为接口字段。
public record DictionaryResponse(
        // 字典类型编码。
        String typeCode,
        // 字典类型名称。
        String typeName,
        // 描述文本。
        String description,
        // 当前页数据。
        List<DictionaryItemResponse> items) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public DictionaryResponse {
        // 设置当前页数据：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        items = List.copyOf(items);
    }

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static DictionaryResponse from(DictionaryDefinition dictionary) {
        // 返回字典接口响应。
        return new DictionaryResponse(
                // 向当前命令、记录或响应传入字典类型编码。
                dictionary.typeCode(),
                // 向当前命令、记录或响应传入字典类型名称。
                dictionary.typeName(),
                // 向当前命令、记录或响应传入描述文本。
                dictionary.description(),
                dictionary.items().stream().map(DictionaryItemResponse::from).toList());
    }

    // 定义对外返回的字典条目。
    public record DictionaryItemResponse(String code, String name, int sortOrder) {

        // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
        private static DictionaryItemResponse from(DictionaryDefinition.DictionaryItem item) {
            // 返回对外返回的字典条目。
            return new DictionaryItemResponse(item.code(), item.name(), item.sortOrder());
        }
    }
}
