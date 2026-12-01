// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** Bounded kNN over the published alias, with all supported hard constraints applied before top-k. */
// 导购向量候选读取端口；在已发布别名上执行有界kNN，并在截取前100个候选前应用硬条件。
public interface GuideVectorCandidateStore {
    // 根据当前用例执行有界检索，并校验结果符合该模块的候选和分页约定。
    List<ProductSearchHit> search(ProductSearchIndexContract contract, GuideCandidateCriteria criteria,
            // 声明或传递vector（查询或文档向量），保持调用参数与当前业务范围一致。
            List<Double> vector);
}
