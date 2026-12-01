// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** A bounded, realtime document GET; no product body, vector or mutation crosses this port. */
// 实时读取单个商品ES文档的标识、版本和状态；该端口不返回正文或向量。
public interface ProductIndexMetadataReader {
    // 读取实时索引元数据，或将SQL与ES双侧观察合并为诊断结果。
    Observation read(ProductSearchIndexContract index, long productId);

    // 本次只读获取的索引或文档元数据观察。
    record Observation(boolean present, Long sourceVersion, Long externalVersion, String status,
            // 声明或传递validMetadata（文档元数据是否有效），保持调用参数与当前业务范围一致。
            boolean validMetadata) { }
}
