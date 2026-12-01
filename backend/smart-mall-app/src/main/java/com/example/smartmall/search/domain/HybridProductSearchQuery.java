// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** A fixed top-100 fusion window, independent of the requested page. */
// 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
public record HybridProductSearchQuery(String text, String categoryId, String brandId,
        // 声明或传递minPrice（价格下界）、maxPrice（价格上界）、onlyInStock（仅有库存条件）、page（页码或单路结果页）、pageSize（每页条数），保持调用参数与当前业务范围一致。
        BigDecimal minPrice, BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize,
        // 声明或传递sort（服务端排序策略）、brandName（品牌名称），保持调用参数与当前业务范围一致。
        ProductSearchSort sort, String brandName) {
    // 默认按相关度；复用单路查询的金额和ID校验，并单独限制混合结果只能访问前100个候选。
    public HybridProductSearchQuery {
        // 计算并保存服务端排序策略，供当前步骤的后续校验或结果组装使用。
        sort = sort == null ? ProductSearchSort.RELEVANCE : sort;
        // 将单路商品召回条件对象作为validated。
        var validated = new ProductSearchQuery(text, categoryId, brandId, minPrice, maxPrice,
                onlyInStock, page, pageSize, List.of(), ProductSearchSort.RELEVANCE, brandName);
        // 将查询文本作为查询文本。
        text = validated.text();
        // 将类目标识作为类目标识。
        categoryId = validated.categoryId();
        // 将品牌标识作为品牌标识。
        brandId = validated.brandId();
        // 将品牌名称作为品牌名称。
        brandName = validated.brandName();
        // 混合检索只融合固定前100个候选，不能用更深页码假定全目录结果可访问。
        if ((long) page * pageSize > ProductSearchQuery.VECTOR_CANDIDATE_WINDOW) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Hybrid search is limited to its first 100 candidates.");
        }
    }

    // 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
    public HybridProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            // 声明或传递maxPrice（价格上界）、onlyInStock（仅有库存条件）、page（页码或单路结果页）、pageSize（每页条数），保持调用参数与当前业务范围一致。
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize) {
        // 兼容未指定排序和品牌名称的调用，补上相关度排序和空品牌名称。
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize,
                // 默认相关度排序，且不额外使用品牌名称条件。
                ProductSearchSort.RELEVANCE, null);
    }

    // 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
    public HybridProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            // 声明或传递maxPrice（价格上界）、onlyInStock（仅有库存条件）、page（页码或单路结果页）、pageSize（每页条数）、sort（服务端排序策略），保持调用参数与当前业务范围一致。
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize, ProductSearchSort sort) {
        // 兼容已指定排序但未指定品牌名称的调用。
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize, sort, null);
    }

    // 构造BM25前100条候选查询，保留同一套类目、品牌、价格和库存硬条件。
    public ProductSearchQuery keywordCandidates() {
        // 返回单路商品召回条件对象。
        return new ProductSearchQuery(text, categoryId, brandId, minPrice, maxPrice, onlyInStock,
                // 召回统一取第1页100条并按相关度排序，用户请求的价格排序在融合后执行。
                1, ProductSearchQuery.VECTOR_CANDIDATE_WINDOW, List.of(), ProductSearchSort.RELEVANCE, brandName);
    }

    // 构造kNN前100条查询；文本留空，与关键词分路保持相同硬过滤。
    public ProductSearchQuery vectorCandidates(List<Double> vector) {
        // 返回单路商品召回条件对象。
        return new ProductSearchQuery("", categoryId, brandId, minPrice, maxPrice, onlyInStock,
                // 向量分路也固定取第1页100条，排序保持相关度直到融合完成。
                1, ProductSearchQuery.VECTOR_CANDIDATE_WINDOW, vector, ProductSearchSort.RELEVANCE, brandName);
    }
}
