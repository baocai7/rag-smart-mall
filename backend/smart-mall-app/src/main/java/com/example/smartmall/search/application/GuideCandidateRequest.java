// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;

/** Cross-module application input; callers do not import search domain or storage contracts. */
// 导购向搜索模块传入的明确条件；保留用户给出的类目、预算、规格和排除品牌，并复制集合防止外部修改。
public record GuideCandidateRequest(String text,String categoryId,BigDecimal budgetMin,BigDecimal budgetMax,
        // 声明或传递scenario（使用场景）、excludeBrands（排除品牌列表）、onlyInStock（仅有库存条件），保持调用参数与当前业务范围一致。
        String scenario,Map<String,String> specs,List<String> excludeBrands,boolean onlyInStock) {
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public GuideCandidateRequest {
        // 将SKU规格条件保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        specs=specs==null?Map.of():Map.copyOf(specs);
        // 将排除品牌列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        excludeBrands=excludeBrands==null?List.of():List.copyOf(excludeBrands);
    }
}
