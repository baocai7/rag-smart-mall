package com.example.smartmall.rag.domain;

// 引入 BigDecimal，提供时间、集合、数值或传输等基础类型。
import java.math.BigDecimal;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Map，提供时间、集合、数值或传输等基础类型。
import java.util.Map;

/** Explicit, replaceable short-term preferences. No inferred history or raw conversation text. */
// 保存用户明确给出的短期导购偏好；不存原始聊天内容，不从历史隐式推断。
// 字段 categoryId：受控商品分类 ID。
// 字段 budgetMin：用户预算下限。
// 字段 budgetMax：用户预算上限。
// 字段 scenario：用户明确给出的使用场景。
public record GuideSlots(String categoryId, BigDecimal budgetMin, BigDecimal budgetMax, String scenario,
        // 规格代码到要求值的映射；带来源或已映射的品牌排除列表；是否仅接受有货的商品。
        Map<String,String> specs, List<String> excludeBrands, boolean onlyInStock) {
    // 对分类、预算、场景、规格与排除品牌设置格式和数量边界。
    public GuideSlots {
        // 未填写分类允许为空；填写后必须可表示合法正整数 ID。
        if (categoryId != null) {
            // 拒绝前导零、非数字和长度不符合约束的分类 ID。
            if (!categoryId.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("Invalid categoryId.");
            // 再验证分类 ID 能装入 long，防止正则通过但数值溢出。
            try { Long.parseLong(categoryId); } catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid categoryId."); }
        }
        // 预算需满足金额约束且下限不超过上限，场景需符合短文本规范。
        if (!price(budgetMin) || !price(budgetMax)
                || budgetMin != null && budgetMax != null && budgetMin.compareTo(budgetMax)>0
                || scenario != null && !text(scenario,200)) throw new IllegalArgumentException("Invalid guide slot bounds.");
        // 缺省规格按空映射处理，方便后续统一遍历。
        specs = specs == null ? Map.of() : specs;
        // 缺省排除品牌按空列表处理。
        excludeBrands = excludeBrands == null ? List.of() : excludeBrands;
        // 最多十个规格和十个排除品牌，并校验规格代码与各文本长度。
        if (specs.size()>10 || specs.entrySet().stream().anyMatch(e -> e.getKey()==null
                || !e.getKey().matches("[A-Za-z0-9_-]{1,64}") || !text(e.getValue(),128))
                || excludeBrands.size()>10 || excludeBrands.stream().anyMatch(b -> !text(b,128))) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("Invalid guide slot schema.");
        }
        // 固定规格映射，并对排除品牌去重，避免外部修改或重复约束。
        specs=Map.copyOf(specs); excludeBrands=excludeBrands.stream().distinct().toList();
    }
    // 创建没有任何偏好且不限制库存的初始槽位。
    public static GuideSlots empty() { return new GuideSlots(null,null,null,null,Map.of(),List.of(),false); }
    // 金额允许为空；非空时必须非负、最多两位小数且不超过业务上限。
    private static boolean price(BigDecimal v) { return v==null || v.signum()>=0
            && v.stripTrailingZeros().scale()<=2 && v.compareTo(new BigDecimal("9999999999.99"))<=0; }
    // 文本必须非空白、不过长、无首尾空格且不含控制字符。
    private static boolean text(String v,int max) { return v!=null && !v.isBlank() && v.length()<=max
            && v.equals(v.trim()) && v.codePoints().noneMatch(Character::isISOControl); }
}
