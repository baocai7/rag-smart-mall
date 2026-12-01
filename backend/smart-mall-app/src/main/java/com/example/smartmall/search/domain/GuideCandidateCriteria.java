// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;

/** Explicit input only. Category is a leaf ID; specs are exact SKU spec codes/values, not inferred prose. */
// 仅接受显式导购条件；规格是SKU规格码和值，类目是叶子类目ID，场景文本用于查询向量而不是推断硬约束。
public record GuideCandidateCriteria(String text, String categoryId, BigDecimal budgetMin,
        // 声明或传递budgetMax（预算上界）、scenario（使用场景）、excludeBrands（排除品牌列表），保持调用参数与当前业务范围一致。
        BigDecimal budgetMax, String scenario, Map<String, String> specs, List<String> excludeBrands,
        // 声明或传递onlyInStock（仅有库存条件），保持调用参数与当前业务范围一致。
        boolean onlyInStock) {
    // 构造时复用商品查询的文本、预算和分页校验，再对导购场景、规格和排除品牌施加更窄边界。
    public GuideCandidateCriteria {
        // 将单路商品召回条件对象作为validated。
        var validated = new ProductSearchQuery(text, categoryId, null, budgetMin, budgetMax,
                // 查询窗口固定为第1页100条；库存与预算保留用户原条件，不在此处放宽。
                onlyInStock, 1, 100, List.of());
        // 将查询文本作为查询文本。
        text = validated.text();
        // 将类目标识作为类目标识。
        categoryId = validated.categoryId();
        // 规范化使用场景的首尾空白或大小写，后续按固定格式和白名单检查。
        scenario = scenario == null || scenario.isBlank() ? null : scenario.trim();
        // 场景只作为补充检索文本，最多200字符，不作为自动推断的硬约束。
        if (scenario != null && scenario.length() > 200) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("scenario must be at most 200 characters.");
        }
        // 将SKU规格条件保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        specs = specs == null ? Map.of() : Map.copyOf(specs);
        // 将排除品牌列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        excludeBrands = excludeBrands == null ? List.of() : List.copyOf(excludeBrands);
        // 规格最多10项、排除品牌最多10个；每个规格码限定字符集，每个值和品牌必须非空且已去除首尾空白。
        if (specs.size() > 10 || specs.entrySet().stream().anyMatch(e ->
                // 规格码只允许1到64个字母、数字、下划线或连字符，规格值不能空白。
                !e.getKey().matches("[A-Za-z0-9_-]{1,64}") || e.getValue().isBlank()
                        // 规格值最多128字符，禁止用未规范化空白绕过精确匹配。
                        || e.getValue().length() > 128 || !e.getValue().equals(e.getValue().trim()))
                || excludeBrands.size() > 10 || excludeBrands.stream().anyMatch(b -> b.isBlank()
                        // 排除品牌最多128字符且不接受首尾空白，保证与索引中的品牌值精确匹配。
                        || b.length() > 128 || !b.equals(b.trim()))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Guide hard constraints exceed their bounded schema.");
        }
        // 计算排除品牌列表：按业务标识去重，确保同一商品或知识分块只计入一次。
        excludeBrands = excludeBrands.stream().distinct().toList();
    }

    // 把查询文本与可选场景按换行组合成向量模型输入。
    public String embeddingText() {
        // 返回本步骤结果：把查询文本与可选场景按换行组合成向量模型输入。
        return scenario == null ? text : text + "\n" + scenario;
    }
}
