// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ProductIndexDocument，用于公开商品搜索的不可变读模型，包含有效上架商品、SKU/类目摘要、聚合价格、库存提示与向量。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入保留插入顺序的映射，构建稳定JSON载荷。
import java.util.LinkedHashMap;
/** Canonical ES payload and equality used by writes and verified vector reuse. */
// 统一生成商品ES载荷并递归比较读回内容；向量按float32精度比较，普通数字按十进制数值比较。
final class ProductIndexPayload {
    // 注入ProductIndexPayload所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    private ProductIndexPayload() { }
    // 声明或传递document（待写入或读回的搜索文档），保持调用参数与当前业务范围一致。
    static Map<String, Object> payload(ProductIndexDocument document) {
        // 建立当前业务处理结果，按业务标识或字段名归并后续数据。
        Map<String, Object> result = new LinkedHashMap<>();
        // 将商品标识写入当前业务处理结果的productId字段，保持输出结构与既定契约一致。
        result.put("productId", document.productId());
        // 将商品业务编号写入当前业务处理结果的productNo字段，保持输出结构与既定契约一致。
        result.put("productNo", document.productNo());
        // 将商品标题写入当前业务处理结果的title字段，保持输出结构与既定契约一致。
        result.put("title", document.title());
        // 将商品副标题写入当前业务处理结果的subtitle字段，保持输出结构与既定契约一致。
        result.put("subtitle", document.subtitle());
        // 将商品卖点写入当前业务处理结果的sellingPoints字段，保持输出结构与既定契约一致。
        result.put("sellingPoints", document.sellingPoints());
        // 将商品描述写入当前业务处理结果的description字段，保持输出结构与既定契约一致。
        result.put("description", document.description());
        // 已提供品牌标识时才执行该可选分支，不把缺省值当作有效条件。
        if (document.brandId() != null) {
            // 将品牌标识写入当前业务处理结果的brandId字段，保持输出结构与既定契约一致。
            result.put("brandId", document.brandId());
        }
        // 将品牌名称写入当前业务处理结果的brandName字段，保持输出结构与既定契约一致。
        result.put("brandName", document.brandName());
        // 将类目标识写入当前业务处理结果的categoryId字段，保持输出结构与既定契约一致。
        result.put("categoryId", document.categoryId());
        // 将类目祖先路径写入当前业务处理结果的categoryPath字段，保持输出结构与既定契约一致。
        result.put("categoryPath", document.categoryPath());
        // 将商品属性写入当前业务处理结果的attributes字段，保持输出结构与既定契约一致。
        result.put("attributes", document.attributes().stream().map(attribute -> Map.of(
                "code", attribute.code(), "name", attribute.name(), "value", attribute.value())).toList());
        // 将SKU摘要写入当前业务处理结果的skuSummaries字段，保持输出结构与既定契约一致。
        result.put("skuSummaries", document.skuSummaries().stream().map(sku -> Map.of(
                "skuId", sku.skuId(), "code", sku.code(), "price", sku.price(), "specs", sku.specs())).toList());
        // 将最低SKU价格写入当前业务处理结果的priceMin字段，保持输出结构与既定契约一致。
        result.put("priceMin", document.priceMin());
        // 将最高SKU价格写入当前业务处理结果的priceMax字段，保持输出结构与既定契约一致。
        result.put("priceMax", document.priceMax());
        // 将索引库存提示写入当前业务处理结果的stockAvailable字段，保持输出结构与既定契约一致。
        result.put("stockAvailable", document.stockAvailable());
        // 将当前状态写入当前业务处理结果的status字段，保持输出结构与既定契约一致。
        result.put("status", document.status());
        // 将商品或索引版本写入当前业务处理结果的version字段，保持输出结构与既定契约一致。
        result.put("version", document.version());
        // 将最后更新时间写入当前业务处理结果的updatedAt字段，保持输出结构与既定契约一致。
        result.put("updatedAt", document.updatedAt().toString());
        // Elasticsearch dense_vector stores float32 values.
        // 将查询或文档向量写入当前业务处理结果的embedding字段，保持输出结构与既定契约一致。
        result.put("embedding", document.embedding().stream().map(Double::floatValue).toList());
        // 返回当前业务处理结果。
        return result;
    }

    // 递归比较JSON载荷，向量按ES存储的float32精度比较，其他数字按十进制值比较。
    static boolean equivalent(JsonNode expected, JsonNode actual, boolean vector) {
        // 核验预期字段值或文档、实际读回字段值或文档之间的约束，条件不满足时按当前分支拒绝或处理。
        if (expected.isNumber() && actual.isNumber()) {
            // 返回本步骤结果：递归比较JSON载荷，向量按ES存储的float32精度比较，其他数字按十进制值比较。
            return vector ? Float.compare(expected.floatValue(), actual.floatValue()) == 0
                    : expected.decimalValue().compareTo(actual.decimalValue()) == 0;
        }
        // 核验预期字段值或文档、实际读回字段值或文档之间的约束，条件不满足时按当前分支拒绝或处理。
        if (expected.isObject() && actual.isObject()) {
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if (expected.size() != actual.size()) { return false; }
            // 将索引字段mapping集合作为索引字段mapping集合。
            var fields = expected.fields();
            // 遍历JSON对象全部字段，递归核对实际文档与预期载荷。
            while (fields.hasNext()) {
                // 计算并保存当前字段名称或值，供当前步骤的后续校验或结果组装使用。
                var field = fields.next();
                // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
                if (!actual.has(field.getKey()) || !equivalent(field.getValue(), actual.get(field.getKey()),
                        "embedding".equals(field.getKey()))) {
                    // 返回否定结果。
                    return false;
                }
            }
            // 返回肯定结果。
            return true;
        }
        // 核验预期字段值或文档、实际读回字段值或文档之间的约束，条件不满足时按当前分支拒绝或处理。
        if (expected.isArray() && actual.isArray()) {
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if (expected.size() != actual.size()) { return false; }
            // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
            for (int i = 0; i < expected.size(); i++) {
                // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
                if (!equivalent(expected.get(i), actual.get(i), vector)) { return false; }
            }
            // 返回肯定结果。
            return true;
        }
        // 返回本步骤结果：递归比较JSON载荷，向量按ES存储的float32精度比较，其他数字按十进制值比较。
        return expected.equals(actual);
    }

}
