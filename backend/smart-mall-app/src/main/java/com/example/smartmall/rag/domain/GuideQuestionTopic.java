package com.example.smartmall.rag.domain;

/** Model selects a bounded topic, never invents product facts or question text. */
// 固定导购追问主题与中文问题，模型只能选择主题，不能随意生成事实或问题文本。
public enum GuideQuestionTopic {
    // 缺少分类时询问商品类别。
    CATEGORY("你想选购哪一类商品？"),
    // 获取或缩小可接受预算范围。
    BUDGET("你的预算范围是多少，或者可以再缩小到什么范围？"),
    // 询问使用场景，为后续偏好和证据核对提供依据。
    SCENARIO("你主要会在什么场景下使用？"),
    // 询问用户最在意的规格或功能以收窄候选。
    SPECS("你最在意哪些具体规格或功能要求？"),
    // 没有候选时让用户明确放宽条件，避免系统自行删除约束。
    CONSTRAINTS("当前检索窗口内没有可用候选，你愿意明确调整哪些预算、规格或排除条件？");
    // 将每个枚举主题绑定到服务端固定问句。
    private final String question;
    // 枚举初始化时保存对应的固定中文追问。
    GuideQuestionTopic(String question) { this.question=question; }
    // 返回服务端问句，供提示词校验和前端展示复用。
    public String question() { return question; }
}
