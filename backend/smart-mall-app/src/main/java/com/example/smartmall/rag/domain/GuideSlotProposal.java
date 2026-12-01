package com.example.smartmall.rag.domain;

// 引入 BigDecimal，提供时间、集合、数值或传输等基础类型。
import java.math.BigDecimal;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

/** Source-quoted labels only. IDs, SKU codes and state mutations require a later mapping boundary. */
// 模型只提出带原文引文的偏好标签；分类 ID、规格代码与状态写入留给后续映射。
// 字段 category：带用户原文引文的分类标签建议。
// 字段 budget：带原文引文的预算建议。
// 字段 scenario：用户明确给出的使用场景。
// 字段 specs：规格代码到要求值的映射。
public record GuideSlotProposal(Term category, Budget budget, Term scenario, List<Spec> specs,
        // 带来源或已映射的品牌排除列表。
        List<Term> excludeBrands) {
    // 固定建议集合并限制单次可提出的规格与排除品牌数量。
    public GuideSlotProposal {
        // 对规格和排除品牌做不可变复制，避免确认前内容变化。
        specs=List.copyOf(specs);excludeBrands=List.copyOf(excludeBrands);
        // 拒绝超过十个规格或十个品牌的模型输出。
        if (specs.size()>10 || excludeBrands.size()>10) throw new IllegalArgumentException("Proposal exceeds its schema.");
    }
    // 只有分类、预算、场景和两个列表均为空，才表示本轮未提取到偏好。
    public boolean empty() { return category==null && budget==null && scenario==null && specs.isEmpty() && excludeBrands.isEmpty(); }
    // 普通标签携带值和支撑它的用户原文引文，供后续核对。
    // 字段 value：用户原文支持的标签或规格值。
    // 字段 quote：支撑回答的来源原文摘录。
    public record Term(String value,String quote) { }
    // 规格建议保存名称、值和原文引文，尚未映射到受控规格代码。
    // 字段 name：用户原文中的规格名称，尚未映射到受控代码。
    // 字段 value：用户原文支持的标签或规格值。
    // 字段 quote：支撑回答的来源原文摘录。
    public record Spec(String name,String value,String quote) { }
    // 预算建议保留上下限以及来源引文，防止无依据生成金额。
    // 字段 min：预算下限。
    // 字段 max：预算上限。
    // 字段 quote：支撑回答的来源原文摘录。
    public record Budget(BigDecimal min,BigDecimal max,String quote) { }
}
