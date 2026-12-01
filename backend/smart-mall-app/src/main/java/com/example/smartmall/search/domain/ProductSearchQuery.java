// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** One bounded retriever query. Hybrid orchestration invokes BM25 and kNN separately. */
// 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
public record ProductSearchQuery(
        // 声明或传递text（查询文本），保持调用参数与当前业务范围一致。
        String text,
        // 声明或传递categoryId（类目标识），保持调用参数与当前业务范围一致。
        String categoryId,
        // 声明或传递brandId（品牌标识），保持调用参数与当前业务范围一致。
        String brandId,
        // 声明或传递minPrice（价格下界），保持调用参数与当前业务范围一致。
        BigDecimal minPrice,
        // 声明或传递maxPrice（价格上界），保持调用参数与当前业务范围一致。
        BigDecimal maxPrice,
        // 声明或传递onlyInStock（仅有库存条件），保持调用参数与当前业务范围一致。
        boolean onlyInStock,
        // 声明或传递page（页码或单路结果页），保持调用参数与当前业务范围一致。
        int page,
        // 声明或传递pageSize（每页条数），保持调用参数与当前业务范围一致。
        int pageSize,
        // 声明或传递embedding（查询或文档向量），保持调用参数与当前业务范围一致。
        List<Double> embedding,
        // 声明或传递sort（服务端排序策略），保持调用参数与当前业务范围一致。
        ProductSearchSort sort,
        // 声明或传递brandName（品牌名称），保持调用参数与当前业务范围一致。
        String brandName) {

    // BM25最多允许访问前10000条结果。
    public static final int MAX_RESULT_WINDOW = 10_000;
    // 向量与融合候选固定在前100条窗口内。
    public static final int VECTOR_CANDIDATE_WINDOW = 100;

    // 统一校验公开搜索的单路查询：规范ID和金额，限制页码窗口，并约束文本与向量互斥。
    public ProductSearchQuery {
        // 计算并保存服务端排序策略，供当前步骤的后续校验或结果组装使用。
        sort = sort == null ? ProductSearchSort.RELEVANCE : sort;
        // 规范化查询文本的首尾空白或大小写，后续按固定格式和白名单检查。
        text = text == null ? "" : text.trim();
        // 搜索文本最多200字符，防止无界查询输入。
        if (text.length() > 200) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("text must be at most 200 characters.");
        }
        // 取得类目标识：清理可选十进制标识并检查格式及数值范围。
        categoryId = normalizeId(categoryId, "categoryId");
        // 取得品牌标识：清理可选十进制标识并检查格式及数值范围。
        brandId = normalizeId(brandId, "brandId");
        // 规范化品牌名称的首尾空白或大小写，后续按固定格式和白名单检查。
        brandName = brandName == null || brandName.isBlank() ? null : brandName.trim();
        // 品牌名称最多128字符；品牌ID与名称不能同时使用，避免两种条件语义冲突。
        if (brandName != null && (brandName.length() > 128 || brandId != null)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("brandName must be at most 128 characters and cannot accompany brandId.");
        }
        // 金额边界允许缺失，提供时必须非负、至多两位小数且不超数据库金额上限。
        if (!validPrice(minPrice) || !validPrice(maxPrice)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("price bounds must be non-negative amounts with at most two decimals.");
        }
        // 同时提供价格上下界时，最低价不能大于最高价。
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("minPrice must not exceed maxPrice.");
        }
        // 页码必须在1到10000之间；后面还会检查页码乘条数后的实际窗口。
        if (page < 1 || page > MAX_RESULT_WINDOW) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("page must be between 1 and 10000.");
        }
        // 每页条数限定1到100，避免单次返回量过大。
        if (pageSize < 1 || pageSize > 100) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("pageSize must be between 1 and 100.");
        }
        // 所有已提供向量元素必须是有限且可表示为float32的数值。
        if (embedding != null && embedding.stream().anyMatch(value -> value == null
                // 拒绝NaN、无穷大及float32溢出数值。
                || !Double.isFinite(value) || !Float.isFinite(value.floatValue()))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("embedding must contain finite float32 numbers.");
        }
        // 将查询或文档向量保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        embedding = embedding == null ? List.of() : List.copyOf(embedding);
        // 余弦查询不能使用在float32精度下全零的向量。
        if (!embedding.isEmpty() && embedding.stream().allMatch(value -> value.floatValue() == 0)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("embedding must be a non-zero vector for cosine search.");
        }
        // 文本为空且无向量时没有召回依据，拒绝查询。
        if (text.isBlank() && embedding.isEmpty()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("text or embedding is required.");
        }
        // 单路查询不能同时带文本与向量；混合模式由应用层分别调用两路。
        if (!text.isBlank() && !embedding.isEmpty()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Each retriever query must contain either text or a vector.");
        }
        // 向量候选必须保持相关度排名，价格排序只能在融合后进行。
        if (!embedding.isEmpty() && sort != ProductSearchSort.RELEVANCE) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Vector candidates must retain relevance order; sort after fusion.");
        }
        // BM25允许前10000条窗口，kNN只允许前100条候选。
        int window = embedding.isEmpty() ? MAX_RESULT_WINDOW : VECTOR_CANDIDATE_WINDOW;
        // 用long计算页码乘条数，拒绝超过对应召回窗口的分页。
        if ((long) page * pageSize > window) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Query exceeds its shallow result window of " + window + ".");
        }
    }

    // 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
    public ProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            // 声明或传递maxPrice（价格上界）、onlyInStock（仅有库存条件）、page（页码或单路结果页）、pageSize（每页条数）、embedding（查询或文档向量），保持调用参数与当前业务范围一致。
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize, List<Double> embedding) {
        // 兼容未指定排序或品牌名称的调用，补上相关度和空品牌名称。
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize, embedding,
                // 默认相关度排序且不使用品牌名称条件。
                ProductSearchSort.RELEVANCE, null);
    }

    // 兼容省略可选字段的调用，将默认值转交完整构造器并沿用全部不变量校验。
    public ProductSearchQuery(String text, String categoryId, String brandId, BigDecimal minPrice,
            // 声明或传递maxPrice（价格上界）、onlyInStock（仅有库存条件）、page（页码或单路结果页）、pageSize（每页条数）、embedding（查询或文档向量），保持调用参数与当前业务范围一致。
            BigDecimal maxPrice, boolean onlyInStock, int page, int pageSize, List<Double> embedding,
            // 声明或传递sort（服务端排序策略），保持调用参数与当前业务范围一致。
            ProductSearchSort sort) {
        // 兼容已指定排序但未指定品牌名称的调用。
        this(text, categoryId, brandId, minPrice, maxPrice, onlyInStock, page, pageSize, embedding, sort, null);
    }

    // 把从1开始的页码转换成从0开始的偏移量。
    public int offset() {
        // 返回本步骤结果：把从1开始的页码转换成从0开始的偏移量。
        return (page - 1) * pageSize;
    }

    // 清理可选十进制标识并检查格式及数值范围。
    private static String normalizeId(String value, String field) {
        // 可选类目或品牌ID未提供时返回null，不附加该筛选。
        if (value == null || value.isBlank()) {
            // 返回未设置值。
            return null;
        }
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        String normalized = value.trim();
        // 非空ID必须是无前导零的正十进制字符串。
        if (!normalized.matches("[1-9][0-9]*")) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(field + " must be a positive decimal id.");
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 再按有符号long范围解析，拒绝超出数据库主键范围的ID。
            Long.parseLong(normalized);
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch (NumberFormatException exception) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(field + " exceeds the supported ID range.");
        }
        // 返回去除首尾空白后的输入。
        return normalized;
    }

    // 检查金额非负、最多两位小数且不超过数据库金额上限。
    private static boolean validPrice(BigDecimal value) {
        // 返回本步骤结果：检查金额非负、最多两位小数且不超过数据库金额上限。
        return value == null || (value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                // 金额不能大于9999999999.99，与存储范围保持一致。
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0);
    }
}
