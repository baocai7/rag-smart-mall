// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 GuideQuestionTopic，用于项目内模块类型。
import com.example.smartmall.rag.domain.GuideQuestionTopic;
// 引入 BigDecimal，用于大整数或精确小数计算。
import java.math.BigDecimal;
// 引入 *，用于集合、空值包装或通用工具。
import java.util.*;

/** Pure synthetic JSON-shaped plans for bounded history projection tests. */
// 生成导购候选、澄清和普通搜索回退三种计划历史样例，供历史投影测试使用。
public final class GuidePlanHistoryFixtures {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private GuidePlanHistoryFixtures(){}
    // 构造导购计划历史的共用字段，供不同结果样例补充各自内容。
    private static LinkedHashMap<String,Object> base(String outcome,String reason,int round,int count,boolean queried){
        // 创建m（var），初始化参数见当前表达式。
        var m=new LinkedHashMap<String,Object>();m.put("outcome",outcome);m.put("reason",reason);m.put("guideRound",round);
        // 向m写入键 "candidateCount"，对应值来自 count);m.put("queryPerformed",queried);m.put("countScope","REVALIDATED_TOP…。
        m.put("candidateCount",count);m.put("queryPerformed",queried);m.put("countScope","REVALIDATED_TOP_100_WINDOW");
        // 向m写入键 "windowFull"，对应值来自 false);m.put("indexStale",false);m.put("questions",List.of());m.put("produ…。
        m.put("windowFull",false);m.put("indexStale",false);m.put("questions",List.of());m.put("products",List.of());return m;
    }
    // 构造已有充分候选商品的导购历史样例。
    public static LinkedHashMap<String,Object> candidates(){
        // 计算m（var）：`base("CANDIDATES", "SUFFICIENT_WINDOW", 1, 1, true)`。
        var m=base("CANDIDATES","SUFFICIENT_WINDOW",1,1,true);
        // 向m写入键 "products"，对应值来自 List.of(Map.of("product",Map.of("id","934101","title","Synthetic historica…。
        m.put("products",List.of(Map.of("product",Map.of("id","934101","title","Synthetic historical headphones","brand","Allowed","cover","",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "categoryId","934001","categoryName","History headphones","subtitle","","defaultSkuId","9341012"),"matchingPrice",new BigDecimal("100.00"))));return m;
    }
    // 构造缺少商品分类、需要追问的导购历史样例。
    public static LinkedHashMap<String,Object> clarify(){
        // 计算m（var）：`base("CLARIFY", "MISSING_CATEGORY", 2, 0, false)`。
        var m=base("CLARIFY","MISSING_CATEGORY",2,0,false);m.put("questions",List.of(Map.of("topic","CATEGORY","text",GuideQuestionTopic.CATEGORY.question())));return m;
    }
    // 构造达到追问轮数上限、转普通搜索的导购历史样例。
    public static LinkedHashMap<String,Object> fallback(){
        // 计算m（var）：`base("SEARCH_FALLBACK", "ROUND_LIMIT", 3, 0, false)`。
        var m=base("SEARCH_FALLBACK","ROUND_LIMIT",3,0,false);m.put("fallbackAction","ORDINARY_SEARCH");return m;
    }
}
