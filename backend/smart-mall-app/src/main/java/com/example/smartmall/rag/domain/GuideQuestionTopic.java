package com.example.smartmall.rag.domain;

/** Model selects a bounded topic, never invents product facts or question text. */
public enum GuideQuestionTopic {
    CATEGORY("你想选购哪一类商品？"),
    BUDGET("你的预算范围是多少，或者可以再缩小到什么范围？"),
    SCENARIO("你主要会在什么场景下使用？"),
    SPECS("你最在意哪些具体规格或功能要求？"),
    CONSTRAINTS("当前检索窗口内没有可用候选，你愿意明确调整哪些预算、规格或排除条件？");
    private final String question;
    GuideQuestionTopic(String question) { this.question=question; }
    public String question() { return question; }
}
