// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 提供导购槽位提取测试的合成输入与模型返回样例。
public final class GuideSlotProposalFixtures {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private GuideSlotProposalFixtures() { }
    // 定义 MESSAGE 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String MESSAGE="耳机，预算80到120元，通勤，颜色黑色，不要品牌A";
    // 定义 EMPTY 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String EMPTY="{\"category\":null,\"budget\":null,\"scenario\":null,\"specs\":[],\"excludeBrands\":[]}";
    // 定义 VALID 常量，供当前实现统一引用；具体取值见初始化表达式。
    // 下方文本块是测试载荷或配置内容，保持字符串字节不变；各字段用于当前测试输入。
    public static final String VALID="""
            {"category":{"value":"耳机","quote":"耳机"},
             "budget":{"min":80,"max":120,"quote":"80到120元"},
             "scenario":{"value":"通勤","quote":"通勤"},
             "specs":[{"name":"颜色","value":"黑色","quote":"颜色黑色"}],
             "excludeBrands":[{"value":"品牌A","quote":"不要品牌A"}]}
            """;
}
