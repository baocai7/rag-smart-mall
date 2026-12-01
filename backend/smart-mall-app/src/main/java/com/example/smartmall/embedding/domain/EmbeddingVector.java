package com.example.smartmall.embedding.domain;

// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

// 保存一条文本对应的批内索引与不可变数值向量。
// 字段 index：当前向量在原输入批次中的索引。
// 字段 values：当前文本对应的向量坐标列表。
public record EmbeddingVector(int index, List<Double> values) {

    // 构造时校验索引和数值，避免后续检索消费非法向量。
    public EmbeddingVector {
        // 索引对应输入文本顺序，因此不能为负。
        if (index < 0) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("index must not be negative");
        }
        // 向量必须至少包含一个数值。
        if (values == null || values.isEmpty()) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("values must not be empty");
        }
        // 复制为不可变列表，防止调用方事后修改向量。
        values = List.copyOf(values);
        // 排除空元素、NaN 和正负无穷，保证后续相似度运算可用。
        if (values.stream().anyMatch(value -> value == null || !Double.isFinite(value))) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("embedding values must be finite numbers");
        }
    }
}
