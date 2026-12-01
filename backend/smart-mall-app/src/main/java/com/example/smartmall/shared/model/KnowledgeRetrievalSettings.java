// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 引入 BigDecimal，用于大整数或精确小数计算。
import java.math.BigDecimal;

/** Supported knowledge routes remain bounded to ten candidates each. */
// 保存相似度阈值、BM25 与向量召回条数，并校验每项边界。
public record KnowledgeRetrievalSettings(BigDecimal similarityThreshold, int bm25TopK, int knnTopK) {
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public KnowledgeRetrievalSettings {
        // 根据 `similarityThreshold == null || similarityThreshold.signum() < 0 || similarityThreshold.compareTo(BigDecimal.O…` 决定是否执行此分支。
        if (similarityThreshold == null || similarityThreshold.signum() < 0
                // 将当前条件作为另一种可接受情况：similarityThreshold.compareTo(BigDecimal.ONE) > 0。
                || similarityThreshold.compareTo(BigDecimal.ONE) > 0
                // 将当前条件作为另一种可接受情况：similarityThreshold.stripTrailingZeros().scale() > 6。
                || similarityThreshold.stripTrailingZeros().scale() > 6
                // 将当前条件作为另一种可接受情况：bm25TopK < 1 || bm25TopK > 10 || knnTopK < 1 || knnTopK > 10) {。
                || bm25TopK < 1 || bm25TopK > 10 || knnTopK < 1 || knnTopK > 10) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Threshold must be 0..1 with at most six decimal places; route topK must be 1..10.");
        }
        // 把 `similarityThreshold.stripTrailingZeros()` 保存到相似度阈值。
        similarityThreshold = similarityThreshold.stripTrailingZeros();
    }
    // 把精确小数阈值转换为检索接口使用的 double。
    public double minimumScore() { return similarityThreshold.doubleValue(); }
    // 创建当前类型约定的默认值；具体数值在返回表达式中定义。
    public static KnowledgeRetrievalSettings defaults() { return new KnowledgeRetrievalSettings(new BigDecimal("0.72"),10,10); }
}
