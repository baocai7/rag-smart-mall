package com.example.smartmall.embedding.domain;

// 引入 Objects，提供时间、集合、数值或传输等基础类型。
import java.util.Objects;

// 锁定向量模型的供应商、名称和维数；当前 requireSame 实际只比较维数。
// 字段 provider：模型供应商标识。
// 字段 modelName：供应商模型名称。
// 字段 dimensions：预期向量维数，用于与索引契约核对。
public record EmbeddingModelContract(String provider, String modelName, int dimensions) {

    // 创建契约前验证必要配置，避免无效维数进入索引链路。
    public EmbeddingModelContract {
        // 供应商标识不能为空或只有空白。
        if (provider == null || provider.isBlank()) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("provider must not be blank");
        }
        // 模型名称不能为空或只有空白。
        if (modelName == null || modelName.isBlank()) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("modelName must not be blank");
        }
        // 向量维数必须至少为一。
        if (dimensions < 1) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("dimensions must be positive");
        }
        // 去除供应商标识两端空白，统一契约描述。
        provider = provider.trim();
        // 去除模型名两端空白，统一契约描述。
        modelName = modelName.trim();
    }

    // 校验实际返回的模型契约；参数 actual 不可为空。
    public void requireSame(EmbeddingModelContract actual) {
        // 没有实际契约时立即失败，不能跳过维度检查。
        Objects.requireNonNull(actual, "actual contract must not be null");
        // 实际模型维数必须与锁定契约一致，否则不能共用同一个向量索引。
        if (dimensions != actual.dimensions) {
            // 抛出专门的维度异常，阻止不同维数的数据混入既有索引。
            throw new EmbeddingDimensionMismatchException(
                    "Embedding dimension does not match the locked model contract.");
        }
    }
}
